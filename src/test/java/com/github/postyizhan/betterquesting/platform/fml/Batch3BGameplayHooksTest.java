package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Actor;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.HeldItem;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.InteractEntity;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

class Batch3BGameplayHooksTest {
    private static final UUID PLAYER = new UUID(0, 1);
    private static final UUID TEAMMATE = new UUID(0, 2);
    private static final UUID QUEST = new UUID(0, 10);
    private static final Actor SURVIVOR = new Actor(PLAYER, true, false, false);
    private static final Actor CREATIVE = new Actor(PLAYER, true, true, false);
    private static final HeldItem IRON_INGOT = new HeldItem("item.ingotIron", 0, false, null, "minecraft:iron_ingot"::equals);
    private static final HeldItem STICK = new HeldItem("item.stick", 0, false, null, "minecraft:stick"::equals);
    private static final HeldItem EMPTY = new HeldItem(null, 0, false, null, id -> false);

    private static final List<String> NEW_COMMON_MIXINS = List.of(
        "ContainerFurnaceQuestMixin",
        "ContainerRepairOutputMixin",
        "ContainerRepairQuestMixin",
        "EntityPlayerInteractEntityMixin",
        "ServerPlayerStarterBookMixin",
        "SlotFurnaceQuestMixin"
    );

    @TempDir
    Path directory;

    private final QuestDatabase quests = new QuestDatabase();
    private final PartyManager parties = new PartyManager();
    private final List<QuestEventBridge.Changes> sent = new ArrayList<>();
    private QuestProgressLifecycle progress;
    private QuestInstance quest;
    private QuestEventBridge events;

    @BeforeEach
    void setUp() throws IOException {
        progress = new QuestProgressLifecycle(new DirectoryWorldStorage(directory), quests);
        progress.onServerStarted();
        quest = (QuestInstance) quests.createNew(QUEST);
        events = new QuestEventBridge(quests, parties, progress, sent::add, () -> 100L);
    }

    @Test
    void taskCraftingApplySmeltedAndApplyAnvilRespectAllowFlagsForBothOverloads() {
        TaskCrafting smeltTask = craftingTask("minecraft:iron_ingot", 0, 5);
        smeltTask.allowCraft = false;
        smeltTask.allowSmelt = false;
        smeltTask.allowAnvil = false;

        assertFalse(smeltTask.applySmelted(PLAYER, "minecraft:iron_ingot", 0, false, false, null, 2));
        assertFalse(smeltTask.applySmelted(PLAYER, "minecraft:iron_ingot"::equals, 0, false, null, 2));
        assertFalse(smeltTask.applyAnvil(PLAYER, "minecraft:iron_ingot", 0, false, false, null, 2));
        assertFalse(smeltTask.applyAnvil(PLAYER, "minecraft:iron_ingot"::equals, 0, false, null, 2));
        assertEquals(0, smeltTask.getUsersProgress(PLAYER)[0]);

        smeltTask.allowSmelt = true;
        assertTrue(smeltTask.applySmelted(PLAYER, "minecraft:iron_ingot", 0, false, false, null, 2));
        assertTrue(smeltTask.applySmelted(PLAYER, "minecraft:iron_ingot"::equals, 0, false, null, 1));
        assertEquals(3, smeltTask.getUsersProgress(PLAYER)[0]);
        assertFalse(smeltTask.applyAnvil(PLAYER, "minecraft:iron_ingot", 0, false, false, null, 2));

        smeltTask.allowAnvil = true;
        assertTrue(smeltTask.applyAnvil(PLAYER, "minecraft:iron_ingot", 0, false, false, null, 1));
        assertTrue(smeltTask.applyAnvil(PLAYER, "minecraft:iron_ingot"::equals, 0, false, null, 1));
        assertEquals(5, smeltTask.getUsersProgress(PLAYER)[0]);
        assertTrue(smeltTask.isComplete(PLAYER));
    }

