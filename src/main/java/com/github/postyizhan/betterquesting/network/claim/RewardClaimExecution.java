package com.github.postyizhan.betterquesting.network.claim;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.placeholders.rewards.RewardPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.core.storage.json.NbtJsonCodec;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardCommand;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.RewardLootGroup;
import com.github.postyizhan.betterquesting.standard.rewards.RewardQuestCompletion;
import com.github.postyizhan.betterquesting.standard.rewards.RewardScoreboard;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.storage.QuestClaimLoot;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence.Claim;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence.Phase;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/** Plans and resumes server payouts on the server thread. */
public final class RewardClaimExecution {
    private RewardClaimExecution() {}

    /**
     * Returns whether {@code reward} is suppressed by {@link BQ_Settings#noRewards},
     * matching upstream {@code AbstractReward.claimReward} ({@code AbstractReward.java:17-20}).
     */
    public static boolean isRewardDisabledByServerConfig(IReward reward) {
        return BQ_Settings.noRewards && !isIgnoreDisabled(reward);
    }

    private static boolean isIgnoreDisabled(IReward reward) {
        if (reward instanceof RewardCommand command) return command.ignoreDisabled;
        if (reward instanceof RewardQuestCompletion completion) return completion.ignoreDisabled;
        if (reward instanceof RewardScoreboard scoreboard) return scoreboard.ignoreDisabled;
        if (reward instanceof RewardItem item) return item.ignoreDisabled;
        if (reward instanceof RewardChoice choice) return choice.ignoreDisabled;
        if (reward instanceof RewardXP xp) return xp.ignoreDisabled;
        return false;
    }

    static RewardClaimStatus claim(RewardClaimRequest request, UUID playerId, QuestInstance quest,
                                   RewardClaimTarget target, QuestClaimPersistence claims, LootRegistry loot) {
        UUID questId = request.questId();
        if (!claims.begin(playerId, questId)) return RewardClaimStatus.REJECTED;
        try {
            var claim = claims.read(playerId, questId);
            if (claim != null && claim.phase() == Phase.INTERRUPTED) return RewardClaimStatus.INTERRUPTED;
            if (quest.hasClaimed(playerId) || (claim != null && claim.finished())) {
                return RewardClaimStatus.ALREADY_CLAIMED;
            }
            return prepare(request, quest, target, claims, playerId, claim, loot);
        } catch (IOException failure) {
            logStorageFailure(playerId, questId, failure);
            return RewardClaimStatus.REJECTED;
        } finally {
            claims.end(playerId, questId);
        }
    }

