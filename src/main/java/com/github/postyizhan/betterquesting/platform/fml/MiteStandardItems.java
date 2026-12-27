package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import java.util.function.BooleanSupplier;
import moddedmite.rustedironcore.api.event.Handlers;
import net.minecraft.Item;
import net.xiaoyu233.fml.reload.utils.IdUtil;

/**
 * Defers registration and client hook wiring for {@link ItemGuideBook} and {@link ItemLootChest}
 * off the {@code Item} subclasses themselves.
 *
 * <p>On MITE 1.6.4, invoking static methods on an {@code Item} subclass during mod entrypoint
 * initialization triggers {@code net.minecraft.Item.<clinit>} before {@code Block.<clinit>},
 * causing an {@code AchievementList -> ItemStack(null)} initialization crash.</p>
 */
public final class MiteStandardItems {
    private static Item registeredGuideBook;
    private static Item registeredLootChest;
    private static Runnable openGuideAction;
    private static Runnable openLootEditorAction;
    private static BooleanSupplier editModeTooltipSupplier;

    private MiteStandardItems() {
    }

    public static Item registeredGuideBook() {
        return registeredGuideBook;
    }

    public static Item registeredLootChest() {
        return registeredLootChest;
    }

    public static void registerGuideClient(Runnable openGuide) {
        openGuideAction = openGuide;
    }

    static void openGuideBook() {
        Runnable action = openGuideAction;
        if (action != null) {
            action.run();
        }
    }

    public static void registerLootEditorClient(Runnable openLootEditor) {
        openLootEditorAction = openLootEditor;
    }

    static void openLootEditor() {
        Runnable action = openLootEditorAction;
        if (action != null) {
            action.run();
        }
    }

    public static void registerEditModeTooltipClient(BooleanSupplier supplier) {
        editModeTooltipSupplier = supplier;
    }

    static boolean isEditModeForTooltip() {
        BooleanSupplier supplier = editModeTooltipSupplier;
        if (supplier != null) {
            return supplier.getAsBoolean();
        }
        return Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE));
    }

    static void register() {
        Handlers.Crafting.register(event -> {
            registerGuideBook();
            registerLootChest();
        });
    }

    private static void registerGuideBook() {
        var registry = RegistryRemapper.<Item>getRegistryRemapper(RegistryIds.ITEMS).getRegistry();
        Item existing = registry.getValue(registry.toKeyType(ItemGuideBook.ITEM_ID));
        if (existing instanceof ItemGuideBook book) {
            registeredGuideBook = book;
            return;
        }
        int id = IdUtil.getNextItemID();
        int raw = id + 256;
        if (raw >= Item.itemsList.length || Item.itemsList[raw] != null || existing != null) {
            throw new IllegalStateException("Guide book item ID is unavailable: " + raw);
        }
        var book = new ItemGuideBook(id);
        registry.register(book.itemID, ItemGuideBook.ITEM_ID, book);
        registeredGuideBook = book;
    }

    private static void registerLootChest() {
        var registry = RegistryRemapper.<Item>getRegistryRemapper(RegistryIds.ITEMS).getRegistry();
        Item existing = registry.getValue(registry.toKeyType(ItemLootChest.ITEM_ID));
        if (existing instanceof ItemLootChest chest) {
            registeredLootChest = chest;
            return;
        }
        int id = IdUtil.getNextItemID();
        int raw = id + 256;
        if (raw >= Item.itemsList.length || Item.itemsList[raw] != null || existing != null) {
            throw new IllegalStateException("Loot chest item ID is unavailable: " + raw);
        }
        var chest = new ItemLootChest(id);
        registry.register(chest.itemID, ItemLootChest.ITEM_ID, chest);
        registeredLootChest = chest;
    }
}
