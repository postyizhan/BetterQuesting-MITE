package com.github.postyizhan.betterquesting.network.settings;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.network.sync.LoginSettingsSnapshot;
import com.github.postyizhan.betterquesting.storage.PropertyContainer;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/** Versioned read requests, write refusals and connection-scoped settings snapshots. */
public final class SettingSyncCodec {
    private static final byte VERSION = 1;
    private static final byte READ = 1;
    private static final byte SNAPSHOT = 2;
    private static final byte WRITE = 3;
    private static final byte READ_ONLY = 4;
    private static final int HEADER_BYTES = 2;
    private static final int SNAPSHOT_HEADER_BYTES = HEADER_BYTES + 2 * Long.BYTES;
    private static final int MAX_NBT_BYTES = 2048;
    private static final NbtLimits LIMITS = new NbtLimits(4, 16, 12, 0, 512, 0, 0, MAX_NBT_BYTES);
    static final int MAX_SNAPSHOT_BYTES = SNAPSHOT_HEADER_BYTES + MAX_NBT_BYTES;

    public enum Request { READ, WRITE }

    public record Snapshot(UUID connectionToken, LoginSettingsSnapshot settings) {}

    private SettingSyncCodec() {}

    static byte[] readRequest() {
        return new byte[] { VERSION, READ };
    }

    static byte[] readOnly() {
        return new byte[] { VERSION, READ_ONLY };
    }

    /** Reads at most one byte beyond the header to detect trailing bytes on a read request. */
    static Optional<Request> decodeRequest(byte[] prefix) {
        if (prefix == null || prefix.length < HEADER_BYTES || prefix[0] != VERSION) {
            return Optional.empty();
        }
        if (prefix[1] == WRITE) {
            return Optional.of(Request.WRITE);
        }
        return prefix.length == HEADER_BYTES && prefix[1] == READ
            ? Optional.of(Request.READ) : Optional.empty();
    }

    static byte[] encodeSnapshot(UUID connectionToken, LoginSettingsSnapshot settings) {
        byte[] payload = BoundedNbtWireCodec.encode(envelope(settings), LIMITS);
        return ByteBuffer.allocate(SNAPSHOT_HEADER_BYTES + payload.length)
            .put(VERSION).put(SNAPSHOT)
            .putLong(connectionToken.getMostSignificantBits())
            .putLong(connectionToken.getLeastSignificantBits())
            .put(payload).array();
    }

    static Optional<Snapshot> decodeSnapshot(byte[] frame) {
        if (frame == null || frame.length <= SNAPSHOT_HEADER_BYTES || frame.length > MAX_SNAPSHOT_BYTES
            || frame[0] != VERSION || frame[1] != SNAPSHOT) {
            return Optional.empty();
        }
        ByteBuffer input = ByteBuffer.wrap(frame, HEADER_BYTES, frame.length - HEADER_BYTES);
        UUID token = new UUID(input.getLong(), input.getLong());
        byte[] payload = new byte[input.remaining()];
        input.get(payload);
        return BoundedNbtWireCodec.decode(payload, LIMITS)
            .flatMap(envelope -> decodeSettings(envelope).map(settings -> new Snapshot(token, settings)));
    }

    private static Optional<LoginSettingsSnapshot> decodeSettings(NBTTagCompound envelope) {
        return SettingSync.decode(envelope).flatMap(data -> {
            try {
                QuestSettings properties = new QuestSettings();
                properties.readFromNBT(data);
                LoginSettingsSnapshot settings = LoginSettingsSnapshot.capture(properties);
                // Reject missing, extra or mistyped fields even if a property reader would coerce them.
                return envelope(settings).equals(envelope) ? Optional.of(settings) : Optional.empty();
            } catch (IllegalArgumentException invalid) {
                return Optional.empty();
            }
        });
    }

    private static NBTTagCompound envelope(LoginSettingsSnapshot settings) {
        PropertyContainer properties = new PropertyContainer();
        properties.setProperty(NativeProps.PACK_NAME, settings.packName());
        properties.setProperty(NativeProps.PACK_VER, settings.packVersion());
        properties.setProperty(NativeProps.PARTY_ENABLE, settings.partyEnabled());
        properties.setProperty(NativeProps.EDIT_MODE, settings.editMode());
        properties.setProperty(NativeProps.HARDCORE, settings.hardcore());
        properties.setProperty(NativeProps.LIVES_DEF, settings.defaultLives());
        properties.setProperty(NativeProps.LIVES_MAX, settings.maximumLives());
        properties.setProperty(NativeProps.HOME_IMAGE, settings.homeImage());
        properties.setProperty(NativeProps.HOME_ANC_X, settings.homeAnchorX());
        properties.setProperty(NativeProps.HOME_ANC_Y, settings.homeAnchorY());
        properties.setProperty(NativeProps.HOME_OFF_X, settings.homeOffsetX());
        properties.setProperty(NativeProps.HOME_OFF_Y, settings.homeOffsetY());
        return SettingSync.encode(properties.writeToNBT(new NBTTagCompound()));
    }
}
