package com.github.postyizhan.betterquesting.standard;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.network.standard.ScoreSyncPayload;
import com.github.postyizhan.betterquesting.network.standard.ScoreSyncPayload.ScoreSyncEntry;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelRules;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/** Converts score rows to the standard NBT shape and keeps a connection's display view. */
public final class ScoreboardBQ {
    private Map<String, Integer> view = Map.of();
    private UUID viewer;

    /** One entry as in the upstream ScoreboardBQ.java:43-51 and ScoreBQ.java:34-43. */
    public static ScoreSyncEntry entry(UUID viewer, String objective, int points) {
        NBTTagCompound row = new NBTTagCompound();
        row.setString("uuid", viewer.toString());
        row.setInteger("value", points);
        NBTTagList rows = new NBTTagList();
        rows.appendTag(row);
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("name", objective);
        entry.setTag("scores", rows);
        return new ScoreSyncEntry(entry);
    }

    public boolean apply(ScoreSyncPayload payload) {
        if (payload == null) return false;
        boolean replace = StandardChannelRules.clearsBeforeApply(payload.merge());
        UUID owner = replace ? null : viewer;
        Map<String, Integer> updates = new HashMap<>();
        for (ScoreSyncEntry entry : payload.entries()) {
            NBTTagCompound objective = entry.data();
            if (NbtCompat.getTagId(objective, "name") != 8 || NbtCompat.getTagId(objective, "scores") != 9) {
                return false;
            }
            String name = objective.getString("name");
            NBTTagList rows = objective.getTagList("scores");
            if (rows.tagCount() != 1) return false;
            NBTTagCompound row = NbtCompat.getCompoundAt(rows, 0);
            if (row == null || NbtCompat.getTagId(row, "uuid") != 8 || NbtCompat.getTagId(row, "value") != 3) {
                return false;
            }
            String rawId = row.getString("uuid");
            UUID id;
            try {
                id = UUID.fromString(rawId);
            } catch (IllegalArgumentException malformed) {
                return false;
            }
            if (!id.toString().equals(rawId) || (owner != null && !owner.equals(id))) return false;
            owner = id;
            if (updates.putIfAbsent(name, row.getInteger("value")) != null) return false;
        }
        if (!replace) view.forEach(updates::putIfAbsent);
        view = Map.copyOf(updates);
        viewer = owner;
        return true;
    }

    public Map<String, Integer> view() {
        return view;
    }
}
