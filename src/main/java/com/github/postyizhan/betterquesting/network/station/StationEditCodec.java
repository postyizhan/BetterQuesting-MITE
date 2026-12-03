package com.github.postyizhan.betterquesting.network.station;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.NbtUuid;
import com.github.postyizhan.betterquesting.network.station.StationEditPayload.Action;
import net.minecraft.NBTTagCompound;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * NBT codec for {@link StationEditPayload}, matching the upstream
 * {@code NetStationEdit} wire layout exactly (channel {@code betterquesting:station_edit}).
 *
 * <p>{@link #encode} produces exactly what the upstream client request methods
 * ({@code resetStation}/{@code setupStation}) wrote.</p>
 *
 * <p><b>Deliberate divergence from upstream: {@link #decode} is a stricter
 * inbound gate.</b> Upstream read the payload through lenient accessors:</p>
 * <ul>
 *   <li>{@code payload.getInteger("tilePosX")} and friends returned {@code 0}
 *       when a coordinate was missing or had another type, so a malformed
 *       packet silently targeted the block at {@code (0,0,0)}. This codec
 *       rejects a missing or non-numeric coordinate instead, so nothing is
 *       reset or set up;</li>
 *   <li>{@code NBTConverter.UuidValueType.QUEST.readId(payload)} returned the
 *       {@code (0,0)} UUID when the id fields were missing, which then matched
 *       no quest. The id fields are now required for {@code SETUP};</li>
 *   <li>{@code payload.getInteger("taskID")} returned {@code 0} when the key
 *       was missing, silently selecting the first task. The key is now
 *       required for {@code SETUP}.</li>
 * </ul>
 * <p>Unknown extra keys are <em>ignored</em> so the protocol can evolve, and
 * {@code RESET} ignores any id / {@code taskID} fields it happens to carry,
 * exactly as upstream never read them for that action.</p>
 */
public final class StationEditCodec {

    /** Upstream {@code TAG_ACTION}: the numeric action discriminator. */
    public static final String TAG_ACTION = "action";
    /** Upstream {@code TAG_TASK_ID}: the task index inside the quest, SETUP only. */
    public static final String TAG_TASK_ID = "taskID";
    /** Upstream {@code TAG_TILE_POS_X}: the station's block x coordinate. */
    public static final String TAG_TILE_POS_X = "tilePosX";
    /** Upstream {@code TAG_TILE_POS_Y}: the station's block y coordinate. */
    public static final String TAG_TILE_POS_Y = "tilePosY";
    /** Upstream {@code TAG_TILE_POS_Z}: the station's block z coordinate. */
    public static final String TAG_TILE_POS_Z = "tilePosZ";

    private static final int TAG_BYTE = 1;
    private static final int TAG_DOUBLE = 6;

    private StationEditCodec() {
        // static utility
    }

    /**
     * Serialises one client request to its wire representation.
     *
     * <p>Writes {@code "action"} followed by the three coordinates, all as
     * int tags. {@link Action#SETUP} additionally writes
     * {@code "questIDHigh"}/{@code "questIDLow"} through
     * {@link NbtUuid.UuidValueType#QUEST} and {@code "taskID"};
     * {@link Action#RESET} writes neither. No other keys are written.</p>
     *
     * @param payload the request to serialise, never null
     * @return the wire compound
     * @throws NullPointerException if {@code payload} is null
     */
    public static NBTTagCompound encode(StationEditPayload payload) {
        Objects.requireNonNull(payload, "payload");

        NBTTagCompound tag = new NBTTagCompound();
        Action action = payload.action();
        tag.setInteger(TAG_ACTION, action.wireCode());
        tag.setInteger(TAG_TILE_POS_X, payload.x());
        tag.setInteger(TAG_TILE_POS_Y, payload.y());
        tag.setInteger(TAG_TILE_POS_Z, payload.z());
        if (action == Action.SETUP) {
            NbtUuid.UuidValueType.QUEST.writeId(payload.questId(), tag);
            tag.setInteger(TAG_TASK_ID, payload.taskId());
        }
        return tag;
    }

    /**
     * Deserialises a station edit request from untrusted wire data, failing closed.
     *
     * <p>Returns {@link Optional#empty()} when:</p>
     * <ul>
     *   <li>{@code payload} is null;</li>
     *   <li>{@code "action"} is missing, non-numeric, or outside 0..1;</li>
     *   <li>any of {@code "tilePosX"}/{@code "tilePosY"}/{@code "tilePosZ"}
     *       is missing or not a numeric tag;</li>
     *   <li>for SETUP, either id field is missing or non-numeric, or
     *       {@code "taskID"} is missing or non-numeric.</li>
     * </ul>
     *
     * <p>Numeric tags of any width are accepted and narrowed the way MITE's
     * {@code getInteger} does, so a byte or long written by another client
     * implementation still decodes. Unknown extra keys are <em>ignored</em>
     * so the protocol can evolve. This method never throws for malformed
     * input and never mutates {@code payload}.</p>
     *
     * @param payload the raw wire compound, may be null
     * @return the decoded payload, or empty for malformed input
     */
    public static Optional<StationEditPayload> decode(NBTTagCompound payload) {
        if (payload == null) {
            return Optional.empty();
        }

        if (!isNumeric(NbtCompat.getTagId(payload, TAG_ACTION))) {
            return Optional.empty();
        }
        Action action = Action.fromWireCode(NbtNumbers.readAsInt(payload.getTag(TAG_ACTION)))
                .orElse(null);
        if (action == null) {
            return Optional.empty();
        }

        Optional<Integer> x = readInt(payload, TAG_TILE_POS_X);
        Optional<Integer> y = readInt(payload, TAG_TILE_POS_Y);
        Optional<Integer> z = readInt(payload, TAG_TILE_POS_Z);
        if (x.isEmpty() || y.isEmpty() || z.isEmpty()) {
            return Optional.empty();
        }

        switch (action) {
            case RESET: {
                return Optional.of(new StationEditPayload(Action.RESET, null, 0,
                        x.get(), y.get(), z.get()));
            }
            case SETUP: {
                Optional<UUID> questId = NbtUuid.UuidValueType.QUEST.tryReadId(payload);
                Optional<Integer> taskId = readInt(payload, TAG_TASK_ID);
                if (questId.isEmpty() || taskId.isEmpty()) {
                    return Optional.empty();
                }
                return Optional.of(new StationEditPayload(Action.SETUP, questId.get(), taskId.get(),
                        x.get(), y.get(), z.get()));
            }
            default: {
                return Optional.empty();
            }
        }
    }

    /**
     * Reads one strictly present numeric tag narrowed to an int; empty when
     * the key is missing or the tag is not numeric.
     */
    private static Optional<Integer> readInt(NBTTagCompound payload, String key) {
        int tagId = NbtCompat.getTagId(payload, key);
        if (!isNumeric(tagId)) {
            return Optional.empty();
        }
        return Optional.of(NbtNumbers.readAsInt(payload.getTag(key)));
    }

    private static boolean isNumeric(int tagId) {
        return tagId >= TAG_BYTE && tagId <= TAG_DOUBLE;
    }
}
