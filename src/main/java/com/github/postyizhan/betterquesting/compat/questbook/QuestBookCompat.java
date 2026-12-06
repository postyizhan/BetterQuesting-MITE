package com.github.postyizhan.betterquesting.compat.questbook;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.compat.SimpleRegistryCompat;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import huix.glacier.util.Identifier;
import java.util.function.BooleanSupplier;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.api.event.events.CraftingRecipeRegisterEvent;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.xiaoyu233.fml.FishModLoader;
import net.xiaoyu233.fml.reload.utils.IdUtil;

public final class QuestBookCompat {
    static final Identifier ITEM_ID = new Identifier(BetterQuestingConstants.MOD_ID, "quest_book");
    private static final String ENABLED_PROPERTY = "bq.compat.questBook";
    private static BooleanSupplier openQuestList;

    private QuestBookCompat() {}

    public static void register() {
        if (!Boolean.parseBoolean(System.getProperty(ENABLED_PROPERTY, "true"))
            || FishModLoader.getModContainer("rusted_iron_core").isEmpty()) return;

        Handlers.Crafting.register(event -> {
            try {
                var registry = RegistryRemapper.<Item>getRegistryRemapper(RegistryIds.ITEMS).getRegistry();
                registerContent(event, registry);
            } catch (RuntimeException | LinkageError failure) {
                BetterQuestingMod.LOGGER.warn("Could not register the BetterQuesting quest book", failure);
            }
        });
    }

    static void registerContent(CraftingRecipeRegisterEvent event, SimpleRegistryCompat<?, Item> items) {
        int constructorId = IdUtil.getNextItemID();
        // MITE adds 256 to the constructor ID and inserts the item into its raw table.
        int rawId = constructorId + 256;
        if (rawId >= Item.itemsList.length || Item.itemsList[rawId] != null
            || items.getValue(items.toKeyType(ITEM_ID)) != null) {
            throw new IllegalStateException("Quest book item ID is unavailable: " + rawId);
        }
        var book = new QuestBookItem(constructorId);
        items.register(book.itemID, ITEM_ID, book);
        event.registerShapelessRecipe(new ItemStack(book), true, Item.book, Item.paper);
    }

    public static void registerClient(BooleanSupplier opener) {
        openQuestList = opener;
    }

    static boolean onRightClick(boolean clientSide) {
        // The server accepts the action selected by the client without opening a screen.
        if (!clientSide) return true;
        return openQuestList != null && openQuestList.getAsBoolean();
    }
}
