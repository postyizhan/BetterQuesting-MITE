package com.github.postyizhan.betterquesting.standard.tasks.base;

import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;

/**
 * Shared per-player completion state for standard task types.
 *
 * <p>Completion is a plain set of player UUIDs with no dirty tracking: the owning
 * {@code QuestInstance} already marks players dirty when quest-level completion or reset changes,
 * so marking again here would double-report. Persistence wiring of that dirty signal is therefore
 * intentionally out of scope for this class.
 */
public abstract class TaskBase implements ITask {
    protected final Set<UUID> completeUsers = new TreeSet<>();

    /**
     * Returns whether {@code uuid} has completed this task. An unknown identity ({@code null})
     * counts as not complete rather than throwing.
     */
    @Override
    public boolean isComplete(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        return completeUsers.contains(uuid);
    }

    /**
     * Marks {@code uuid} complete. A {@code null} uuid is ignored rather than rejected because
     * callers may pass unresolved identities; adding it would otherwise poison every write.
     */
    @Override
    public void setComplete(UUID uuid) {
        if (uuid == null) {
            return;
        }
        completeUsers.add(uuid);
    }

    /**
     * Removes completion for one player, or for everyone when {@code uuid} is {@code null}.
     */
    @Override
    public void resetUser(UUID uuid) {
        if (uuid == null) {
            completeUsers.clear();
            return;
        }
        completeUsers.remove(uuid);
    }

    public void getUsersWithProgressData(Set<UUID> target) {
        target.addAll(completeUsers);
    }

    /**
     * Writes completion as a string list under {@code completeUsers}; {@code users == null} writes
     * every player, otherwise only those in {@code users}. The tag is always written, even when
     * empty, so the compound keeps the same shape regardless of content.
     *
     * <p>Each entry uses the two-argument {@link NBTTagString} constructor: MITE's single-argument
     * form only sets the tag <em>name</em> and leaves {@code data} null, so a value written that way
     * reads back as absent. The {@link TreeSet} keeps output in UUID order for stable bytes.
     */
    @Override
    public NBTTagCompound writeProgressToNBT(NBTTagCompound nbt, List<UUID> users) {
        NBTTagList list = new NBTTagList();
        for (UUID uuid : completeUsers) {
            if (users == null || users.contains(uuid)) {
                list.appendTag(new NBTTagString("", uuid.toString()));
            }
        }
        nbt.setTag("completeUsers", list);
        return nbt;
    }

    /**
     * Reads completion from {@code completeUsers}. With {@code merge == false} existing state is
     * cleared first (a full snapshot replaces what was there); with {@code merge == true} the
     * entries are added to the current set (a partial per-player update must not erase others).
     *
     * <p>Malformed entries (non-string tags, empty values, unparsable UUIDs) are skipped so one bad
     * element cannot abort loading the remaining valid ones.
     */
    @Override
    public void readProgressFromNBT(NBTTagCompound nbt, boolean merge) {
        if (!merge) {
            completeUsers.clear();
        }
        NBTTagList list = NbtCompat.getListOrEmpty(nbt, "completeUsers");
        for (NBTBase element : NbtCompat.elements(list)) {
            if (!(element instanceof NBTTagString)) {
                continue;
            }
            String raw = ((NBTTagString) element).data;
            if (raw == null || raw.isEmpty()) {
                continue;
            }
            UUID uuid;
            try {
                uuid = UUID.fromString(raw);
            } catch (IllegalArgumentException malformedUuid) {
                continue;
            }
            completeUsers.add(uuid);
        }
    }
}
