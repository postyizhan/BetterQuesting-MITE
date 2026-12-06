package com.github.postyizhan.betterquesting.compat.questbook;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestListScreenOpener;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.compat.SimpleRegistryCompat;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import huix.glacier.registry.util.SimpleRegistry;
import huix.glacier.util.Identifier;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import moddedmite.rustedironcore.api.event.events.CraftingRecipeRegisterEvent;
import net.minecraft.IRecipe;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Material;
import net.minecraft.ShapelessRecipes;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class QuestBookCompatTest {
    private static final Identifier BOOK_ID = new Identifier("betterquesting:quest_book");

    @TempDir
    Path directory;
    private final SimpleRegistryCompat<?, Item> items =
        new RegistryRemapper<Item>(new SimpleRegistry<>(), RegistryIds.ITEMS, "Item", "Items").getRegistry();
    private final List<IRecipe> installed = new ArrayList<>();
    private final CraftingRecipeRegisterEvent recipes = new CraftingRecipeRegisterEvent(installed);
    private final List<String> warnings = new ArrayList<>();
    private final Logger logger = (Logger) BetterQuestingMod.LOGGER;
    private final AbstractAppender capture = new AbstractAppender("quest book warnings", null, null, true,
        Property.EMPTY_ARRAY) {
        @Override
        public void append(LogEvent event) {
            if (event.getLevel() == Level.WARN) warnings.add(event.getMessage().getFormattedMessage());
        }
    };
    private Path configFile;
    private QuestBookCompat compat;

    @BeforeEach
    void setUp() {
        configFile = directory.resolve("betterquesting-recipes.json");
        compat = new QuestBookCompat(configFile);
        capture.start();
        logger.addAppender(capture);
    }

    @AfterEach
    void clearTestState() {
        logger.removeAppender(capture);
        capture.stop();
        QuestBookCompat.registerClient(null);
        Item book = items.getValue(BOOK_ID);
        if (book instanceof QuestBookItem) Item.itemsList[book.itemID] = null;
    }

    @Test
    void registeredBookResolvesByIdAndItsIconIsPackaged() throws IOException {
        compat.registerContent(recipes, items);
        Item book = items.getValue(BOOK_ID);
        assertInstanceOf(QuestBookItem.class, book);
        assertEquals(book.itemID, items.getRawID(book));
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
        compat.registerContent(recipes, items);

        assertDefaultRecipe();
        assertTrue(warnings.isEmpty());
        assertFalse(Files.exists(configFile));
    }

    @Test
    void disabledLeavesTheBookRegisteredWithoutARecipe() throws IOException {
        // Model a pack that toggles the mode and keeps its old custom settings in the file.
        Files.writeString(configFile, """
            {"questBookRecipe":"disabled","ingredients":[{"id":"missing:item","count":1}]}
            """);
        compat.registerContent(recipes, items);

        Item book = items.getValue(BOOK_ID);
        assertInstanceOf(QuestBookItem.class, book);
        assertSame(book, Item.getItem(book.itemID));
        assertTrue(recipes.getShapeless().isEmpty());
        assertTrue(recipes.getShaped().isEmpty());
        assertTrue(installed.isEmpty());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void customChangeReplacesTheQueuedRecipeAndReapplyingDoesNotDuplicateIt() throws IOException {
        items.register(Item.leather.itemID, new Identifier("example", "hide"), Item.leather);
        Files.writeString(configFile, """
            {"questBookRecipe":"custom","ingredients":[{"id":"example:hide","count":2}]}
            """);
        compat.registerContent(recipes, items);
        Item book = items.getValue(BOOK_ID);
        assertEquals(1, recipes.getShapeless().size());
        var initial = recipes.getShapeless().get(0);
        assertArrayEquals(new Object[] {Item.leather, Item.leather}, initial.inputs);

        compat.registerContent(recipes, items);
        assertEquals(List.of(initial), recipes.getShapeless());

        Files.writeString(configFile, """
            {"questBookRecipe":"custom","ingredients":[{"id":"example:hide","count":3}]}
            """);
        compat.registerContent(recipes, items);
        assertEquals(1, recipes.getShapeless().size());
        assertArrayEquals(new Object[] {Item.leather, Item.leather, Item.leather}, recipes.getShapeless().get(0).inputs);

        Files.writeString(configFile, """
            {
              "ordered":true,
              "ingredients":[{"id":"minecraft:paper","count":3},{"id":"example:hide","count":1}],
              "questBookRecipe":"custom"
            }
            """);
        compat.registerContent(recipes, items);
        assertTrue(recipes.getShapeless().isEmpty());
        assertEquals(1, recipes.getShaped().size());
        var changed = recipes.getShaped().get(0);
        assertArrayEquals(new Object[] {new String[] {"ABC", "D  "},
            'A', Item.paper, 'B', Item.paper, 'C', Item.paper, 'D', Item.leather}, changed.inputs);
        assertSame(book, changed.result.getItem());
        assertEquals(1, changed.result.stackSize);

        compat.registerContent(recipes, items);
        assertEquals(List.of(changed), recipes.getShaped());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void disabledClearsTheQueuedQuestBookRecipeOnly() throws IOException {
        compat.registerContent(recipes, items);
        var other = recipes.registerShapelessRecipe(new ItemStack(Item.paper), true, Item.book);

        Files.writeString(configFile, "{\"questBookRecipe\":\"disabled\"}");
        compat.registerContent(recipes, items);

        assertEquals(List.of(other), recipes.getShapeless());
        assertTrue(recipes.getShaped().isEmpty());
    }

    @Test
    void numericItemIdsCanFillAllNineSlots() throws IOException {
        Files.writeString(configFile, """
            {"questBookRecipe":"custom","ingredients":[{"id":"mite:%d","count":8},{"id":"%d","count":1}]}
            """.formatted(Item.paper.itemID, Item.book.itemID));
        compat.registerContent(recipes, items);

        assertEquals(1, recipes.getShapeless().size());
        assertArrayEquals(new Object[] {Item.paper, Item.paper, Item.paper, Item.paper, Item.paper,
            Item.paper, Item.paper, Item.paper, Item.book}, recipes.getShapeless().get(0).inputs);
        assertTrue(warnings.isEmpty());
    }

    @Test
    void alreadyInstalledQuestBookRecipePreventsAnotherRegistration() {
        compat.registerContent(recipes, items);
        var result = recipes.getShapeless().get(0).result;
        // Use the quest book as the fixture ingredient to keep MITE's item recipe indexes local to this test.
        var existing = new ShapelessRecipes(result, List.of(result.copy()), true);
        installed.add(existing);
        var nextEvent = new CraftingRecipeRegisterEvent(installed);

        new QuestBookCompat(configFile).registerContent(nextEvent, items);

        assertEquals(List.of(existing), installed);
        assertTrue(nextEvent.getShapeless().isEmpty());
        assertTrue(nextEvent.getShaped().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{\"questBookRecipe\":\"disabled\"", "{\"questBookRecipe\"=\"disabled\"}",
        "{\"questBookRecipe\":\"disabled\"} true", "{\"questBookRecipe\":\"off\"}", "{}",
        "{\"questBookRecipe\":\"enabled\",\"questBookRecipe\":\"disabled\"}"})
    void damagedConfigWarnsAndUsesTheDefaultRecipe(String contents) throws IOException {
        Files.writeString(configFile, contents);
        compat.registerContent(recipes, items);

        assertDefaultRecipe();
        assertFallbackWarning("betterquesting-recipes.json");
        assertEquals(contents, Files.readString(configFile));
    }

    @Test
    void unknownItemFallsBackToTheEntireDefaultRecipeWithWarning() throws IOException {
        Files.writeString(configFile, """
            {
              "questBookRecipe":"custom", "ordered":true,
              "ingredients":[{"id":"minecraft:paper","count":1},{"id":"missing:item","count":1}]
            }
            """);
        compat.registerContent(recipes, items);

        assertDefaultRecipe();
        assertFallbackWarning("missing:item");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "10", "1.5", "\"2\"", "2147483648"})
    void invalidCountWarnsAndUsesTheDefaultRecipe(String count) throws IOException {
        Files.writeString(configFile, """
            {"questBookRecipe":"custom","ingredients":[{"id":"minecraft:paper","count":%s}]}
            """.formatted(count));
        compat.registerContent(recipes, items);

        assertDefaultRecipe();
        assertFallbackWarning("count");
    }

    @Test
    void customIngredientsMustFitTheCraftingGridTogether() throws IOException {
        Files.writeString(configFile, """
            {"questBookRecipe":"custom","ingredients":[{"id":"minecraft:paper","count":8},
              {"id":"minecraft:book","count":2}]}
            """);
        compat.registerContent(recipes, items);

        assertDefaultRecipe();
        assertFallbackWarning("nine crafting slots");
    }

    @Test
    void packagedRecipeExampleCanBeCopiedAsTheConfig() throws IOException {
        try (var example = getClass().getResourceAsStream("/betterquesting-recipes.example.json")) {
            assertNotNull(example);
            Files.copy(example, configFile);
        }
        compat.registerContent(recipes, items);

        assertDefaultRecipe();
        assertTrue(warnings.isEmpty());
    }

    private void assertDefaultRecipe() {
        assertTrue(recipes.getShaped().isEmpty());
        assertEquals(1, recipes.getShapeless().size());
        var recipe = recipes.getShapeless().get(0);
        assertArrayEquals(new Object[] {Item.book, Item.paper}, recipe.inputs);
        assertEquals(1, recipe.result.stackSize);
        assertSame(items.getValue(BOOK_ID), recipe.result.getItem());
    }

    private void assertFallbackWarning(String text) {
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("using the default recipe"));
        assertTrue(warnings.get(0).contains(text));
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
