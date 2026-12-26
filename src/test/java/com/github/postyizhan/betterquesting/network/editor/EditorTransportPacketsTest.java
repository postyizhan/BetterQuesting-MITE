package com.github.postyizhan.betterquesting.network.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.CreateChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.DeleteChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.EditChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.ReorderChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CompleteQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CreateEntry;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CreateQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.DeleteQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.DeletedQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.EditQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.RefreshSignal;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.settings.SettingSync;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Test;

class EditorTransportPacketsTest {
    @Test
    void channelNamesStayWithinPacket250Limit() {
        assertTrue(EditorQuestTransportPackets.CHANNEL.toString().length() <= 20);
        assertTrue(EditorChapterTransportPackets.CHANNEL.toString().length() <= 20);
        assertTrue(EditorSettingTransportPackets.CHANNEL.toString().length() <= 20);
    }

    @Test
    void questEditFragmentsAbove32766BytesRoundTripCleanly() {
        UUID q1 = new UUID(1, 1);
        NBTTagCompound cfg = new NBTTagCompound();
        cfg.setString("desc1", "A".repeat(20_000));
        cfg.setString("desc2", "B".repeat(20_000));
        List<Packet> packets = EditorQuestTransportPackets.encodeC2S(new EditQuests(Map.of(q1, cfg)));
        assertTrue(packets.size() >= 2, "Expected multi-fragment transfer, got " + packets.size());
        NBTTagCompound assembled = reassemble(packets);
        var decoded = EditorQuestTransportPackets.decodeC2S(assembled).orElseThrow();
        var edit = assertInstanceOf(EditQuests.class, decoded);
        assertEquals(20_000, edit.entries().get(q1).getString("desc1").length());
        assertEquals(20_000, edit.entries().get(q1).getString("desc2").length());
    }

    @Test
    void questDeleteCompleteCreateAndS2CRoundTripAndRejectMalformed() {
        UUID q1 = new UUID(2, 1);
        UUID q2 = new UUID(2, 2);

        var del = assertInstanceOf(DeleteQuests.class,
            EditorQuestTransportPackets.decodeC2S(reassemble(
                EditorQuestTransportPackets.encodeC2S(new DeleteQuests(List.of(q1, q2))))).orElseThrow());
        assertEquals(List.of(q1, q2), del.questIds());

        var comp = assertInstanceOf(CompleteQuests.class,
            EditorQuestTransportPackets.decodeC2S(reassemble(
                EditorQuestTransportPackets.encodeC2S(new CompleteQuests(List.of(q1), true)))).orElseThrow());
        assertTrue(comp.complete());
        assertEquals(List.of(q1), comp.questIds());

        NBTTagCompound cfg = new NBTTagCompound();
        cfg.setString("name", "Copied");
        var create = assertInstanceOf(CreateQuests.class,
            EditorQuestTransportPackets.decodeC2S(reassemble(
                EditorQuestTransportPackets.encodeC2S(new CreateQuests(List.of(new CreateEntry(q1, cfg)))))).orElseThrow());
        assertEquals(q1, create.entries().get(0).requestedId());
        assertEquals("Copied", create.entries().get(0).config().getString("name"));

        var s2cDel = assertInstanceOf(DeletedQuests.class,
            EditorQuestTransportPackets.decodeS2C(reassemble(
                EditorQuestTransportPackets.encodeS2CDelete(List.of(q2)))).orElseThrow());
        assertEquals(List.of(q2), s2cDel.questIds());

        assertInstanceOf(RefreshSignal.class,
            EditorQuestTransportPackets.decodeS2C(reassemble(
                EditorQuestTransportPackets.encodeS2CRefresh())).orElseThrow());

        // Direction isolation & missing required fields
        NBTTagCompound bad = new NBTTagCompound();
        bad.setByte("action", EditorQuestTransportPackets.ACTION_COMPLETE);
        bad.setTag("questIDs", new NBTTagList());
        assertTrue(EditorQuestTransportPackets.decodeC2S(bad).isEmpty());
        assertTrue(EditorQuestTransportPackets.decodeS2C(bad).isEmpty());
        assertTrue(EditorQuestTransportPackets.decodeC2S(null).isEmpty());
        assertTrue(EditorPayloadTransport.decodeFragment(null).isEmpty());
        assertThrows(IllegalArgumentException.class,
            () -> EditorQuestTransportPackets.encodeC2S(new DeleteQuests(List.of())));
        assertThrows(IllegalArgumentException.class,
            () -> EditorQuestTransportPackets.encodeC2S(new CompleteQuests(List.of(), true)));
    }

