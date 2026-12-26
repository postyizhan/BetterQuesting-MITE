package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.client.state.ClientChapterState;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.CreateChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.DeleteChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.EditChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.ReorderChapters;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CompleteQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CreateEntry;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.CreateQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.DeleteQuests;
import com.github.postyizhan.betterquesting.network.editor.EditorQuestTransportPackets.EditQuests;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.platform.api.DirtyPlayerSink;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

class EditorServerWiringTest {
    @Test
    void questEditPreservesProgressDeleteMarksDirtyAndCompleteUsesServerId() {
        Set<UUID> dirty = new HashSet<>();
        QuestDatabase quests = new QuestDatabase(new DirtyPlayerSink() {
            @Override
            public void markDirty(UUID uuid) {
                if (uuid != null) dirty.add(uuid);
            }

            @Override
            public void markDirty(Collection<UUID> uuids) {
                dirty.addAll(uuids);
            }
        });
        QuestLineDatabase lines = new QuestLineDatabase();
        UUID q1 = new UUID(10, 1);
        UUID l1 = new UUID(11, 1);
        UUID player = new UUID(12, 1);

        QuestInstance quest = (QuestInstance) quests.createNew(q1);
        quest.setProperty(NativeProps.NAME, "Old");
        quest.setComplete(player, 100L);
        QuestLine line = (QuestLine) lines.createNew(l1);
        line.put(q1, new QuestLineEntry(10, 20, 24, 24));

        // EDIT preserves player progress and marks affected players dirty
        dirty.clear();
        NBTTagCompound updated = quest.writeToNBT(new NBTTagCompound());
        QuestInstance copy = new QuestInstance();
        copy.readFromNBT(updated);
        copy.setProperty(NativeProps.NAME, "Renamed");
        EditorQuestServerWiring.applyRequest(null, null, player,
            new EditQuests(Map.of(q1, copy.writeToNBT(new NBTTagCompound()))), quests, lines, 200L);
        assertEquals("Renamed", quests.get(q1).getProperty(NativeProps.NAME));
        assertTrue(quests.get(q1).isComplete(player));
        assertTrue(dirty.contains(player));

        // COMPLETE false resets for server-provided player ID only
        EditorQuestServerWiring.applyRequest(null, null, player,
            new CompleteQuests(List.of(q1), false), quests, lines, 300L);
        assertFalse(quests.get(q1).isComplete(player));

        // COMPLETE true marks complete
        EditorQuestServerWiring.applyRequest(null, null, player,
            new CompleteQuests(List.of(q1), true), quests, lines, 400L);
        assertTrue(quests.get(q1).isComplete(player));

        // DELETE removes from DB & chapter and marks affected players dirty
        dirty.clear();
        var delOut = EditorQuestServerWiring.applyRequest(null, null, player,
            new DeleteQuests(List.of(q1)), quests, lines, 500L);
        assertEquals(List.of(q1), delOut.deletedIds());
        assertNull(quests.get(q1));
        assertTrue(quests.isQuestRetired(q1));
        assertNull(line.get(q1));
        assertTrue(dirty.contains(player));

        // CREATE with requested UUID & config
        UUID q2 = new UUID(10, 2);
        NBTTagCompound cfg = copy.writeToNBT(new NBTTagCompound());
        var createOut = EditorQuestServerWiring.applyRequest(null, null, player,
            new CreateQuests(List.of(new CreateEntry(q2, cfg))), quests, lines, 600L);
        assertTrue(createOut.touchedIds().contains(q2));
        assertNotNull(quests.get(q2));
        assertEquals("Renamed", quests.get(q2).getProperty(NativeProps.NAME));

        // DELETE orphan quest ID missing from QuestDatabase still reports chaptersChanged = true
        UUID orphanId = new UUID(99, 99);
        line.put(orphanId, new QuestLineEntry(30, 40, 24, 24));
        var orphanOut = EditorQuestServerWiring.applyRequest(null, null, player,
            new DeleteQuests(List.of(orphanId)), quests, lines, 700L);
        assertTrue(orphanOut.deletedIds().isEmpty());
        assertTrue(orphanOut.chaptersChanged());
        assertNull(line.get(orphanId));
    }

