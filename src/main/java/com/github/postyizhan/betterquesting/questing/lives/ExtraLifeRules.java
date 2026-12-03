package com.github.postyizhan.betterquesting.questing.lives;

/**
 * Pure decision logic for the extra-life heart item, extracted from upstream
 * {@code betterquesting.items.ItemExtraLife.onItemRightClick}.
 *
 * <p>This class performs <em>no</em> side effects: it never shrinks an item
 * stack, plays a sound, sends a chat message or writes to the life database. It
 * only decides what should happen. The caller applies the effects in the order
 * {@link Outcome#consumeItem()} first, then {@link Outcome#livesAfter()}, and is
 * responsible for gating server-only effects behind {@code world.isRemote};
 * the decision itself is identical on both sides.</p>
 *
 * <p>Rules:</p>
 * <ul>
 *   <li>{@code meta != 0}: only the full heart (damage 0) is usable. Result is
 *       {@link Action#IGNORED}, lives unchanged, item not consumed.</li>
 *   <li>{@code meta == 0 && !hardcore}: hardcore is off. Result is
 *       {@link Action#DISABLED}, lives unchanged, item <em>not</em> consumed —
 *       upstream only shrinks the stack inside the hardcore branch.</li>
 *   <li>{@code meta == 0 && hardcore}: the item is consumed unless the player
 *       is in creative mode ({@code consumeItem == !creative}) for both
 *       remaining outcomes:
 *     <ul>
 *       <li>{@code lives >= maxLives} -> {@link Action#FULL_LIVES}, lives
 *           unchanged (not incremented);</li>
 *       <li>otherwise -> {@link Action#ADDED}, {@code livesAfter == lives + 1}
 *           with no extra clamp (upstream relies on the maximum check plus
 *           {@code LifeDatabase.setLives}); consequently {@code maxLives <= 0}
 *           always lands in {@link Action#FULL_LIVES} for non-negative
 *           lives.</li>
 *     </ul>
 *   </li>
 * </ul>
 *
 * <p><b>Ordering quirk preserved from upstream:</b> in hardcore the item is
 * consumed <em>before</em> the maximum check, so a non-creative player who is
 * already at the maximum still loses the heart and only receives the "full
 * lives" outcome. This is expressed by {@code consumeItem == true} together
 * with {@link Action#FULL_LIVES}.</p>
 *
 * <p>Negative {@code lives} values are not rejected; upstream would simply add
 * one to them, so {@link Action#ADDED} with {@code livesAfter == lives + 1} is
 * returned for any {@code lives < maxLives}, including negative values.</p>
 */
public final class ExtraLifeRules {

    private ExtraLifeRules() {
    }

    /** What the item use results in. */
    public enum Action {
        /** Wrong item metadata; the item does nothing. */
        IGNORED,
        /** Hardcore is off; the item does nothing (and is not consumed). */
        DISABLED,
        /** Hardcore is on and the player is already at the maximum. */
        FULL_LIVES,
        /** Hardcore is on and one life was added. */
        ADDED
    }

    /**
     * Outcome of using the item.
     *
     * @param action      what happened
     * @param livesAfter  the life count after the use (unchanged for
     *                    {@link Action#IGNORED}, {@link Action#DISABLED} and
     *                    {@link Action#FULL_LIVES})
     * @param consumeItem whether the caller must shrink the stack by one
     */
    public record Outcome(Action action, int livesAfter, boolean consumeItem) {
    }

    /**
     * Decides the effect of right-clicking the extra-life item.
     *
     * @param meta     the item's damage/metadata; only {@code 0} is usable
     * @param hardcore whether hardcore mode is enabled
     * @param creative whether the using player is in creative mode
     * @param lives    the player's current life count (negative values are
     *                 accepted)
     * @param maxLives the configured maximum life count
     * @return the decision, never {@code null}
     */
    public static Outcome use(int meta, boolean hardcore, boolean creative, int lives, int maxLives) {
        if (meta != 0) {
            return new Outcome(Action.IGNORED, lives, false);
        }
        if (!hardcore) {
            return new Outcome(Action.DISABLED, lives, false);
        }
        boolean consume = !creative;
        if (lives >= maxLives) {
            return new Outcome(Action.FULL_LIVES, lives, consume);
        }
        return new Outcome(Action.ADDED, lives + 1, consume);
    }
}
