package com.github.postyizhan.betterquesting.api.questing.rewards;

import com.github.postyizhan.betterquesting.api.util.NbtStringReplacement;
import java.util.UUID;
import java.util.regex.Matcher;
import net.minecraft.NBTTagCompound;

/**
 * Shared implementation of upstream's {@code VAR_NAME} / {@code VAR_UUID} stack-tag substitution
 * (used by {@code RewardItem.claimReward0} and {@code RewardChoice.claimReward0}).
 *
 * <p>Both reward types grant an item stack whose tags may contain these tokens; the substitution
 * must behave identically for both, so it lives here instead of being copied into each reward.</p>
 *
 * <p>{@link NbtStringReplacement} exposes upstream's raw {@link String#replaceAll} semantics, so
 * the name and id are quoted with {@link Matcher#quoteReplacement}; otherwise a player name that
 * contains {@code $} or {@code \} would be interpreted as a group reference or an escape.</p>
 *
 * <p><b>Divergence from upstream:</b> upstream assumes a live player and always substitutes both
 * tokens. Here a {@code null} or empty {@code target.playerName()} leaves {@code VAR_NAME}
 * untouched, and a {@code null} {@code playerId} leaves {@code VAR_UUID} untouched, instead of
 * writing {@code "null"} / {@code ""} into the stack. A {@code null} tag compound is returned
 * unchanged (nothing to substitute, matching upstream's "no tag" path).</p>
 */
public final class RewardTagSubstitution {

    private RewardTagSubstitution() {
    }

    /**
     * Returns a detached copy of {@code tags} with the tokens replaced.
     *
     * <p>The input is never modified: {@link NbtStringReplacement#replace} returns a new tree, so
     * the reward's persisted template stays reusable across claims and players.</p>
     *
     * @param tags     the stack tags, possibly {@code null}
     * @param playerId the claiming player's UUID, possibly {@code null}
     * @param target   the claiming target; its {@code playerName()} is used, possibly {@code null}
     * @return the substituted copy, or {@code null} when {@code tags} is {@code null}
     */
    public static NBTTagCompound substitute(NBTTagCompound tags, UUID playerId, RewardClaimTarget target) {
        if (tags == null) {
            return null;
        }
        if (target == null) {
            throw new NullPointerException("target");
        }
        NBTTagCompound result = tags;
        String name = target.playerName();
        if (name != null && !name.isEmpty()) {
            result = (NBTTagCompound) NbtStringReplacement.replace(
                    result, "VAR_NAME", Matcher.quoteReplacement(name));
        }
        if (playerId != null) {
            result = (NBTTagCompound) NbtStringReplacement.replace(
                    result, "VAR_UUID", Matcher.quoteReplacement(playerId.toString()));
        }
        // No token applied any replacement: still hand back a detached copy so the documented
        // "never returns the input instance" contract holds for direct callers.
        return result == tags ? (NBTTagCompound) tags.copy() : result;
    }
}
