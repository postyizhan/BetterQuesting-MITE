package com.github.postyizhan.betterquesting.standard.tasks.base;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.ReportedException;

/**
 * Task base for types that track a numeric per-player value (kills, items retrieved, ...) instead
 * of a bare completion flag. Completion itself is still inherited from {@link TaskBase}; this class
 * only adds the {@link #userProgress} map and its persistence.
 *
 * <p>Like {@link TaskBase}, this class holds no dirty sink: the owning {@code QuestInstance} marks
 * players dirty at quest level, so progress changes are not reported here (upstream instead called
 * {@code DirtyPlayerMarker.markDirty} on every update).
 *
 * @param <T> per-player progress value, e.g. {@code Integer} or {@code int[]}
 */
public abstract class TaskProgressableBase<T> extends TaskBase {

    protected final TreeMap<UUID, T> userProgress = new TreeMap<>();

    /**
     * Stores {@code progress} for {@code uuid}. A {@code null} uuid or {@code null} progress is
     * ignored rather than stored: {@link #getUsersProgress} relies on {@code containsKey} to tell
     * "no record" apart, and a null value would make that distinction ambiguous.
     */
    protected void setUserProgress(UUID uuid, T progress) {
        if (uuid == null || progress == null) {
            return;
        }
        userProgress.put(uuid, progress);
    }

    /**
     * Returns the recorded progress of {@code uuid}, or the type's zero value when nothing has been
     * recorded yet.
     *
     * <p><b>Contract:</b> implementations must return the zero value for {@code uuid == null}
     * rather than throwing. {@link #userProgress} is a {@link TreeMap}, whose {@code get(null)}
     * throws {@code NullPointerException}, so a subclass must not pass a {@code null} uuid through
     * to the map unchecked. {@link #progressOf} relies on this and is the preferred way for
     * callers to obtain a default without consulting {@code null} themselves.
     */
    public abstract T getUsersProgress(UUID uuid);

    /**
     * Returns the progress of {@code uuid}, or {@code zero} when {@code uuid} is {@code null}. This
     * is the single place that maps an unknown identity to a caller-chosen default; it delegates to
     * {@link #getUsersProgress} for non-null uuids, which already yields the type's zero value for
     * a player without a record, so {@code zero} is normally that same value.
     */
    protected final T progressOf(UUID uuid, T zero) {
        return uuid == null ? zero : getUsersProgress(uuid);
    }

    @Override
    public void resetUser(UUID uuid) {
        super.resetUser(uuid);
        if (uuid == null) {
            userProgress.clear();
        } else {
            userProgress.remove(uuid);
        }
    }

    @Override
    public void getUsersWithProgressData(Set<UUID> target) {
        super.getUsersWithProgressData(target);
        target.addAll(userProgress.keySet());
    }

    /**
     * Returns the progress of the given players in the order they were passed in, so a caller can
     * update a whole party with one pass. A {@code null} list yields an empty map and {@code null}
     * elements are skipped rather than queried. Replaces upstream's
     * {@code List<Tuple2<UUID, T>>}, which is not available on this platform.
     */
    protected Map<UUID, T> bulkProgress(List<UUID> uuids) {
        Map<UUID, T> progress = new LinkedHashMap<>();
        if (uuids == null) {
            return progress;
        }
        for (UUID uuid : uuids) {
            if (uuid == null) {
                continue;
            }
            progress.put(uuid, getUsersProgress(uuid));
        }
        return progress;
    }

    /**
     * Stores every entry through {@link #setUserProgress}, so {@code null} keys and values are
     * skipped. Replaces upstream's {@code List<Tuple2<UUID, T>>} parameter for the same reason as
     * {@link #bulkProgress}.
     */
    protected void setBulkProgress(Map<UUID, T> progress) {
        if (progress == null) {
            return;
        }
        progress.forEach((uuid, value) -> setUserProgress(uuid, value));
    }

    public abstract T readUserProgressFromNBT(NBTTagCompound nbt);

    public abstract void writeUserProgressToNBT(NBTTagCompound nbt, T progress);

    /**
     * Reads {@code userProgress} as a list of compounds ({@code uuid} string plus whatever the
     * subclass writes). With {@code merge == false} the existing progress is cleared first so the
     * compound is a full snapshot; with {@code merge == true} the entries are layered onto the
     * current state, because a per-player update must not erase other players' progress.
     *
     * <p>Malformed entries (non-compound elements, non-string or unparsable {@code uuid}, a value
     * the subclass rejects) are skipped silently rather than logged or thrown, so one bad element
     * cannot abort loading the remaining valid ones. Only format errors count as "rejected": an
     * {@link IllegalArgumentException} or a {@link ReportedException} from the subclass. Other
     * exceptions are implementation defects and propagate. A {@code null} value from the subclass
     * is ignored too, via {@link #setUserProgress}.
     */
    @Override
    public void readProgressFromNBT(NBTTagCompound nbt, boolean merge) {
        super.readProgressFromNBT(nbt, merge);
        if (!merge) {
            userProgress.clear();
        }

        NBTTagList progressList = NbtCompat.getListOrEmpty(nbt, "userProgress");
        for (NBTBase element : NbtCompat.elements(progressList)) {
            if (element.getId() != 10) {
                continue;
            }
            NBTTagCompound progressNBT = (NBTTagCompound) element;
            if (NbtCompat.getTagId(progressNBT, "uuid") != 8) {
                continue;
            }
            UUID uuid;
            try {
                uuid = UUID.fromString(progressNBT.getString("uuid"));
            } catch (IllegalArgumentException skipped) {
                // Skip entries with an unparsable uuid so the remaining valid ones still load.
                continue;
            }
            T progress;
            try {
                progress = readUserProgressFromNBT(progressNBT);
            } catch (IllegalArgumentException | ReportedException skipped) {
                // Skip entries whose value the subclass rejects so the remaining valid ones load.
                continue;
            }
            setUserProgress(uuid, progress);
        }
    }

    /**
     * Writes {@code userProgress} as a list of compounds; {@code users == null} writes every
     * player, otherwise only those in {@code users}. The list tag is always written, even when
     * empty, so the compound keeps the same shape regardless of content.
     */
    @Override
    public NBTTagCompound writeProgressToNBT(NBTTagCompound nbt, List<UUID> users) {
        super.writeProgressToNBT(nbt, users);
        NBTTagList progressList = new NBTTagList();
        userProgress.forEach((uuid, progress) -> {
            if (users == null || users.contains(uuid)) {
                NBTTagCompound progressNBT = new NBTTagCompound();
                progressNBT.setString("uuid", uuid.toString());
                writeUserProgressToNBT(progressNBT, progress);
                progressList.appendTag(progressNBT);
            }
        });

        nbt.setTag("userProgress", progressList);
        return nbt;
    }
}
