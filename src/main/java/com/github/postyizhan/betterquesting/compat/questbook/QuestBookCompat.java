package com.github.postyizhan.betterquesting.compat.questbook;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.compat.SimpleRegistryCompat;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import huix.glacier.util.Identifier;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.api.event.events.CraftingRecipeRegisterEvent;
import moddedmite.rustedironcore.api.event.events.CraftingRecipeRegisterEvent.RecipeArgs;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.xiaoyu233.fml.FishModLoader;
import net.xiaoyu233.fml.reload.utils.IdUtil;

public final class QuestBookCompat {
    static final Identifier ITEM_ID = new Identifier(BetterQuestingConstants.MOD_ID, "quest_book");
    private static final String ENABLED_PROPERTY = "bq.compat.questBook";
    private static BooleanSupplier openQuestList;
    private static Item registeredBook;

    private final Path recipeFile;
    private RecipeArgs queuedRecipe;

    QuestBookCompat(Path recipeFile) {
        this.recipeFile = recipeFile;
    }

    public static void register() {
        if (!Boolean.parseBoolean(System.getProperty(ENABLED_PROPERTY, "true"))
            || FishModLoader.getModContainer("rusted_iron_core").isEmpty()) return;

        var questBook = new QuestBookCompat(FishModLoader.CONFIG_DIR.toPath().resolve(QuestBookRecipeConfig.FILE_NAME));
        Handlers.Crafting.register(event -> {
            try {
                var registry = RegistryRemapper.<Item>getRegistryRemapper(RegistryIds.ITEMS).getRegistry();
                questBook.registerContent(event, registry);
            } catch (RuntimeException | LinkageError failure) {
                BetterQuestingMod.LOGGER.warn("Could not register the BetterQuesting quest book", failure);
            }
        });
    }

    void registerContent(CraftingRecipeRegisterEvent event, SimpleRegistryCompat<?, Item> items) {
        Item registered = items.getValue(items.toKeyType(ITEM_ID));
        Item book = registered instanceof QuestBookItem ? registered : registerItem(items, registered);
        registeredBook = book;
        applyRecipe(event, book, QuestBookRecipeConfig.load(recipeFile, items));
    }

    public static Item registeredItem() {
        return registeredBook;
    }

    private static Item registerItem(SimpleRegistryCompat<?, Item> items, Item registered) {
        int constructorId = IdUtil.getNextItemID();
        // MITE adds 256 to the constructor ID and inserts the item into its raw table.
        int rawId = constructorId + 256;
        if (rawId >= Item.itemsList.length || Item.itemsList[rawId] != null || registered != null) {
            throw new IllegalStateException("Quest book item ID is unavailable: " + rawId);
        }
        var book = new QuestBookItem(constructorId);
        items.register(book.itemID, ITEM_ID, book);
        return book;
    }

    private void applyRecipe(CraftingRecipeRegisterEvent event, Item book, QuestBookRecipeConfig config) {
        if (config.ingredients().isEmpty() || hasRecipe(event, book.itemID)) {
            removeQueuedRecipe(event);
            return;
        }

        Object[] inputs = config.ordered() ? shapedInputs(config.ingredients()) : config.ingredients().toArray();
        List<RecipeArgs> queue = config.ordered() ? event.getShaped() : event.getShapeless();
        if (queuedRecipe != null && queue.contains(queuedRecipe) && Arrays.deepEquals(queuedRecipe.inputs, inputs)) {
            return;
        }

        removeQueuedRecipe(event);
        var result = new ItemStack(book);
        queuedRecipe = config.ordered()
            ? event.registerShapedRecipe(result, true, inputs)
            : event.registerShapelessRecipe(result, true, inputs);
    }

    private boolean hasRecipe(CraftingRecipeRegisterEvent event, int bookId) {
        return event.getVanilla().stream().anyMatch(recipe -> producesBook(recipe.getRecipeOutput(), bookId))
            || event.getShaped().stream().anyMatch(recipe -> recipe != queuedRecipe && producesBook(recipe.result, bookId))
            || event.getShapeless().stream().anyMatch(recipe -> recipe != queuedRecipe && producesBook(recipe.result, bookId));
    }

    private static boolean producesBook(ItemStack output, int bookId) {
        return output != null && output.itemID == bookId;
    }

    private void removeQueuedRecipe(CraftingRecipeRegisterEvent event) {
        // RIC installs the queued recipes into both MITE recipe indexes after this event.
        if (queuedRecipe != null) {
            event.getShaped().remove(queuedRecipe);
            event.getShapeless().remove(queuedRecipe);
            queuedRecipe = null;
        }
    }

    private static Object[] shapedInputs(List<Item> ingredients) {
        String slots = "ABCDEFGHI".substring(0, ingredients.size());
        int width = Math.min(3, slots.length());
        String[] pattern = new String[(slots.length() + width - 1) / width];
        for (int row = 0; row < pattern.length; row++) {
            int start = row * width;
            String keys = slots.substring(start, Math.min(start + width, slots.length()));
            pattern[row] = keys + " ".repeat(width - keys.length());
        }
        Object[] inputs = new Object[1 + 2 * slots.length()];
        inputs[0] = pattern;
        for (int i = 0; i < slots.length(); i++) {
            inputs[1 + 2 * i] = slots.charAt(i);
            inputs[2 + 2 * i] = ingredients.get(i);
        }
        return inputs;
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