    @Test
    void bridgeOnSmeltedAndOnAnvilShareWithPartyAndWorkInCreative() {
        makeParty();
        TaskCrafting smeltTask = craftingTask("minecraft:iron_ingot", 0, 4);
        smeltTask.allowCraft = false;
        smeltTask.allowSmelt = true;
        smeltTask.allowAnvil = false;
        quest.getTasks().add(0, smeltTask);

        events.onAnvil(SURVIVOR, 1, IRON_INGOT, 2);
        assertEquals(0, smeltTask.getUsersProgress(PLAYER)[0]);
        assertEquals(0, smeltTask.getUsersProgress(TEAMMATE)[0]);

        events.onSmelted(SURVIVOR, 2, IRON_INGOT, 2);
        assertEquals(2, smeltTask.getUsersProgress(PLAYER)[0]);
        assertEquals(2, smeltTask.getUsersProgress(TEAMMATE)[0]);
        assertFalse(quest.isComplete(PLAYER));

        smeltTask.allowSmelt = false;
        smeltTask.allowAnvil = true;
        events.onSmelted(SURVIVOR, 3, IRON_INGOT, 2);
        assertEquals(2, smeltTask.getUsersProgress(PLAYER)[0]);

        events.onAnvil(CREATIVE, 4, IRON_INGOT, 2);
        assertEquals(4, smeltTask.getUsersProgress(PLAYER)[0]);
        assertEquals(4, smeltTask.getUsersProgress(TEAMMATE)[0]);
        assertTrue(quest.isComplete(PLAYER));
        assertTrue(quest.isComplete(TEAMMATE));
        assertEquals(Set.of(PLAYER, TEAMMATE), progress.dirtyPlayersSnapshot());
    }

    @Test
    void bridgeOnInteractEntityChecksModeSubtypeNbtHeldItemAndPartySharing() {
        makeParty();
        TaskInteractEntity task = new TaskInteractEntity();
        task.entityID = "Zombie";
        task.entitySubtypes = true;
        task.ignoreEntityNBT = false;
        task.entityTags = new NBTTagCompound();
        task.entityTags.setString("CustomName", "Bob");
        task.targetItem = spec("minecraft:stick", 0, 1);
        task.onInteract = true;
        task.onHit = false;
        task.required = 2;
        quest.getTasks().add(0, task);

        AtomicInteger tagReads = new AtomicInteger();
        NBTTagCompound bobTags = new NBTTagCompound();
        bobTags.setString("CustomName", "Bob");
        bobTags.setInteger("Extra", 9);

        // Wrong interaction kind (hit when onInteract-only) skips NBT read.
        events.onInteractEntity(new InteractEntity(SURVIVOR, STICK, "ZombieVillager",
            "Zombie"::equals, () -> {
                tagReads.incrementAndGet();
                return bobTags;
            }, true));
        assertEquals(0, tagReads.get());
        assertEquals(0, task.getUsersProgress(PLAYER));

        // Non-matching subtype skips NBT read.
        events.onInteractEntity(new InteractEntity(SURVIVOR, STICK, "Skeleton",
            "Skeleton"::equals, () -> {
                tagReads.incrementAndGet();
                return bobTags;
            }, false));
        assertEquals(0, tagReads.get());
        assertEquals(0, task.getUsersProgress(PLAYER));

        // Wrong held item does not count.
        events.onInteractEntity(new InteractEntity(SURVIVOR, EMPTY, "ZombieVillager",
            "Zombie"::equals, () -> bobTags, false));
        assertEquals(0, task.getUsersProgress(PLAYER));

        // Wrong entity NBT does not count.
        NBTTagCompound wrongTags = new NBTTagCompound();
        wrongTags.setString("CustomName", "Alice");
        events.onInteractEntity(new InteractEntity(SURVIVOR, STICK, "ZombieVillager",
            "Zombie"::equals, () -> wrongTags, false));
        assertEquals(0, task.getUsersProgress(PLAYER));

        // Matching subtype + NBT + held item advances both player and party member.
        events.onInteractEntity(new InteractEntity(SURVIVOR, STICK, "ZombieVillager",
            "Zombie"::equals, () -> {
                tagReads.incrementAndGet();
                return bobTags;
            }, false));
        assertEquals(1, task.getUsersProgress(PLAYER));
        assertEquals(1, task.getUsersProgress(TEAMMATE));
        assertTrue(tagReads.get() > 0);

        // Switch to onHit-only + ignoreEntityNBT + exact ID.
        task.onInteract = false;
        task.onHit = true;
        task.entitySubtypes = false;
        task.ignoreEntityNBT = true;
        int readsBefore = tagReads.get();
        events.onInteractEntity(new InteractEntity(SURVIVOR, STICK, "ZombieVillager",
            "Zombie"::equals, () -> {
                tagReads.incrementAndGet();
                return bobTags;
            }, true));
        assertEquals(1, task.getUsersProgress(PLAYER));
        assertEquals(readsBefore, tagReads.get());

        events.onInteractEntity(new InteractEntity(SURVIVOR, STICK, "Zombie",
            "Zombie"::equals, () -> {
                tagReads.incrementAndGet();
                return bobTags;
            }, true));
        assertEquals(readsBefore, tagReads.get());
        assertEquals(2, task.getUsersProgress(PLAYER));
        assertEquals(2, task.getUsersProgress(TEAMMATE));
        assertTrue(quest.isComplete(PLAYER));
        assertTrue(quest.isComplete(TEAMMATE));
    }

