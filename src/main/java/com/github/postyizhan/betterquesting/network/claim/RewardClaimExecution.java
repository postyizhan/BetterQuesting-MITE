package com.github.postyizhan.betterquesting.network.claim;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.placeholders.rewards.RewardPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.core.storage.json.NbtJsonCodec;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardCommand;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.RewardQuestCompletion;
import com.github.postyizhan.betterquesting.standard.rewards.RewardScoreboard;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence.Claim;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence.Phase;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/** Plans and resumes server payouts on the server thread. */
final class RewardClaimExecution {
    private RewardClaimExecution() {}

    static RewardClaimStatus claim(RewardClaimRequest request, UUID playerId, QuestInstance quest,
                                   RewardClaimTarget target, QuestClaimPersistence claims) {
        UUID questId = request.questId();
        if (!claims.begin(playerId, questId)) return RewardClaimStatus.REJECTED;
        try {
            var claim = claims.read(playerId, questId);
            if (claim != null && claim.phase() == Phase.INTERRUPTED) return RewardClaimStatus.INTERRUPTED;
            if (quest.hasClaimed(playerId) || (claim != null && claim.finished())) {
                return RewardClaimStatus.ALREADY_CLAIMED;
            }
            return prepare(request, quest, target, claims, playerId, claim);
        } catch (IOException failure) {
            logStorageFailure(playerId, questId, failure);
            return RewardClaimStatus.REJECTED;
        } finally {
            claims.end(playerId, questId);
        }
    }

    private static RewardClaimStatus prepare(RewardClaimRequest request, QuestInstance quest, RewardClaimTarget target,
                                             QuestClaimPersistence claims, UUID playerId, Claim claim) throws IOException {
        UUID questId = request.questId();
        var rewards = quest.getRewards().getEntries();
        if (claim == null && !quest.canClaimAll(playerId)) return RewardClaimStatus.NOT_CLAIMABLE;
        if (rewards.stream().anyMatch(entry -> entry.getValue() instanceof RewardPlaceholder)) {
            return RewardClaimStatus.NOT_CLAIMABLE;
        }
        var choices = rewards.stream().filter(entry -> entry.getValue() instanceof RewardChoice).toList();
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

        List<RewardStep> steps = new ArrayList<>();
        for (var entry : rewards) {
            int slot = entry.getID();
            var reward = entry.getValue();
            if (reward instanceof RewardItem item) {
                for (int index = 0; index < item.items.size(); index++) {
                    int itemIndex = index;
                    steps.add(new RewardStep(slot, () -> item.claimItem(playerId, target, itemIndex), true, null));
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
        for (int i = nextUnattempted; i < steps.size(); i++) {
            var command = steps.get(i).command();
            if (command != null && !target.canRunCommand(command.command, questId)) return RewardClaimStatus.REJECTED;
        }
        if (chooseNow) {
            claim = new Claim(Phase.READY, definition, 0, false, selected);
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
                claims.write(playerId, questId, new Claim(Phase.READY, claim.definition(), next, true, claim.selections()));
            }
            for (; next < steps.size(); next++) {
                RewardStep step = steps.get(next);
                claims.write(playerId, questId,
                    new Claim(Phase.ISSUING, claim.definition(), next, uncertain, claim.selections()));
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
                        if (next == 0 && claim.selections().isEmpty()) {
                            claims.discard(playerId, questId);
                        } else {
                            claims.write(playerId, questId,
                                new Claim(Phase.READY, claim.definition(), next, uncertain, claim.selections()));
                        }
                    }
                    return RewardClaimStatus.PARTIAL_FAILURE;
                }
                claims.write(playerId, questId,
                    new Claim(Phase.READY, claim.definition(), next + 1, uncertain, claim.selections()));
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
                .map(DBEntry::getValue).anyMatch(RewardChoice.class::isInstance)) {
                return RewardClaimCheck.State.CHOICE_REQUIRED;
            }
            return RewardClaimCheck.State.UNCLAIMED;
        }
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
