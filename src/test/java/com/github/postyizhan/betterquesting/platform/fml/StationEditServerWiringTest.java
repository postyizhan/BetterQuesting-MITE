package com.github.postyizhan.betterquesting.platform.fml;

import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_INPUT;
import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_OUTPUT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.network.operation.MutationProtocol;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationTransportPackets;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.station.StationEditPayload;
import com.github.postyizhan.betterquesting.network.station.StationEditPayload.Action;
import com.github.postyizhan.betterquesting.network.station.StationEditRequest;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.questing.station.SubmitStationState;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class StationEditServerWiringTest {
    private static final String CHANNEL = "betterquesting:station_edit";
    private static final UUID TOKEN = new UUID(1, 0);
    private static final UUID PLACER = new UUID(2, 0);
    private static final UUID LEADER = new UUID(3, 0);
    private static final UUID OTHER_LEADER = new UUID(4, 0);
    private static final UUID EDITOR = new UUID(5, 0);
    private static final UUID QUEST = new UUID(6, 0);
    private static final UUID OTHER_QUEST = new UUID(7, 0);
    private static final int X = -21;
    private static final int Y = 64;
    private static final int Z = 37;
    private static final int TASK = 3;

    private final QuestDatabase quests = new QuestDatabase();
    private final PartyManager parties = new PartyManager();
    private final OperationDeduplicator dedup = new OperationDeduplicator(MutationProtocol.DEDUPLICATION_LIMITS);
    private final Map<UUID, OperationDeduplicator.Session> sessions = new HashMap<>();
    private final RejectionThrottle reports = new RejectionThrottle(100, 1, 10, 32);
    private final StationEditServerWiring wiring = new StationEditServerWiring(() -> 1L, reports);
    private final List<NBTTagCompound> saves = new ArrayList<>();
    private TileSubmitStation station = new TileSubmitStation();
    private PacketSupplier previous;
    private boolean partiesEnabled;
    private boolean targetPresent = true;
    private boolean saveFails;
    private String reply;

    @BeforeAll
    static void loadVanillaRegistry() throws ClassNotFoundException {
        Class.forName("net.minecraft.Block");
    }

    @BeforeEach
    void prepareStation() {
        previous = PacketReader.serverReaders.remove(CHANNEL);
        partiesEnabled = QuestSettings.INSTANCE.getProperty(NativeProps.PARTY_ENABLE);
        QuestSettings.INSTANCE.setProperty(NativeProps.PARTY_ENABLE, true);
        station.xCoord = X;
        station.yCoord = Y;
        station.zCoord = Z;
        station.recordPlacement(PLACER);
        quests.createNew(QUEST).getTasks().add(TASK, new TaskCheckbox());
        quests.createNew(OTHER_QUEST).getTasks().add(TASK + 1, new TaskCheckbox());
        var party = parties.createNew(1);
        party.setStatus(LEADER, EnumPartyStatus.OWNER);
        party.setStatus(PLACER, EnumPartyStatus.ADMIN);
        parties.createNew(2).setStatus(OTHER_LEADER, EnumPartyStatus.OWNER);
    }

    @AfterEach
    void restoreGlobals() {
        if (previous == null) PacketReader.serverReaders.remove(CHANNEL);
        else PacketReader.serverReaders.put(CHANNEL, previous);
        QuestSettings.INSTANCE.setProperty(NativeProps.PARTY_ENABLE, partiesEnabled);
        dedup.close();
    }

    @Test
    void productionRegistersOnlyTheExactServerChannel() {
        StationEditServerWiring.registerReader();
        assertNotNull(PacketReader.serverReaders.get(CHANNEL));
        assertFalse(PacketReader.clientReaders.containsKey(CHANNEL));
        assertEquals(CHANNEL, packet("bind", setup()).getChannel().toString());
    }

    @Test
    void editorSavesAnIncompleteTaskThenRebindsAndResetsThroughTheChannel() {
        assertEquals("Submit station binding saved.", edit(EDITOR, true, "bind", setup()));
        assertBinding(load(saves.get(0)), EDITOR, QUEST, TASK);
        assertEquals(PLACER, load(saves.get(0)).stationOwner());
        var rebind = new StationEditPayload(Action.SETUP, OTHER_QUEST, TASK + 1, X, Y, Z);
        assertEquals("Submit station binding saved.", edit(EDITOR, true, "rebind", rebind));
        assertBinding(load(saves.get(1)), EDITOR, OTHER_QUEST, TASK + 1);
        assertEquals("Submit station reset.", edit(EDITOR, true, "reset", reset()));
        assertFalse(station.isSetup());
        TileSubmitStation loaded = load(saves.get(2));
        assertBinding(loaded, null, null, -1);
        assertFalse(loaded.hasItems());
        assertEquals(PLACER, loaded.stationOwner());
    }

    @Test
    void thePlacersPartyLeaderCanBindAndResetAndKeepsAccessAfterReload() {
        assertEquals("Submit station binding saved.", edit(LEADER, false, "bind", setup()));
        assertBinding(station, LEADER, QUEST, TASK);
        assertEquals("Submit station reset.", edit(LEADER, false, "reset", reset()));
        station = load(saves.get(1));
        assertEquals("Submit station binding saved.", edit(LEADER, false, "bind-again", setup()));
        assertBinding(station, LEADER, QUEST, TASK);
    }

    @Test
    void anotherPartyLeaderAndTheStationsOwnPartyAdminAreRefused() {
        String denial = "Only quest editors and the submit station's party leader may edit it.";
        assertEquals(denial, edit(OTHER_LEADER, false, "bind", setup()));
        assertEquals(denial, edit(PLACER, false, "bind", setup()));
        assertEquals(denial, edit(PLACER, false, "bind-again", setup()));
        assertEquals(1, reports.pendingSuppressed(username(PLACER)));
        assertFalse(station.isSetup());
        assertTrue(saves.isEmpty());
    }

    @Test
    void legacyBoundStationUsesItsSavedOwnerForPartyPermissions() {
        NBTTagCompound oldNbt = snapshot(station);
        oldNbt.removeTag("stationOwner");
        var oldState = new SubmitStationState();
        oldState.setup(PLACER, QUEST, TASK);
        station = load(oldState.writeToNBT(oldNbt));
        assertEquals("Submit station reset.", edit(LEADER, false, "reset", reset()));
        assertEquals(PLACER, load(saves.get(0)).stationOwner());
    }

    @Test
    void soloPlacerCanBindAndResetOwnStationWhenNotInAParty() {
        UUID solo = new UUID(99, 0);
        station = new TileSubmitStation();
        station.xCoord = X;
        station.yCoord = Y;
        station.zCoord = Z;
        station.recordPlacement(solo);

        assertEquals("Submit station binding saved.", edit(solo, false, "solo-bind", setup()));
        assertBinding(station, solo, QUEST, TASK);
        assertEquals("Submit station reset.", edit(solo, false, "solo-reset", reset()));
        assertFalse(station.isSetup());

        // When PARTY_ENABLE is true and PartyManager is unavailable (parties == null), fail closed!
        String denial = "Only quest editors and the submit station's party leader may edit it.";
        var session = sessions.computeIfAbsent(solo,
            id -> dedup.openSession(id.toString(), new PlayerIdentity(id, username(id))));
        StationEditServerWiring.registerReader((player, request) -> reply = wiring.handle(request, session, TOKEN,
            false, null, quests, edit -> targetPresent ? new StationEditServerWiring.Target(station, this::save) : null));
        assertEquals(denial, deliver(packet("null-parties", setup())));
        assertFalse(station.isSetup());
    }

    @Test
    void unownedStationAndDisabledPartiesDoNotAuthorizeAPartyLeader() {
        NBTTagCompound unowned = snapshot(station);
        unowned.removeTag("stationOwner");
        station = load(unowned);
        String denial = "Only quest editors and the submit station's party leader may edit it.";
        assertEquals(denial, edit(LEADER, false, "bind", setup()));
        station.recordPlacement(PLACER);
        QuestSettings.INSTANCE.setProperty(NativeProps.PARTY_ENABLE, false);
        assertEquals(denial, edit(LEADER, false, "bind", setup()));
        assertTrue(saves.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = { SLOT_INPUT, SLOT_OUTPUT })
    void occupiedSlotRejectsBothActionsWithoutChangingInventoryOrBinding(int slot) {
        edit(EDITOR, true, "initial", setup());
        ItemStack items = new ItemStack(Item.stick, 4);
        station.setInventorySlotContents(slot, items);
        var before = snapshot(station);
        var rebind = new StationEditPayload(Action.SETUP, OTHER_QUEST, TASK + 1, X, Y, Z);
        String denial = "Empty both submit station slots before editing it.";
        assertEquals(denial, edit(EDITOR, true, "rebind", rebind));
        assertEquals(denial, edit(EDITOR, true, "reset", reset()));
        assertSame(items, station.getStackInSlot(slot));
        assertEquals(before, snapshot(station));
        assertEquals(1, saves.size());
    }

    @Test
    void opaqueSavedItemAlsoPreventsReset() {
        NBTTagCompound nbt = snapshot(station);
        NBTTagCompound unknown = new NBTTagCompound();
        unknown.setString("id", "legacy:unknown_item");
        nbt.setTag("output", unknown);
        station = load(nbt);
        assertNull(station.getStackInSlot(SLOT_OUTPUT));
        assertEquals("Empty both submit station slots before editing it.", edit(LEADER, false, "reset", reset()));
        assertEquals(unknown, snapshot(station).getCompoundTag("output"));
        assertTrue(saves.isEmpty());
    }

    @ParameterizedTest
    @CsvSource({ "-22,64,37", "-21,65,37", "-21,64,38" })
    void mismatchedTileCoordinatesRejectTheEdit(int x, int y, int z) {
        var edit = new StationEditPayload(Action.SETUP, QUEST, TASK, x, y, z);
        assertEquals("Submit station coordinates do not match the request.", edit(EDITOR, true, "bind", edit));
        assertFalse(station.isSetup());
        assertTrue(saves.isEmpty());
    }

    @Test
    void absentStationRejectsTheEdit() {
        targetPresent = false;
        assertEquals("No usable submit station at those coordinates.", edit(EDITOR, true, "reset", reset()));
        assertTrue(saves.isEmpty());
    }

    @Test
    void unresolvedQuestOrTaskPreservesBindingAndDoesNotSave() {
        edit(EDITOR, true, "initial", setup());
        String denial = "The requested quest or task does not exist.";
        var missingQuest = new StationEditPayload(Action.SETUP, new UUID(8, 0), TASK, X, Y, Z);
        assertEquals(denial, edit(EDITOR, true, "bad-quest", missingQuest));
        var missingTask = new StationEditPayload(Action.SETUP, OTHER_QUEST, TASK, X, Y, Z);
        assertEquals(denial, edit(EDITOR, true, "bad-task", missingTask));
        assertBinding(station, EDITOR, QUEST, TASK);
        assertEquals(1, saves.size());
        assertEquals(1, dedup.cachedOperationCount());
        quests.clear();
        assertEquals("Submit station reset.", edit(EDITOR, true, "reset", reset()));
    }

    @Test
    void successfulDuplicateKeepsTheNewerBindingState() {
        assertEquals("Submit station binding saved.", edit(EDITOR, true, "bind", setup()));
        assertEquals("Submit station reset.", edit(EDITOR, true, "reset", reset()));
        assertEquals("Submit station binding saved.", edit(EDITOR, true, "bind", setup()));
        assertFalse(station.isSetup());
        assertEquals(2, saves.size());
    }

    @Test
    void failedSaveRestoresTheOldBindingAndAllowsRetry() {
        edit(EDITOR, true, "initial", setup());
        saveFails = true;
        assertEquals("The submit station edit could not be saved.", edit(EDITOR, true, "reset", reset()));
        assertBinding(station, EDITOR, QUEST, TASK);
        assertEquals(PLACER, station.stationOwner());
        assertEquals(1, saves.size());
        assertEquals(1, dedup.cachedOperationCount());
        saveFails = false;
        assertEquals("Submit station reset.", edit(EDITOR, true, "reset", reset()));
        assertFalse(load(saves.get(1)).isSetup());
    }

    @Test
    void staleTokenAndMalformedPayloadNeverReachTheStation() {
        register(EDITOR, true);
        assertEquals("Submit station editing requires your current logged-in connection.", deliver(
            StationEditRequest.packet(new UUID(9, 0), "bind", setup())));
        var malformed = new MutationRequest(TOKEN, "bind", StationEditRequest.OPERATION_TYPE, new byte[] { 10 });
        assertEquals("Malformed submit station edit request.", deliver(
            MutationTransportPackets.c2s(StationEditRequest.CHANNEL, malformed)));
        assertTrue(saves.isEmpty());
        assertFalse(station.isSetup());
        assertEquals(0, dedup.cachedOperationCount());
    }

    private String edit(UUID sender, boolean editor, String operation, StationEditPayload payload) {
        register(sender, editor);
        return deliver(packet(operation, payload));
    }

    private void register(UUID sender, boolean editor) {
        var session = sessions.computeIfAbsent(sender,
            id -> dedup.openSession(id.toString(), new PlayerIdentity(id, username(id))));
        StationEditServerWiring.registerReader((player, request) -> reply = wiring.handle(request, session, TOKEN,
            editor, parties, quests, edit -> targetPresent ? new StationEditServerWiring.Target(station, this::save) : null));
    }

    private void save() throws IOException {
        if (saveFails) throw new IOException("fixture save failed");
        saves.add(snapshot(station));
    }

    private String deliver(Packet packet) {
        reply = null;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        packet.write(PacketByteBuf.out(new DataOutputStream(bytes)));
        PacketReader.serverReaders.get(CHANNEL).readPacket(PacketByteBuf.in(
            new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())))).apply(null);
        return reply;
    }

    private static Packet packet(String operation, StationEditPayload payload) {
        return StationEditRequest.packet(TOKEN, operation, payload);
    }

    private static String username(UUID player) {
        return "player" + player.getMostSignificantBits();
    }

    private static StationEditPayload setup() {
        return new StationEditPayload(Action.SETUP, QUEST, TASK, X, Y, Z);
    }

    private static StationEditPayload reset() {
        return new StationEditPayload(Action.RESET, null, 0, X, Y, Z);
    }

    private static TileSubmitStation load(NBTTagCompound nbt) {
        TileSubmitStation tile = new TileSubmitStation();
        tile.readFromNBT(nbt);
        return tile;
    }

    private static NBTTagCompound snapshot(TileSubmitStation tile) {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("x", tile.xCoord);
        nbt.setInteger("y", tile.yCoord);
        nbt.setInteger("z", tile.zCoord);
        tile.writeContents(nbt);
        return nbt;
    }

    private static void assertBinding(TileSubmitStation tile, UUID owner, UUID quest, int task) {
        assertEquals(owner != null, tile.isSetup());
        SubmitStationState state = new SubmitStationState();
        state.readFromNBT(snapshot(tile));
        assertEquals(owner, state.owner());
        assertEquals(quest, state.questId());
        assertEquals(task, state.taskId());
    }
}