    @Test
    void shiftClickSuppressionGuardsNestAndResetCleanly() {
        assertFalse(MiteQuestEvents.isFurnaceShiftClickActive());
        assertFalse(MiteQuestEvents.isAnvilShiftClickActive());

        MiteQuestEvents.enterFurnaceShiftClick();
        MiteQuestEvents.enterFurnaceShiftClick();
        assertTrue(MiteQuestEvents.isFurnaceShiftClickActive());
        assertFalse(MiteQuestEvents.isAnvilShiftClickActive());
        MiteQuestEvents.exitFurnaceShiftClick();
        assertTrue(MiteQuestEvents.isFurnaceShiftClickActive());
        MiteQuestEvents.exitFurnaceShiftClick();
        assertFalse(MiteQuestEvents.isFurnaceShiftClickActive());
        // Extra exit never goes negative.
        MiteQuestEvents.exitFurnaceShiftClick();
        assertFalse(MiteQuestEvents.isFurnaceShiftClickActive());

        MiteQuestEvents.enterAnvilShiftClick();
        MiteQuestEvents.enterAnvilShiftClick();
        assertTrue(MiteQuestEvents.isAnvilShiftClickActive());
        assertFalse(MiteQuestEvents.isFurnaceShiftClickActive());
        MiteQuestEvents.exitAnvilShiftClick();
        assertTrue(MiteQuestEvents.isAnvilShiftClickActive());
        MiteQuestEvents.exitAnvilShiftClick();
        assertFalse(MiteQuestEvents.isAnvilShiftClickActive());
        MiteQuestEvents.exitAnvilShiftClick();
        assertFalse(MiteQuestEvents.isAnvilShiftClickActive());
    }

    @Test
    void starterBookGrantHelperIsIdempotentAndGated() {
        AtomicInteger grants = new AtomicInteger();
        FakeStarterBookState state = new FakeStarterBookState();

        assertFalse(MiteQuestEvents.grantStarterBookIfNeeded(false, state, () -> true, grants::incrementAndGet));
        assertFalse(state.bq$hasReceivedStarterBook());
        assertEquals(0, grants.get());

        assertFalse(MiteQuestEvents.grantStarterBookIfNeeded(true, state, () -> false, grants::incrementAndGet));
        assertFalse(state.bq$hasReceivedStarterBook());
        assertEquals(0, grants.get());

        assertTrue(MiteQuestEvents.grantStarterBookIfNeeded(true, state, () -> true, grants::incrementAndGet));
        assertTrue(state.bq$hasReceivedStarterBook());
        assertEquals(1, grants.get());

        assertFalse(MiteQuestEvents.grantStarterBookIfNeeded(true, state, () -> true, grants::incrementAndGet));
        assertEquals(1, grants.get());
    }