    @Test
    void chapterEditDeleteNonEmptyReorderAndCreateWork() {
        QuestLineDatabase lines = new QuestLineDatabase();
        UUID l1 = new UUID(20, 1);
        UUID l2 = new UUID(20, 2);
        UUID q1 = new UUID(21, 1);

        assertTrue(EditorChapterServerWiring.applyRequest(
            new CreateChapters(List.of(
                new com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.CreateEntry(l1, null),
                new com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.CreateEntry(l2, null))),
            lines));
        lines.get(l1).put(q1, new QuestLineEntry(0, 0, 24, 24));

        QuestLine edited = new QuestLine();
        edited.setProperty(NativeProps.NAME, "Updated Chapter");
        edited.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.ALWAYS);
        edited.put(q1, new QuestLineEntry(48, 64, 32, 32));
        assertTrue(EditorChapterServerWiring.applyRequest(
            new EditChapters(Map.of(l1, edited.writeToNBT(new NBTTagCompound(), null))), lines));
        assertEquals("Updated Chapter", lines.get(l1).getProperty(NativeProps.NAME));
        assertEquals(48, lines.get(l1).get(q1).getPosX());
        assertEquals(32, lines.get(l1).get(q1).getSizeX());

        assertTrue(EditorChapterServerWiring.applyRequest(new ReorderChapters(List.of(l2, l1)), lines));
        assertEquals(l2, lines.getOrderedEntries().get(0).getKey());
        assertEquals(l1, lines.getOrderedEntries().get(1).getKey());

        assertFalse(EditorChapterServerWiring.applyRequest(new ReorderChapters(List.of(new UUID(99, 99))), lines));

        // Out-of-bounds chapter edit/create are rejected without mutating live DB
        QuestLine oversized = new QuestLine();
        oversized.setProperty(NativeProps.NAME, "Bad");
        oversized.setProperty(NativeProps.DESC, "X".repeat(LoginChapterSnapshot.MAX_DESCRIPTION_UTF16 + 1));
        assertFalse(EditorChapterServerWiring.applyRequest(
            new EditChapters(Map.of(l1, oversized.writeToNBT(new NBTTagCompound(), null))), lines));
        assertEquals("Updated Chapter", lines.get(l1).getProperty(NativeProps.NAME));

        UUID l3 = new UUID(20, 3);
        assertFalse(EditorChapterServerWiring.applyRequest(
            new CreateChapters(List.of(
                new com.github.postyizhan.betterquesting.network.editor.EditorChapterTransportPackets.CreateEntry(
                    l3, oversized.writeToNBT(new NBTTagCompound(), null)))),
            lines));
        assertNull(lines.get(l3));

        // Upstream allows deleting non-empty chapters
        assertTrue(EditorChapterServerWiring.applyRequest(new DeleteChapters(List.of(l1)), lines));
        assertNull(lines.get(l1));
    }

    @Test
    void clientChapterStateReplaceFromSyncRequiresOpenLease() {
        ClientChapterState state = ClientChapterState.INSTANCE;
        LoginChapterSnapshot s1 = new LoginChapterSnapshot(List.of(
            new LoginChapterSnapshot.Chapter(new UUID(30, 1), "One", "", EnumQuestVisibility.NORMAL, "", 256, List.of())));
        LoginChapterSnapshot s2 = new LoginChapterSnapshot(List.of(
            new LoginChapterSnapshot.Chapter(new UUID(30, 2), "Two", "", EnumQuestVisibility.NORMAL, "", 256, List.of())));

        assertFalse(state.replaceFromSync(s1));
        try (var lease = state.openConnectionLease()) {
            lease.publish(s1);
            assertEquals("One", state.current().orElseThrow().chapters().get(0).name());
            assertTrue(state.replaceFromSync(s2));
            assertEquals("Two", state.current().orElseThrow().chapters().get(0).name());
        }
        assertTrue(state.current().isEmpty());
        assertFalse(state.replaceFromSync(s1));
    }
}