    @Test
    void chapterEditDeleteReorderCreateAndSyncRoundTrip() {
        UUID l1 = new UUID(3, 1);
        UUID l2 = new UUID(3, 2);
        NBTTagCompound cfg = new NBTTagCompound();
        cfg.setString("name", "Chapter 1");

        var edit = assertInstanceOf(EditChapters.class,
            EditorChapterTransportPackets.decodeC2S(reassemble(
                EditorChapterTransportPackets.encodeC2S(new EditChapters(Map.of(l1, cfg))))).orElseThrow());
        assertEquals("Chapter 1", edit.entries().get(l1).getString("name"));

        var del = assertInstanceOf(DeleteChapters.class,
            EditorChapterTransportPackets.decodeC2S(reassemble(
                EditorChapterTransportPackets.encodeC2S(new DeleteChapters(List.of(l1))))).orElseThrow());
        assertEquals(List.of(l1), del.lineIds());

        var reorder = assertInstanceOf(ReorderChapters.class,
            EditorChapterTransportPackets.decodeC2S(reassemble(
                EditorChapterTransportPackets.encodeC2S(new ReorderChapters(List.of(l2, l1))))).orElseThrow());
        assertEquals(List.of(l2, l1), reorder.orderedLineIds());

        var create = assertInstanceOf(CreateChapters.class,
            EditorChapterTransportPackets.decodeC2S(reassemble(
                EditorChapterTransportPackets.encodeC2S(new CreateChapters(List.of(
                    new EditorChapterTransportPackets.CreateEntry(null, cfg)))))).orElseThrow());
        assertEquals(1, create.entries().size());

        NBTTagList syncList = new NBTTagList();
        syncList.appendTag(cfg);
        var sync = EditorChapterTransportPackets.decodeS2CSync(reassemble(
            EditorChapterTransportPackets.encodeS2CSync(syncList))).orElseThrow();
        assertEquals(1, sync.questLines().tagCount());
    }

    @Test
    void settingEditPacketStaysWithin32766AndUsesSettingSyncEnvelope() {
        NBTTagCompound settings = new NBTTagCompound();
        settings.setBoolean("editMode", true);
        Packet packet = EditorSettingTransportPackets.encodeC2S(settings);
        byte[] data = packet.toVanilla().data;
        assertTrue(data.length <= PacketLimits.MAX_ENVELOPE_BYTES);
        NBTTagCompound env = SettingSync.encode(settings);
        assertTrue(SettingSync.decode(env).isPresent());
    }

    private static NBTTagCompound reassemble(List<Packet> packets) {
        try (BoundedFragmentAssembler assembler = EditorPayloadTransport.newAssembler()) {
            long now = 1_000L;
            NBTTagCompound result = null;
            for (Packet packet : packets) {
                byte[] wire = packet.toVanilla().data;
                assertTrue(wire.length <= PacketLimits.MAX_ENVELOPE_BYTES);
                QuestingFragment fragment = EditorPayloadTransport.decodeFragment(wire).orElseThrow();
                var maybe = EditorPayloadTransport.acceptAndDecode(assembler, fragment, now++);
                if (maybe.isPresent()) {
                    result = maybe.get();
                }
            }
            assertTrue(result != null, "Expected assembled NBT payload");
            return result;
        }
    }
}
