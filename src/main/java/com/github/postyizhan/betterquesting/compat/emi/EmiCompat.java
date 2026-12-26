package com.github.postyizhan.betterquesting.compat.emi;

import net.minecraft.ItemStack;
import net.xiaoyu233.fml.FishModLoader;

/**
 * Optional soft-dependency bridge for {@code retroEMI-MITE}. Contains zero {@code dev.emi.emi.*}
 * references so BetterQuesting runs cleanly when EMI is not installed.
 */
public final class EmiCompat {
    private static final String EMI_MOD_ID = "emi";
    private static final String EMI_API_CLASS = "dev.emi.emi.api.EmiApi";

    private static volatile Boolean cachedAvailable;

    private EmiCompat() {
    }

    public static boolean isAvailable() {
        Boolean cached = cachedAvailable;
        if (cached != null) {
            return cached;
        }
        boolean available = probeAvailability();
        cachedAvailable = available;
        return available;
    }

    private static boolean probeAvailability() {
        try {
            if (FishModLoader.getModContainer(EMI_MOD_ID).isEmpty()) {
                return false;
            }
        } catch (LinkageError | RuntimeException ignored) {
            return false;
        }
        try {
            Class.forName(EMI_API_CLASS, false, EmiCompat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    public static boolean displayRecipes(ItemStack stack) {
        if (stack == null || !isAvailable()) {
            return false;
        }
        try {
            return EmiLookupBridge.displayRecipes(stack);
        } catch (LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    public static boolean displayUses(ItemStack stack) {
        if (stack == null || !isAvailable()) {
            return false;
        }
        try {
            return EmiLookupBridge.displayUses(stack);
        } catch (LinkageError | RuntimeException ignored) {
            return false;
        }
    }
}
