package com.github.postyizhan.betterquesting.standard.loot;

/**
 * Pure plan for using the loot-chest item, extracted from upstream
 * {@code bq_standard.items.ItemLootChest.onItemRightClick}.
 *
 * <p>The item's damage value selects one of four behaviours; this class maps it
 * to a {@link UsePlan} and performs no side effects. Inventory changes, world
 * drops, chat/packet sends and GUI opening remain the caller's job.</p>
 *
 * <p>Branches (upstream order):</p>
 * <ul>
 *   <li>{@code meta == 104}: fixed loot list stored in the stack's NBT
 *       ({@link Mode#FIXED_LIST}).</li>
 *   <li>{@code meta == 103}: vanilla loot table ({@link Mode#LOOT_TABLE}).</li>
 *   <li>{@code meta >= 102} (after 103/104 were handled): editor open request
 *       ({@link Mode#EDITOR}); {@code meta >= 105} also lands here.</li>
 *   <li>everything else, including negative metadata: weighted random loot
 *       ({@link Mode#RANDOM}); {@code 101} means "roll a uniform rarity".</li>
 * </ul>
 *
 * <p>Consumption quirks preserved from upstream: 104 and 103 are consumed
 * unless the player is creative (upstream shrinks the client-side stack in the
 * early branch <em>and</em> the server-side stack at the tail; the plan only
 * says "consume unless creative"); the editor branch returns early and is
 * <b>never</b> consumed, whether the editor opens or the permission check
 * refuses.</p>
 */
public final class LootChestRules {

    private LootChestRules() {
    }

    /** Which behaviour the stack's metadata selects. */
    public enum Mode {
        /** Fixed loot list carried in the stack NBT. */
        FIXED_LIST,
        /** Vanilla loot table rolled 1..7 times. */
        LOOT_TABLE,
        /** Editor open request. */
        EDITOR,
        /** Weighted random loot from the loot registry. */
        RANDOM
    }

    /**
     * What the caller must do for one right-click.
     *
     * @param mode       the selected behaviour
     * @param rarity     the rarity passed to the weighted group lookup; only
     *                   meaningful for {@link Mode#RANDOM}
     * @param consumeItem whether the stack must shrink by one
     * @param openEditor whether the loot editor should be opened
     */
    public record UsePlan(Mode mode, float rarity, boolean consumeItem, boolean openEditor) {
    }

    /**
     * Decides the behaviour for the given item metadata.
     *
     * @param meta       the stack's damage value
     * @param creative   whether the using player is in creative mode
     * @param canEdit    whether the player may open the loot editor
     * @param randomRoll a {@code random.nextFloat()}-style value in
     *                   {@code [0, 1)}; only consulted for {@code meta == 101}
     *                   and never clamped
     * @return the plan, never {@code null}
     */
    public static UsePlan plan(int meta, boolean creative, boolean canEdit, float randomRoll) {
        boolean consume = !creative;
        if (meta == 104) {
            return new UsePlan(Mode.FIXED_LIST, 0f, consume, false);
        }
        if (meta == 103) {
            return new UsePlan(Mode.LOOT_TABLE, 0f, consume, false);
        }
        if (meta >= 102) {
            return new UsePlan(Mode.EDITOR, 0f, false, canEdit);
        }
        float rarity = meta == 101 ? randomRoll : Math.max(0, Math.min(100, meta)) / 100f;
        return new UsePlan(Mode.RANDOM, rarity, consume, false);
    }

    /**
     * Number of rolls for a loot-table chest.
     *
     * <p>Upstream uses {@code 1 + player.getRNG().nextInt(7)}, i.e. 1..7. This
     * method clamps its argument into {@code [0, 6]} first so a caller bug
     * cannot produce zero or more than seven rolls; that clamp is a deliberate
     * defensive divergence from upstream, which trusts {@code nextInt(7)}.</p>
     *
     * @param nextInt7 the caller's {@code random.nextInt(7)} result
     * @return a roll count in {@code [1, 7]}
     */
    public static int tableRolls(int nextInt7) {
        return 1 + Math.max(0, Math.min(6, nextInt7));
    }
}
