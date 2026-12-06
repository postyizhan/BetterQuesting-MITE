package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.party.IParty;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimDispatcher;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** Captures party beneficiaries and issues their claims on the owning server thread. */
final class PartyRewardDistribution {
    private final QuestDatabase quests;
    private final QuestProgressLifecycle progress;
    private final LootRegistry loot;
    private final Supplier<Map<UUID, Optional<RewardClaimTarget>>> onlinePlayers;

    PartyRewardDistribution(QuestDatabase quests, QuestProgressLifecycle progress, LootRegistry loot,
                            Supplier<Map<UUID, Optional<RewardClaimTarget>>> onlinePlayers) {
        this.quests = quests;
        this.progress = progress;
        this.loot = loot;
        this.onlinePlayers = onlinePlayers;
    }

    List<Payout> select(IParty party, UUID source, UUID questId, QuestInstance quest, long time) {
        if (party == null || !party.getProperties().getProperty(PartyInstance.SHARE_REWARDS)
            || quest.getRewards().size() == 0) return List.of();

        var online = onlinePlayers.get();
        var members = new LinkedHashSet<UUID>();
        members.add(source);
        members.addAll(party.getMembers());
        List<Payout> payouts = new ArrayList<>();
        for (UUID member : members) {
            var target = online.get(member);
            if (target == null) {
                BetterQuestingMod.LOGGER.info("BetterQuesting skipped shared reward player={} quest={} reason=offline",
                    member, questId);
                continue;
            }
            if (!quests.isUnlockedFor(quest, member)) continue;
            quest.setPartyRewardComplete(member, time);
            payouts.add(new Payout(member, questId, quest, target.orElse(null)));
        }
        return payouts;
    }

    void issue(List<Payout> payouts) {
        // Save every beneficiary's eligibility before any native effect. Another player's payout can be interrupted.
        Set<UUID> attempted = new HashSet<>();
        Set<UUID> failed = new HashSet<>();
        for (Payout payout : payouts) {
            UUID player = payout.player();
            if (!attempted.add(player)) continue;
            try {
                var pending = progress.savePlayerNow(player);
                if (pending != null) BetterQuestingMod.LOGGER.warn("Shared reward progress manifest pending player={}", player, pending);
            } catch (IOException | RuntimeException failure) {
                failed.add(player);
                BetterQuestingMod.LOGGER.warn("Could not save shared reward eligibility player={}", player, failure);
            }
        }
        for (Payout payout : payouts) {
            if (payout.target() == null || failed.contains(payout.player())) continue;
            try {
                var status = RewardClaimDispatcher.claimSharedReward(payout.questId(), payout.quest(), payout.target(),
                    progress.claimPersistence(), loot);
                BetterQuestingMod.LOGGER.info("BetterQuesting processed shared reward player={} quest={} status={}",
                    payout.player(), payout.questId(), status);
            } catch (RuntimeException failure) {
                BetterQuestingMod.LOGGER.warn("Could not issue shared reward player={} quest={}",
                    payout.player(), payout.questId(), failure);
            }
        }
    }

    record Payout(UUID player, UUID questId, QuestInstance quest, RewardClaimTarget target) {}
}
