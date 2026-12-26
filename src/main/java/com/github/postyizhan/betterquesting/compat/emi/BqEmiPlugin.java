package com.github.postyizhan.betterquesting.compat.emi;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.compat.emi.QuestEmiRecipeData.QuestRecipeEntry;
import com.github.postyizhan.betterquesting.compat.emi.client.EmiQuestRecipe;
import com.github.postyizhan.betterquesting.compat.questbook.QuestBookCompat;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.platform.fml.BetterQuestingRegistry;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import java.util.List;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ResourceLocation;

/**
 * Optional {@code retroEMI-MITE} plugin registered via the {@code "emi"} entrypoint in
 * {@code fml.mod.json}. Never touches {@code Item}/{@code Block} statics during class init.
 */
public final class BqEmiPlugin implements EmiPlugin {
    public static EmiRecipeCategory CATEGORY;

    public BqEmiPlugin() {
    }

    public static EmiRecipeCategory category() {
        if (CATEGORY == null) {
            CATEGORY = new EmiRecipeCategory(
                new ResourceLocation(BetterQuestingConstants.MOD_ID, "quests", false),
                categoryIcon());
        }
        return CATEGORY;
    }

    private static EmiStack categoryIcon() {
        Item book = QuestBookCompat.registeredItem();
        if (book != null) {
            return EmiStack.of(book);
        }
        Block submitStation = BetterQuestingRegistry.submitStationBlock();
        if (submitStation != null) {
            return EmiStack.of(submitStation);
        }
        return Item.book != null ? EmiStack.of(Item.book) : EmiStack.EMPTY;
    }

    @Override
    public void register(EmiRegistry registry) {
        EmiRecipeCategory cat = category();
        registry.addCategory(cat);

        addWorkstation(registry, cat, QuestBookCompat.registeredItem());
        addWorkstation(registry, cat, BetterQuestingRegistry.submitStationBlock());
        addWorkstation(registry, cat, BetterQuestingRegistry.observationStationBlock());

        registry.addDeferredRecipes(consumer -> {
            try {
                QuestViewContext ctx = QuestViewContext.live();
                if (ctx == null) {
                    return;
                }
                List<QuestRecipeEntry> entries = QuestEmiRecipeData.collect(ctx);
                for (QuestRecipeEntry entry : entries) {
                    EmiQuestRecipe recipe = new EmiQuestRecipe(cat, entry);
                    if (recipe.hasDisplayableStacks()) {
                        consumer.accept(recipe);
                    }
                }
            } catch (RuntimeException | LinkageError failure) {
                BetterQuestingMod.LOGGER.warn("Could not populate BetterQuesting EMI recipes", failure);
            }
        });
    }

    private static void addWorkstation(EmiRegistry registry, EmiRecipeCategory cat, Item item) {
        if (item != null) {
            registry.addWorkstation(cat, EmiStack.of(item));
        }
    }

    private static void addWorkstation(EmiRegistry registry, EmiRecipeCategory cat, Block block) {
        if (block != null) {
            registry.addWorkstation(cat, EmiStack.of(block));
        }
    }
}
