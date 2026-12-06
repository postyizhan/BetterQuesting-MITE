package com.github.postyizhan.betterquesting.compat.questbook;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.platform.fml.client.QuestListScreenOpener;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import huix.glacier.registry.util.SimpleRegistry;
import huix.glacier.util.Identifier;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import moddedmite.rustedironcore.api.event.events.CraftingRecipeRegisterEvent;
import net.minecraft.Item;
import net.minecraft.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class QuestBookCompatTest {
    private Item testBook;

    @AfterEach
    void clearTestState() {
        QuestBookCompat.registerClient(null);
        if (testBook != null) Item.itemsList[testBook.itemID] = null;
    }

    @Test
    void registeredBookResolvesByIdAndItsIconIsPackaged() throws IOException {
        var registry = new RegistryRemapper<Item>(new SimpleRegistry<>(), RegistryIds.ITEMS, "Item", "Items");
        var recipes = new CraftingRecipeRegisterEvent(new ArrayList<>());
        QuestBookCompat.registerContent(recipes, registry.getRegistry());
        testBook = recipes.getShapeless().get(0).result.getItem();
        var id = new Identifier("betterquesting:quest_book");
        Item book = registry.getRegistry().getValue(id);
        assertInstanceOf(QuestBookItem.class, book);
        assertSame(testBook, book);
        assertEquals(book.itemID, registry.getRegistry().getRawID(book));
        assertSame(book, Item.getItem(book.itemID));
        assertEquals("item.betterquesting.quest_book", book.getUnlocalizedName());
        assertTrue(book.hasMaterial(Material.paper));
        assertTrue(book.hasMaterial(Material.leather));

        var icons = new ArrayList<String>();
        book.registerIcons(icon -> {
            icons.add(icon);
            return null;
        });
        assertEquals(List.of("betterquesting:quest_book"), icons);
        var icon = new Identifier(icons.get(0));
        try (var png = getClass().getResourceAsStream(
            "/assets/" + icon.getNamespace() + "/textures/items/" + icon.getPath() + ".png")) {
            assertNotNull(png);
            var image = ImageIO.read(png);
            assertNotNull(image);
            assertEquals(16, image.getWidth());
            assertEquals(16, image.getHeight());
        }
    }

    @Test
    void shapelessRecipeUsesOneBookAndOnePaperAndProducesOneQuestBook() {
        var registry = new RegistryRemapper<Item>(new SimpleRegistry<>(), RegistryIds.ITEMS, "Item", "Items");
        var recipes = new CraftingRecipeRegisterEvent(new ArrayList<>());
        QuestBookCompat.registerContent(recipes, registry.getRegistry());
        var recipe = recipes.getShapeless().get(0);
        testBook = recipe.result.getItem();
        assertTrue(recipes.getShaped().isEmpty());
        assertEquals(1, recipes.getShapeless().size());
        assertArrayEquals(new Object[] {Item.book, Item.paper}, recipe.inputs);
        assertEquals(1, recipe.result.stackSize);
        assertInstanceOf(QuestBookItem.class, testBook);
    }

    @Test
    void clientRightClickInvokesTheOpenerOnce() {
        var opens = new AtomicInteger();
        QuestBookCompat.registerClient(() -> {
            opens.incrementAndGet();
            return true;
        });
        assertTrue(QuestBookCompat.onRightClick(true));
        assertEquals(1, opens.get());
    }

    @Test
    void clientRightClickWithoutAGuiIsSafe() {
        assertFalse(QuestBookCompat.onRightClick(true));
        QuestBookCompat.registerClient(QuestListScreenOpener::openQuestList);
        assertFalse(QuestBookCompat.onRightClick(true));
    }

    @Test
    void serverAcceptsTheUseWithoutCallingTheClientOpener() {
        var opens = new AtomicInteger();
        QuestBookCompat.registerClient(() -> opens.incrementAndGet() > 0);
        assertTrue(QuestBookCompat.onRightClick(false));
        assertEquals(0, opens.get());
    }
}
