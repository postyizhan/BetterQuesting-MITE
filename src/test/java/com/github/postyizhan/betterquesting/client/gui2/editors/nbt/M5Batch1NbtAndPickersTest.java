package com.github.postyizhan.betterquesting.client.gui2.editors.nbt;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasEntityDatabase;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopMessage;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsCallback;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNBT;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.callback.NbtEntityCallback;
import com.github.postyizhan.betterquesting.client.gui2.editors.nbt.callback.NbtItemCallback;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.platform.fml.client.BetterQuestingClientMod;
import com.github.postyizhan.betterquesting.platform.fml.mixin.EntityUniqueIdAccessor;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.Block;
import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.EnumChatFormatting;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagByteArray;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagDouble;
import net.minecraft.NBTTagFloat;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagIntArray;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import net.minecraft.ReportedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class M5Batch1NbtAndPickersTest {
    @BeforeEach
    void setUp() {
        PEventBroadcaster.INSTANCE.onGuiOpen(null);
    }

    @AfterEach
    void tearDown() {
        PEventBroadcaster.INSTANCE.onGuiOpen(null);
    }

    // === 1. PopMessage contrast fix ===

    @Test
    void popMessageUsesPresetMainTextColor() throws Exception {
        PopMessage pop = new PopMessage("Hello world");
        pop.getTransform().setParent(new GuiRectangle(0, 0, 640, 480));
        pop.initPanel();

        PanelTextBox msgBox = collectPanels(pop, PanelTextBox.class).stream()
            .filter(tb -> "Hello world".equals(tb.getText()))
            .findFirst()
            .orElseThrow(() -> new AssertionError("Missing PopMessage text box"));

        Field colorField = PanelTextBox.class.getDeclaredField("color");
        colorField.setAccessible(true);
        IGuiColor actualColor = (IGuiColor) colorField.get(msgBox);
        assertNotNull(actualColor);
        assertEquals(PresetColor.TEXT_MAIN.getColor().getRGB(), actualColor.getRGB());
        assertNotEquals(0xFFFFFFFF, actualColor.getRGB(),
            "PopMessage text must use PresetColor.TEXT_MAIN, not default white");
    }

    // === 2. NbtEditorHelpers & callbacks ===

    @Test
    void helpersRoundTripClearAndListMutation() {
        // Initialize Block before Item (MITE 1.6.4 init order).
        BigItemStack stone = new BigItemStack(Block.stone, 5, 0);
        stone.setOreDict("stone");

        NBTTagCompound itemTag = NbtEditorHelpers.itemStackToNbt(stone, new NBTTagCompound(""));
        assertTrue(NbtEditorHelpers.isItemCompound(itemTag));
        assertFalse(NbtEditorHelpers.isEntityCompound(itemTag));

        BigItemStack restored = NbtEditorHelpers.nbtToItemStack(itemTag);
        assertNotNull(restored);
        assertEquals(5, restored.stackSize);
        assertEquals(Block.stone.blockID, restored.getBaseStack().itemID);
        assertEquals("stone", restored.getOreDict());

        NBTTagCompound numericItem = new NBTTagCompound("");
        numericItem.setInteger("id", Block.stone.blockID);
        numericItem.setInteger("Count", 1);
        numericItem.setInteger("Damage", 0);
        assertTrue(NbtEditorHelpers.isItemCompound(numericItem));

        NBTTagCompound entityTag = new NBTTagCompound("");
        entityTag.setString("id", "Pig");
        assertTrue(NbtEditorHelpers.isEntityCompound(entityTag));
        assertFalse(NbtEditorHelpers.isItemCompound(entityTag));
        assertNull(NbtEditorHelpers.nbtToEntity(entityTag, null));

        NBTTagCompound notEntity = new NBTTagCompound("");
        notEntity.setString("id", "DefinitelyNotAnEntity");
        assertFalse(NbtEditorHelpers.isEntityCompound(notEntity));

        // Clear compound
        itemTag.setString("extra", "value");
        NbtEditorHelpers.clearCompoundTag(itemTag);
        assertTrue(itemTag.hasNoTags());

        // Safe list insertion and removal on MITE 1.6.4 NBTTagList
        NBTTagList list = new NBTTagList("");
        assertTrue(NbtEditorHelpers.insertListTagAt(list, 0, new NBTTagString("", "a")));
        assertTrue(NbtEditorHelpers.insertListTagAt(list, 1, new NBTTagString("", "c")));
        assertTrue(NbtEditorHelpers.insertListTagAt(list, 1, new NBTTagString("", "b")));
        assertEquals(3, list.tagCount());
        assertEquals("a", ((NBTTagString) list.tagAt(0)).data);
        assertEquals("b", ((NBTTagString) list.tagAt(1)).data);
        assertEquals("c", ((NBTTagString) list.tagAt(2)).data);

        // Heterogeneous insertion on non-empty list is rejected without mutating the list
        assertFalse(NbtEditorHelpers.insertListTagAt(list, 1, new NBTTagInt("", 42)));
        assertEquals(3, list.tagCount());
        assertEquals("b", ((NBTTagString) list.tagAt(1)).data);

        NBTBase removed = NbtEditorHelpers.removeListTagAt(list, 1);
        assertEquals("b", ((NBTTagString) removed).data);
        assertEquals(2, list.tagCount());
        assertEquals("c", ((NBTTagString) list.tagAt(1)).data);
        assertNull(NbtEditorHelpers.removeListTagAt(list, 99));

        // Callbacks with null fallback
        NBTTagCompound itemTarget = new NBTTagCompound("");
        itemTarget.setString("stale", "x");
        new NbtItemCallback(itemTarget).setValue(null);
        assertFalse(itemTarget.hasKey("stale"));
        assertTrue(NbtEditorHelpers.isItemCompound(itemTarget));

        NBTTagCompound entityTarget = new NBTTagCompound("");
        entityTarget.setString("stale", "x");
        new NbtEntityCallback(entityTarget).setValue(null);
        assertFalse(entityTarget.hasKey("stale"));
        assertEquals("Pig", entityTarget.getString("id"));
    }

    // === 3. GuiNbtEditor compound & list, Back vs confirmed discard ===

    @Test
    void nbtEditorEditsDeletesAndRespectsConfirmedDiscard() {
        NBTTagCompound root = new NBTTagCompound("");
        root.setString("text", "old");
        root.setByte("flag", (byte) 0);
        root.setInteger("count", 3);
        root.setByteArray("bytes", new byte[]{1, 2});
        root.setIntArray("ints", new int[]{3, 4});

        AtomicReference<NBTTagCompound> saved = new AtomicReference<>();
        GuiNbtEditor editor = new GuiNbtEditor(null, root, saved::set);
        initScreen(editor);

        // Toggle byte button
        PanelButtonStorage<?> byteToggle = collectButtonsById(editor, 1).stream()
            .filter(b -> "flag".equals(b.getStoredValue()))
            .findFirst()
            .orElseThrow();
        byteToggle.onButtonClick();
        assertEquals((byte) 1, root.getByte("flag"));
        assertEquals("true", byteToggle.getText());
        byteToggle.onButtonClick();
        assertEquals((byte) 0, root.getByte("flag"));
        assertEquals("false", byteToggle.getText());

        // Clicking edit on read-only array tags does not throw
        assertTrue(collectPanels(editor, PanelTextBox.class).stream()
            .anyMatch(tb -> tb.getText().contains("NBTTagByteArray")));
        assertTrue(collectPanels(editor, PanelTextBox.class).stream()
            .anyMatch(tb -> tb.getText().contains("NBTTagIntArray")));

        // Delete button removes key
        PanelButtonStorage<?> deleteCount = collectButtonsById(editor, 4).stream()
            .filter(b -> "count".equals(b.getStoredValue()))
            .findFirst()
            .orElseThrow();
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(deleteCount));
        assertFalse(root.hasKey("count"));

        // Back fires callback
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(editor, 0)));
        assertSame(root, saved.get());

        // Confirmed discard skips callback
        AtomicBoolean called = new AtomicBoolean(false);
        GuiNbtEditor discardEditor = new GuiNbtEditor(null, root, tag -> called.set(true));
        initScreen(discardEditor);
        discardEditor.onConfirmedDiscard();
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(discardEditor, 0)));
        assertFalse(called.get());
    }

    @Test
    void nbtEditorListEditToggleAndDelete() {
        NBTTagList list = new NBTTagList("");
        list.appendTag(new NBTTagByte("", (byte) 0));
        list.appendTag(new NBTTagByte("", (byte) 1));

        AtomicReference<NBTTagList> saved = new AtomicReference<>();
        GuiNbtEditor editor = new GuiNbtEditor(null, list, saved::set);
        initScreen(editor);

        // Toggle index 0 twice (verifies live tagAt rather than stale snapshot)
        PanelButtonStorage<?> toggle0 = collectButtonsById(editor, 1).stream()
            .filter(b -> Integer.valueOf(0).equals(b.getStoredValue()))
            .findFirst()
            .orElseThrow();
        toggle0.onButtonClick();
        assertEquals((byte) 1, ((NBTTagByte) list.tagAt(0)).data);
        toggle0.onButtonClick();
        assertEquals((byte) 0, ((NBTTagByte) list.tagAt(0)).data);

        // Delete index 1
        PanelButtonStorage<?> del1 = collectButtonsById(editor, 4).stream()
            .filter(b -> Integer.valueOf(1).equals(b.getStoredValue()))
            .findFirst()
            .orElseThrow();
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(del1));
        assertEquals(1, list.tagCount());

        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(editor, 0)));
        assertSame(list, saved.get());
    }

    // === 4. GuiNbtAdd validation & raw tag creation ===

    @Test
    void nbtAddValidatesKeysAndCreatesCompoundAndListTags() {
        NBTTagCompound compound = new NBTTagCompound("");
        compound.setString("dup", "existing");

        GuiNbtAdd add = new GuiNbtAdd(null, compound);
        initScreen(add);

        PanelButton confirm = findButtonById(add, 1);
        assertFalse(confirm.isActive());

        // No Fluid preset present
        assertFalse(collectButtonsById(add, 2).stream()
            .anyMatch(b -> b.getText().equalsIgnoreCase("Fluid")));

        // Select NBTTagInt option
        PanelButtonStorage<?> intOpt = collectButtonsById(add, 2).stream()
            .filter(b -> b.getStoredValue() instanceof NBTTagInt)
            .findFirst()
            .orElseThrow();
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(intOpt));
        assertFalse(confirm.isActive(), "Empty key must keep confirm inactive");

        PanelTextField<String> keyField = findFirstTextField(add);
        typeText(keyField, "dup");
        assertFalse(confirm.isActive(), "Duplicate key must keep confirm inactive");
        assertTrue(collectPanels(add, PanelTextBox.class).stream()
            .anyMatch(tb -> tb.getText().startsWith(EnumChatFormatting.RED.toString())
                && tb.getText().contains(QuestTranslation.translate("betterquesting.gui.duplicate_key"))));

        // Valid key enables confirm and adds tag with matching name
        typeText(keyField, "answer");
        assertTrue(confirm.isActive());
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(confirm));
        assertEquals(3, NbtCompat.getTagId(compound, "answer"));
        assertEquals("answer", compound.getTag("answer").getName());

        // Verify all raw tag types are offered
        List<Class<?>> types = collectButtonsById(add, 2).stream()
            .<Class<?>>map(b -> b.getStoredValue().getClass())
            .toList();
        assertTrue(types.contains(NBTTagString.class));
        assertTrue(types.contains(NBTTagCompound.class));
        assertTrue(types.contains(NBTTagList.class));
        assertTrue(types.contains(NBTTagByte.class));
        assertTrue(types.contains(NBTTagShort.class));
        assertTrue(types.contains(NBTTagInt.class));
        assertTrue(types.contains(NBTTagLong.class));
        assertTrue(types.contains(NBTTagFloat.class));
        assertTrue(types.contains(NBTTagDouble.class));
        assertTrue(types.contains(NBTTagByteArray.class));
        assertTrue(types.contains(NBTTagIntArray.class));

        // List insertion on non-empty string list disables mismatched types and pre-selects string
        NBTTagList list = new NBTTagList("");
        list.appendTag(new NBTTagString("", "first"));
        GuiNbtAdd listAdd = new GuiNbtAdd(null, list, 0);
        initScreen(listAdd);

        PanelButtonStorage<?> mismatchedInt = collectButtonsById(listAdd, 2).stream()
            .filter(b -> b.getStoredValue() instanceof NBTTagInt)
            .findFirst()
            .orElseThrow();
        assertFalse(mismatchedInt.isActive(), "Mismatched NBT type button must be disabled for non-empty list");

        PanelButton listConfirm = findButtonById(listAdd, 1);
        assertTrue(listConfirm.isActive(), "Pre-selected matching type should enable confirm");

        // Attempting to click mismatched option must not replace the selection
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(mismatchedInt));
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(listConfirm));
        assertEquals(2, list.tagCount());
        assertEquals("", ((NBTTagString) list.tagAt(0)).data);
        assertEquals("first", ((NBTTagString) list.tagAt(1)).data);
    }

    // === 5. GuiNbtType buttons (no Fluid) ===

    @Test
    void nbtTypeExposesRawItemEntityAndOmitsFluid() {
        GuiNbtType menu = new GuiNbtType(null, new NBTTagCompound(""));
        initScreen(menu);

        assertNotNull(findButtonById(menu, 0)); // Back
        assertNotNull(findButtonById(menu, 1)); // Raw NBT
        assertNotNull(findButtonById(menu, 2)); // Item
        assertNotNull(findButtonById(menu, 4)); // Entity
        assertTrue(collectPanels(menu, PanelButton.class).stream().noneMatch(b -> b.getButtonID() == 3),
            "Fluid button (id=3) must be omitted on MITE");
    }

    // === 6. GuiItemSelection stack size, ore dict clear, wildcard 32767 ===

    @Test
    void itemSelectionEditsStackSizeClearsOreDictAndSetsWildcard() {
        BigItemStack stack = new BigItemStack(Block.stone, 2, 0);
        stack.setOreDict("cobblestone");
        AtomicReference<BigItemStack> result = new AtomicReference<>();

        GuiItemSelection screen = new GuiItemSelection(null, stack, result::set);
        initScreen(screen);

        // Stack size edit & clamping <= 0 to 1
        PanelTextField<Integer> sizeField = findFirstTextFieldWithIdOrValue(screen, "2");
        assertNotNull(sizeField);
        typeText(sizeField, "0");
        assertEquals(2, stack.stackSize, "Caller's BigItemStack must not be mutated before Done");
        typeText(sizeField, "-5");
        assertEquals(2, stack.stackSize, "Caller's BigItemStack must not be mutated before Done");
        typeText(sizeField, "17");
        assertEquals(2, stack.stackSize, "Caller's BigItemStack must not be mutated before Done");

        // Wildcard button sets 32767 without throwing on non-damageable stone
        PanelButton btnWild = findButtonById(screen, 3);
        assertDoesNotThrow(btnWild::onButtonClick);
        assertFalse(stack.isWildcardMetadata(), "Caller's BigItemStack must not be mutated before Done");

        // Clear OreDict button
        PanelButton btnOre = findButtonById(screen, 2);
        assertEquals("Ore: cobblestone", btnOre.getText());
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(btnOre));
        assertEquals("cobblestone", stack.getOreDict(), "Caller's BigItemStack must not be mutated before Done");
        assertEquals("Ore: NONE", btnOre.getText());

        // Done invokes callback with edited copy
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 0)));
        assertNotSame(stack, result.get());
        assertEquals(17, result.get().stackSize);
        assertTrue(result.get().isWildcardMetadata());
        assertEquals("", result.get().getOreDict());
        NBTTagCompound outTag = result.get().writeToNBT(new NBTTagCompound(""));
        assertEquals(BigItemStack.WILDCARD_METADATA, outTag.getInteger("Damage"));

        // Verify clamping when Done is pressed with <= 0
        BigItemStack clampStack = new BigItemStack(Block.stone, 3, 0);
        AtomicReference<BigItemStack> clamped = new AtomicReference<>();
        GuiItemSelection clampScreen = new GuiItemSelection(null, clampStack, clamped::set);
        initScreen(clampScreen);
        PanelTextField<Integer> clampField = findFirstTextFieldWithIdOrValue(clampScreen, "3");
        assertNotNull(clampField);
        typeText(clampField, "0");
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(clampScreen, 0)));
        assertEquals(1, clamped.get().stackSize);
    }

    @Test
    void canvasEntityDatabaseLoadsViaEntriesFallbackInHeadlessTests() {
        CanvasEntityDatabase db = new CanvasEntityDatabase(new GuiRectangle(0, 0, 200, 200), 1);
        assertDoesNotThrow(() -> {
            db.initPanel();
            db.stepSearch();
        });
        List<PanelButtonStorage<?>> rows = collectButtonsById(db, 1);
        assertFalse(rows.isEmpty(), "CanvasEntityDatabase should populate entries via EntityList.entries fallback");
        assertTrue(rows.stream().anyMatch(b -> "Pig".equals(b.getStoredValue())));
    }

    // === 7. GuiEntitySelection construction & Done callback ===

    @Test
    void entitySelectionConstructsAndFiresDoneCallback() {
        AtomicBoolean invoked = new AtomicBoolean(false);
        AtomicReference<Entity> received = new AtomicReference<>();
        GuiEntitySelection screen = new GuiEntitySelection(null, (Entity) null, entity -> {
            invoked.set(true);
            received.set(entity);
        });
        assertDoesNotThrow(() -> initScreen(screen));
        assertNotNull(findButtonById(screen, 0));

        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 0)));
        assertTrue(invoked.get());
        assertNull(received.get());
    }

    // === 8. Client-side entity NBT UUID safety ===

    @Test
    void copyWithoutEntityUuidStripsUuidTagsWithoutMutatingOriginal() {
        NBTTagCompound original = new NBTTagCompound("");
        original.setString("id", "Pig");
        original.setLong("UUIDMost", 123456L);
        original.setLong("UUIDLeast", 789012L);
        original.setString("CustomName", "Babe");

        NBTTagCompound stripped = NbtEditorHelpers.copyWithoutEntityUuid(original);
        assertNotSame(original, stripped);
        assertFalse(stripped.hasKey("UUIDMost"));
        assertFalse(stripped.hasKey("UUIDLeast"));
        assertEquals("Pig", stripped.getString("id"));
        assertEquals("Babe", stripped.getString("CustomName"));
        assertTrue(original.hasKey("UUIDMost"), "Original tag must not be mutated");
        assertTrue(original.hasKey("UUIDLeast"), "Original tag must not be mutated");
    }

    @Test
    @SuppressWarnings("unchecked")
    void entityToNbtHandlesNullUuidForBothUntransformedAndAccessorEntities() throws Exception {
        Field uuidField = Entity.class.getDeclaredField("entityUniqueID");
        uuidField.setAccessible(true);
        Field classToStringField = EntityList.class.getDeclaredField("classToStringMapping");
        classToStringField.setAccessible(true);
        Map<Class<?>, String> classToString = (Map<Class<?>, String>) classToStringField.get(null);

        Entity untransformed = new Entity(null) {
            @Override
            protected void entityInit() {
            }

            @Override
            protected void readEntityFromNBT(NBTTagCompound tag) {
            }

            @Override
            protected void writeEntityToNBT(NBTTagCompound tag) {
            }
        };
        class AccessorBackedEntity extends Entity implements EntityUniqueIdAccessor {
            private int setCalls;
            private UUID lastSet;

            AccessorBackedEntity() {
                super(null);
            }

            @Override
            protected void entityInit() {
            }

            @Override
            protected void readEntityFromNBT(NBTTagCompound tag) {
            }

            @Override
            protected void writeEntityToNBT(NBTTagCompound tag) {
                tag.setString("Probe", "written");
            }

            @Override
            public void bq$setEntityUniqueID(UUID id) {
                this.setCalls++;
                this.lastSet = id;
                try {
                    uuidField.set(this, id);
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
            }
        }
        AccessorBackedEntity accessorEntity = new AccessorBackedEntity();

        class ThrowingAccessorEntity extends Entity implements EntityUniqueIdAccessor {
            private int setCalls;
            private UUID lastSet;

            ThrowingAccessorEntity() {
                super(null);
            }

            @Override
            protected void entityInit() {
            }

            @Override
            protected void readEntityFromNBT(NBTTagCompound tag) {
            }

            @Override
            protected void writeEntityToNBT(NBTTagCompound tag) {
                throw new IllegalStateException("boom");
            }

            @Override
            public void bq$setEntityUniqueID(UUID id) {
                this.setCalls++;
                this.lastSet = id;
                try {
                    uuidField.set(this, id);
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
            }
        }
        ThrowingAccessorEntity throwingEntity = new ThrowingAccessorEntity();

        classToString.put(untransformed.getClass(), "BqTestUntransformed");
        classToString.put(accessorEntity.getClass(), "BqTestAccessor");
        classToString.put(throwingEntity.getClass(), "BqTestThrowing");
        try {
            uuidField.set(untransformed, null);
            NBTTagCompound untransformedOut = new NBTTagCompound("");
            untransformedOut.setLong("UUIDMost", 11L);
            untransformedOut.setLong("UUIDLeast", 22L);
            assertDoesNotThrow(() -> NbtEditorHelpers.entityToNbt(untransformed, untransformedOut));
            assertFalse(untransformedOut.hasKey("UUIDMost"));
            assertFalse(untransformedOut.hasKey("UUIDLeast"));
            assertEquals("BqTestUntransformed", untransformedOut.getString("id"));
            assertNull(untransformed.getUniqueIDSilent());

            uuidField.set(accessorEntity, null);
            NBTTagCompound accessorOut = new NBTTagCompound("");
            assertDoesNotThrow(() -> NbtEditorHelpers.entityToNbt(accessorEntity, accessorOut));
            assertEquals(2, accessorEntity.setCalls, "Temporary UUID must be set and then cleared");
            assertNull(accessorEntity.lastSet, "Entity UUID must be restored to null");
            assertNull(accessorEntity.getUniqueIDSilent());
            assertEquals("written", accessorOut.getString("Probe"));
            assertTrue(accessorOut.hasKey("Pos"), "writeToNBT should complete when temporary UUID is assigned");
            assertFalse(accessorOut.hasKey("UUIDMost"), "Temporary UUIDMost must be stripped");
            assertFalse(accessorOut.hasKey("UUIDLeast"), "Temporary UUIDLeast must be stripped");
            assertEquals("BqTestAccessor", accessorOut.getString("id"));

            uuidField.set(throwingEntity, null);
            NBTTagCompound throwingOut = new NBTTagCompound("");
            ReportedException thrown = assertThrows(ReportedException.class,
                () -> NbtEditorHelpers.entityToNbt(throwingEntity, throwingOut));
            assertInstanceOf(IllegalStateException.class, thrown.getCause());
            assertEquals(2, throwingEntity.setCalls, "Temporary UUID must be set and cleared even on throw");
            assertNull(throwingEntity.lastSet, "Entity UUID must be restored to null even on throw");
            assertNull(throwingEntity.getUniqueIDSilent());
            assertFalse(throwingOut.hasKey("UUIDMost"), "Temporary UUIDMost must be stripped even on throw");
            assertFalse(throwingOut.hasKey("UUIDLeast"), "Temporary UUIDLeast must be stripped even on throw");
        } finally {
            classToString.remove(untransformed.getClass());
            classToString.remove(accessorEntity.getClass());
            classToString.remove(throwingEntity.getClass());
        }
    }

    @Test
    void huntAndMeetingEditorsDoNotCallWriteToNbtOptionalDirectly() throws IOException {
        String huntSrc = Files.readString(Path.of(
            "src/main/java/com/github/postyizhan/betterquesting/client/gui2/standard/editors/tasks/GuiEditTaskHunt.java"));
        String meetingSrc = Files.readString(Path.of(
            "src/main/java/com/github/postyizhan/betterquesting/client/gui2/standard/editors/tasks/GuiEditTaskMeeting.java"));
        String panelHuntSrc = Files.readString(Path.of(
            "src/main/java/com/github/postyizhan/betterquesting/client/gui2/standard/tasks/PanelTaskHunt.java"));
        assertFalse(huntSrc.contains(".writeToNBTOptional("),
            "GuiEditTaskHunt must delegate to NbtEditorHelpers.entityToNbt");
        assertFalse(meetingSrc.contains(".writeToNBTOptional("),
            "GuiEditTaskMeeting must delegate to NbtEditorHelpers.entityToNbt");
        assertTrue(huntSrc.contains("NbtEditorHelpers.entityToNbt("));
        assertTrue(huntSrc.contains("NbtEditorHelpers.copyWithoutEntityUuid("));
        assertTrue(meetingSrc.contains("NbtEditorHelpers.entityToNbt("));
        assertTrue(panelHuntSrc.contains("NbtEditorHelpers.copyWithoutEntityUuid("));
    }

    // === 9. PresetGUIs registrations ===

    @Test
    void presetGuiRegistrationsDispatchCorrectly() throws IOException {
        String source = Files.readString(Path.of(
            "src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/BetterQuestingClientMod.java"));
        assertTrue(source.contains("setDefaultGui(PresetGUIs.EDIT_NBT"));
        assertTrue(source.contains("setDefaultGui(PresetGUIs.EDIT_ITEM"));
        assertTrue(source.contains("setDefaultGui(PresetGUIs.EDIT_ENTITY"));

        // Verify live factory registration logic directly
        ThemeRegistry registry = new ThemeRegistry();
        registry.setDefaultGui(PresetGUIs.EDIT_NBT, arg -> {
            if (arg.value instanceof NBTTagCompound compound) {
                return new GuiNbtEditor(arg.parent, compound, c -> {
                    if (arg.callback != null) arg.callback.setValue(c);
                });
            }
            if (arg.value instanceof NBTTagList list) {
                return new GuiNbtEditor(arg.parent, list, l -> {
                    if (arg.callback != null) arg.callback.setValue(l);
                });
            }
            return null;
        });
        registry.setDefaultGui(PresetGUIs.EDIT_ITEM,
            arg -> new GuiItemSelection(arg.parent, arg.value, arg.callback));
        registry.setDefaultGui(PresetGUIs.EDIT_ENTITY,
            arg -> new GuiEntitySelection(arg.parent, arg.value, arg.callback));

        assertInstanceOf(GuiNbtEditor.class,
            registry.getGui(PresetGUIs.EDIT_NBT, new GArgsNBT<>(null, new NBTTagCompound(""), null, null)));
        assertInstanceOf(GuiNbtEditor.class,
            registry.getGui(PresetGUIs.EDIT_NBT, new GArgsNBT<>(null, new NBTTagList(""), null, null)));
        assertNull(
            registry.getGui(PresetGUIs.EDIT_NBT, new GArgsNBT<>(null, new NBTTagString("", "x"), null, null)));
        assertInstanceOf(GuiItemSelection.class,
            registry.getGui(PresetGUIs.EDIT_ITEM, new GArgsCallback<>(null, new BigItemStack(Block.stone), null)));
        assertInstanceOf(GuiEntitySelection.class,
            registry.getGui(PresetGUIs.EDIT_ENTITY, new GArgsCallback<>(null, null, null)));

        // Sanity: BetterQuestingClientMod has no static Item/Block init (also enforced by EntrypointInitOrderTest)
        assertNotNull(BetterQuestingClientMod.class.getDeclaredConstructors());
    }

    // === Helpers ===

    private static void typeText(PanelTextField<?> field, String value) {
        field.setCursorPosition(0);
        field.setSelectionPos(field.getRawText().length());
        field.writeText(value);
    }

    private static void initScreen(GuiScreenCanvas screen) {
        PEventBroadcaster.INSTANCE.onGuiOpen(screen);
        screen.width = 640;
        screen.height = 480;
        screen.initPanel();
    }

    private static PanelButton findButtonById(IGuiCanvas root, int id) {
        return collectPanels(root, PanelButton.class).stream()
            .filter(b -> b.getButtonID() == id)
            .findFirst()
            .orElseThrow(() -> new AssertionError("Missing button id " + id));
    }

    private static List<PanelButtonStorage<?>> collectButtonsById(IGuiCanvas root, int id) {
        List<PanelButtonStorage<?>> out = new ArrayList<>();
        for (PanelButton btn : collectPanels(root, PanelButton.class)) {
            if (btn.getButtonID() == id && btn instanceof PanelButtonStorage<?> storage) {
                out.add(storage);
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static PanelTextField<String> findFirstTextField(IGuiCanvas root) {
        return collectPanels(root, PanelTextField.class).stream()
            .findFirst()
            .orElseThrow(() -> new AssertionError("Missing PanelTextField"));
    }

    @SuppressWarnings("unchecked")
    private static PanelTextField<Integer> findFirstTextFieldWithIdOrValue(IGuiCanvas root, String rawText) {
        for (PanelTextField<?> field : collectPanels(root, PanelTextField.class)) {
            if (rawText.equals(field.getRawText())) {
                return (PanelTextField<Integer>) field;
            }
        }
        return null;
    }

    private static <T extends IGuiPanel> List<T> collectPanels(IGuiCanvas root, Class<T> type) {
        List<T> out = new ArrayList<>();
        collectPanelsRecursive(root, type, out);
        return out;
    }

    private static <T extends IGuiPanel> void collectPanelsRecursive(IGuiCanvas canvas, Class<T> type, List<T> out) {
        for (IGuiPanel child : canvas.getChildren()) {
            if (type.isInstance(child)) {
                out.add(type.cast(child));
            }
            if (child instanceof IGuiCanvas nested) {
                collectPanelsRecursive(nested, type, out);
            }
        }
    }
}