    private static RewardClaimStatus prepare(RewardClaimRequest request, QuestInstance quest, RewardClaimTarget target,
                                             QuestClaimPersistence claims, UUID playerId, Claim claim, LootRegistry loot)
        throws IOException {
        UUID questId = request.questId();
        var rewards = quest.getRewards().getEntries();
        var activeRewards = rewards.stream()
            .filter(entry -> !isRewardDisabledByServerConfig(entry.getValue()))
            .toList();
        if (claim == null && (!quest.canClaimBasically(playerId)
            || activeRewards.stream().anyMatch(entry -> entry.getValue() != null && !entry.getValue().canClaim(playerId)))) {
            return RewardClaimStatus.NOT_CLAIMABLE;
        }
        if (rewards.stream().anyMatch(entry -> entry.getValue() instanceof RewardPlaceholder)) {
            return RewardClaimStatus.NOT_CLAIMABLE;
        }
        var choices = activeRewards.stream().filter(entry -> entry.getValue() instanceof RewardChoice).toList();
        if (choices.size() > RewardClaimRequest.MAX_SELECTIONS || choices.stream().anyMatch(entry ->
            ((RewardChoice) entry.getValue()).choices.stream().noneMatch(item -> item != null && item.amount > 0))) {
            return RewardClaimStatus.NOT_CLAIMABLE;
        }
        String definition = definitionOf(quest);
        if (claim != null && !claim.definition().equals(definition)) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting reward definition changed during claim player={} quest={}",
                playerId, questId);
            return RewardClaimStatus.NOT_CLAIMABLE;
        }
        if (claim == null) {
            if (request.hasSelection()) return RewardClaimStatus.REJECTED;
            claim = new Claim(Phase.READY, definition, 0, false, Map.of());
            if (!choices.isEmpty()) {
                claims.write(playerId, questId, claim);
                return RewardClaimStatus.CHOICE_REQUIRED;
            }
        }

        Map<Integer, Integer> selected = claim.selections();
        boolean chooseNow = !choices.isEmpty() && selected.isEmpty();
        if (request.hasSelection()) {
            var supplied = request.selections();
            if (request.choiceIndex() != RewardClaimRequest.NO_CHOICE && choices.size() == 1) {
                supplied = Map.of(choices.get(0).getID(), request.choiceIndex());
            }
            if (supplied.isEmpty() || (!chooseNow && !supplied.equals(selected))) return RewardClaimStatus.REJECTED;
            selected = supplied;
        } else if (chooseNow) {
            return RewardClaimStatus.CHOICE_REQUIRED;
        }
        if (selected.size() != choices.size()) return RewardClaimStatus.REJECTED;
        for (var entry : choices) {
            var choice = (RewardChoice) entry.getValue();
            Integer index = selected.get(entry.getID());
            if (index == null || !choice.hasClaimableOption(index)) return RewardClaimStatus.REJECTED;
        }
        if (chooseNow && (claim.next() != 0 || claim.phase() != Phase.READY)) {
            throw new IOException("A pending choice cannot have a payout cursor");
        }

        var lootRewards = activeRewards.stream().filter(entry -> entry.getValue() instanceof RewardLootGroup).toList();
        var rolled = claim.loot();
        boolean rollNow = !lootRewards.isEmpty() && rolled.slots() == 0;
        if (rollNow) {
            if (claim.next() != 0 || claim.phase() != Phase.READY) throw new IOException("Missing issued loot plan");
            for (var entry : activeRewards) {
                if (entry.getValue() instanceof RewardCommand command && !target.canRunCommand(command.command, questId)) {
                    return RewardClaimStatus.REJECTED;
                }
            }
            try {
                Map<Integer, List<ItemTypeSpec>> items = new LinkedHashMap<>();
                for (var entry : lootRewards) {
                    var reward = (RewardLootGroup) entry.getValue();
                    items.put(entry.getID(), reward.roll(loot == null ? null : loot.getValue(reward.groupId()),
                        ThreadLocalRandom.current()));
                }
                rolled = QuestClaimLoot.capture(items);
            } catch (IllegalArgumentException invalid) {
                BetterQuestingMod.LOGGER.warn("BetterQuesting could not roll loot player={} quest={} reason={}",
                    playerId, questId, invalid.getMessage());
                return RewardClaimStatus.NOT_CLAIMABLE;
            }
        }
        if (rolled.slots() != lootRewards.size()) throw new IOException("Claim loot slots differ from the reward definition");

        List<RewardStep> steps = new ArrayList<>();
        for (var entry : activeRewards) {
            int slot = entry.getID();
            var reward = entry.getValue();
            if (reward instanceof RewardItem item) {
                for (int index = 0; index < item.items.size(); index++) {
                    int itemIndex = index;
                    steps.add(new RewardStep(slot, () -> item.claimItem(playerId, target, itemIndex), true, null));
                }
            } else if (reward instanceof RewardLootGroup) {
                var items = rolled.stacks(slot);
                if (items == null) throw new IOException("Missing loot reward slot " + slot);
                for (var item : items) {
                    steps.add(new RewardStep(slot, () -> RewardItem.giveStack(playerId, target, item), true, null));
                }
            } else if (reward instanceof RewardChoice choice) {
                int index = selected.get(slot);
                steps.add(new RewardStep(slot, () -> choice.claimSelection(playerId, target, index), true, null));
            } else {
                var command = reward instanceof RewardCommand value ? value : null;
                boolean retryable = reward instanceof RewardXP || reward instanceof RewardScoreboard
                    || reward instanceof RewardQuestCompletion || command != null;
                steps.add(new RewardStep(slot, () -> reward.claim(playerId, target), retryable, command));
            }
        }
        if (claim.next() > steps.size() || (claim.phase() == Phase.ISSUING && claim.next() == steps.size())) {
            throw new IOException("Claim cursor is outside the payout");
        }
        int nextUnattempted = claim.next() + (claim.phase() == Phase.ISSUING ? 1 : 0);
        if (!rollNow) {
            for (int i = nextUnattempted; i < steps.size(); i++) {
                var command = steps.get(i).command();
                if (command != null && !target.canRunCommand(command.command, questId)) return RewardClaimStatus.REJECTED;
            }
        }
        if (chooseNow || rollNow) {
            claim = new Claim(Phase.READY, definition, 0, false, selected, rolled);
            claims.write(playerId, questId, claim);
        }
        return issue(quest, target, claims, playerId, questId, claim, steps);
    }

    private static RewardClaimStatus issue(QuestInstance quest, RewardClaimTarget target, QuestClaimPersistence claims,
                                           UUID playerId, UUID questId, Claim claim, List<RewardStep> steps) {
        try {
            int next = claim.next();
            boolean uncertain = claim.uncertain();
            if (claim.phase() == Phase.ISSUING) {
                BetterQuestingMod.LOGGER.warn(
                    "BetterQuesting will not reissue an interrupted reward player={} quest={} slot={} step={}",
                    playerId, questId, steps.get(next).slot(), next);
                next++;
                uncertain = true;
                claims.write(playerId, questId, claim.advance(Phase.READY, next, true));
            }
            for (; next < steps.size(); next++) {
                RewardStep step = steps.get(next);
                claims.write(playerId, questId, claim.advance(Phase.ISSUING, next, uncertain));
                boolean issued;
                try {
                    issued = step.issue().getAsBoolean();
                } catch (RuntimeException failure) {
                    BetterQuestingMod.LOGGER.warn("BetterQuesting reward threw player={} quest={} slot={} step={}",
                        playerId, questId, step.slot(), next, failure);
                    return RewardClaimStatus.PARTIAL_FAILURE;
                }
                if (!issued) {
                    if (step.retryable()) {
                        if (next == 0 && claim.selections().isEmpty() && claim.loot().slots() == 0) {
                            claims.discard(playerId, questId);
                        } else {
                            claims.write(playerId, questId, claim.advance(Phase.READY, next, uncertain));
                        }
                    }
                    return RewardClaimStatus.PARTIAL_FAILURE;
                }
                claims.write(playerId, questId, claim.advance(Phase.READY, next + 1, uncertain));
            }
            claims.finish(playerId, questId, uncertain);
            quest.setClaimed(playerId, target.nowMillis());
            return uncertain ? RewardClaimStatus.INTERRUPTED : RewardClaimStatus.CLAIMED;
        } catch (IOException failure) {
            logStorageFailure(playerId, questId, failure);
            return RewardClaimStatus.PARTIAL_FAILURE;
        }
    }

    static RewardClaimCheck.State check(QuestClaimPersistence claims, QuestInstance quest, UUID playerId, UUID questId)
        throws IOException {
        var claim = claims.read(playerId, questId);
        if (claim != null && claim.phase() == Phase.INTERRUPTED) return RewardClaimCheck.State.INTERRUPTED;
        if (quest.hasClaimed(playerId) || (claim != null && claim.finished())) return RewardClaimCheck.State.CLAIMED;
        if (claim != null) {
            if (claim.selections().isEmpty() && quest.getRewards().getEntries().stream()
                .map(DBEntry::getValue)
                .filter(reward -> !isRewardDisabledByServerConfig(reward))
                .anyMatch(RewardChoice.class::isInstance)) {
                return RewardClaimCheck.State.CHOICE_REQUIRED;
            }
            return RewardClaimCheck.State.UNCLAIMED;
        }
        if (quest.isPartyRewardExcluded(playerId)) return RewardClaimCheck.State.UNAVAILABLE;
        return quest.isComplete(playerId) ? RewardClaimCheck.State.UNCLAIMED : RewardClaimCheck.State.INCOMPLETE;
    }

    private static String definitionOf(QuestInstance quest) {
        var definition = new NBTTagCompound();
        definition.setTag("rewards", quest.getRewards().writeToNBT(new NBTTagList(), null));
        String canonical = new NbtJsonCodec().toJson(definition, true).toString();
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("Java is missing SHA-256", unavailable);
        }
    }

    private static void logStorageFailure(UUID playerId, UUID questId, IOException failure) {
        BetterQuestingMod.LOGGER.warn("BetterQuesting could not access claim player={} quest={}",
            playerId, questId, failure);
    }

    private record RewardStep(int slot, BooleanSupplier issue, boolean retryable, RewardCommand command) {}
}