    @Test
    void mixinsJsonRegistersAllNewCommonMixinsWithoutClientLeakage() throws IOException {
        JsonObject root;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("betterquesting.mixins.json")) {
            if (in == null) {
                throw new IOException("Missing betterquesting.mixins.json");
            }
            root = new JsonParser().parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
        String pkg = root.get("package").getAsString();
        Set<String> commonMixins = jsonStringSet(root.getAsJsonArray("mixins"));
        Set<String> clientMixins = jsonStringSet(root.getAsJsonArray("client"));

        List<String> violations = new ArrayList<>();
        for (String name : NEW_COMMON_MIXINS) {
            assertTrue(commonMixins.contains(name), () -> "Missing common mixin: " + name);
            assertFalse(clientMixins.contains(name), () -> "Common mixin leaked into client list: " + name);
            String resource = (pkg + "." + name).replace('.', '/') + ".class";
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(resource)) {
                if (in == null) {
                    throw new IOException("Missing compiled mixin class: " + resource);
                }
                new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public FieldVisitor visitField(int access, String fieldName, String desc, String sig, Object val) {
                        checkDescriptor(name, desc, violations);
                        return null;
                    }

                    @Override
                    public MethodVisitor visitMethod(int access, String methodName, String desc, String sig, String[] ex) {
                        checkDescriptor(name, desc, violations);
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitTypeInsn(int opcode, String type) {
                                checkInternalName(name, type, violations);
                            }

                            @Override
                            public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDesc) {
                                checkInternalName(name, owner, violations);
                                checkDescriptor(name, fieldDesc, violations);
                            }

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                checkInternalName(name, owner, violations);
                                checkDescriptor(name, mDesc, violations);
                            }
                        };
                    }
                }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
        }
        assertTrue(violations.isEmpty(), () -> "Client-only references in common mixins: " + violations);
    }

    private static Set<String> jsonStringSet(JsonArray array) {
        Set<String> out = new HashSet<>();
        if (array != null) {
            for (JsonElement el : array) {
                out.add(el.getAsString());
            }
        }
        return out;
    }

    private static void checkDescriptor(String owner, String desc, List<String> violations) {
        if (desc == null) return;
        if (desc.contains("/client/") || desc.contains("net/minecraft/Gui") || desc.contains("net/minecraft/Minecraft;")) {
            violations.add(owner + " descriptor " + desc);
        }
    }

    private static void checkInternalName(String owner, String internalName, List<String> violations) {
        if (internalName == null) return;
        if (internalName.contains("/client/")
            || internalName.startsWith("net/minecraft/Gui")
            || "net/minecraft/Minecraft".equals(internalName)) {
            violations.add(owner + " references " + internalName);
        }
    }

    private void makeParty() {
        var party = parties.createNew(1);
        party.setStatus(PLAYER, EnumPartyStatus.OWNER);
        party.setStatus(TEAMMATE, EnumPartyStatus.MEMBER);
    }

    private static TaskCrafting craftingTask(String id, int meta, int amount) {
        TaskCrafting task = new TaskCrafting();
        task.requiredItems.add(spec(id, meta, amount));
        return task;
    }

    private static ItemTypeSpec spec(String id, int meta, int amount) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = id;
        spec.meta = meta;
        spec.amount = amount;
        return spec;
    }

    private static final class FakeStarterBookState implements StarterBookState {
        private boolean received;

        @Override
        public boolean bq$hasReceivedStarterBook() {
            return received;
        }

        @Override
        public void bq$setReceivedStarterBook(boolean value) {
            received = value;
        }
    }
}
