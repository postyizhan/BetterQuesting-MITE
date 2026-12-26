package com.github.postyizhan.betterquesting.compat.emi;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.ItemStack;

/**
 * Classloading isolation boundary for {@code dev.emi.emi.api.*} lookups.
 * Only invoke through {@link EmiCompat} after {@link EmiCompat#isAvailable()} succeeds.
 */
final class EmiLookupBridge {
    private EmiLookupBridge() {
    }

    static boolean displayRecipes(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        EmiStack emiStack = EmiStack.of(stack);
        if (emiStack.isEmpty()) {
            return false;
        }
        EmiApi.displayRecipes(emiStack);
        return true;
    }

    static boolean displayUses(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        EmiStack emiStack = EmiStack.of(stack);
        if (emiStack.isEmpty()) {
            return false;
        }
        EmiApi.displayUses(emiStack);
        return true;
    }
}
