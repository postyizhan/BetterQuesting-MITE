package com.github.postyizhan.betterquesting.network.notices;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.notifications.NoticeConfig;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;

/**
 * Strict S2C codec for {@code betterquesting:notification}.
 * Required fields: {@code mainText}, {@code subText}, {@code sound}.
 * Enforces MITE's 32766-byte custom payload ceiling.
 */
public final class NoticeCodec {
    public static final int MAX_PAYLOAD_BYTES = 32766;
    private static final int MAX_TEXT_LENGTH = 1024;
    private static final int MAX_SOUND_LENGTH = 256;

    private NoticeCodec() {
    }

    public static byte[] encode(NoticeMessage message) {
        if (message == null) {
            throw new IllegalArgumentException("message must not be null");
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF(truncate(message.mainText(), MAX_TEXT_LENGTH));
            out.writeUTF(truncate(message.subText(), MAX_TEXT_LENGTH));
            out.writeUTF(truncate(message.sound(), MAX_SOUND_LENGTH));
            out.writeBoolean(message.questId() != null);
            if (message.questId() != null) {
                out.writeLong(message.questId().getMostSignificantBits());
                out.writeLong(message.questId().getLeastSignificantBits());
            }
            out.writeBoolean(message.iconNbt() != null);
            if (message.iconNbt() != null) {
                NBTBase.writeNamedTag(message.iconNbt(), out);
            }
            NBTBase.writeNamedTag(message.config().writeToNBT(new NBTTagCompound("")), out);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to encode NoticeMessage", ex);
        }
        byte[] encoded = bytes.toByteArray();
        if (encoded.length > MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("NoticeMessage payload exceeds " + MAX_PAYLOAD_BYTES + " bytes: " + encoded.length);
        }
        return encoded;
    }

    public static Optional<NoticeMessage> decode(byte[] data) {
        if (data == null || data.length == 0 || data.length > MAX_PAYLOAD_BYTES) {
            BetterQuestingMod.LOGGER.warn("Rejected notification packet: invalid length {}", data == null ? -1 : data.length);
            return Optional.empty();
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            String mainText = in.readUTF();
            String subText = in.readUTF();
            String sound = in.readUTF();
            if (mainText.length() > MAX_TEXT_LENGTH || subText.length() > MAX_TEXT_LENGTH || sound.length() > MAX_SOUND_LENGTH) {
                BetterQuestingMod.LOGGER.warn("Rejected notification packet: string field exceeded max length");
                return Optional.empty();
            }
            UUID questId = null;
            if (in.readBoolean()) {
                questId = new UUID(in.readLong(), in.readLong());
            }
            NBTTagCompound iconNbt = null;
            if (in.readBoolean()) {
                NBTBase iconTag = NBTBase.readNamedTag(in);
                if (!(iconTag instanceof NBTTagCompound compound)) {
                    BetterQuestingMod.LOGGER.warn("Rejected notification packet: icon tag is not a compound");
                    return Optional.empty();
                }
                iconNbt = compound;
            }
            NBTBase cfgTag = NBTBase.readNamedTag(in);
            if (!(cfgTag instanceof NBTTagCompound cfgCompound)) {
                BetterQuestingMod.LOGGER.warn("Rejected notification packet: cfg tag is not a compound");
                return Optional.empty();
            }
            if (in.available() != 0) {
                BetterQuestingMod.LOGGER.warn("Rejected notification packet: trailing {} bytes", in.available());
                return Optional.empty();
            }
            return Optional.of(new NoticeMessage(mainText, subText, questId, iconNbt, sound, NoticeConfig.readFromNBT(cfgCompound)));
        } catch (IOException | RuntimeException | StackOverflowError ex) {
            BetterQuestingMod.LOGGER.warn("Rejected malformed notification packet", ex);
            return Optional.empty();
        }
    }

    private static String truncate(String value, int maxLen) {
        if (value.length() <= maxLen) return value;
        int end = maxLen;
        if (Character.isHighSurrogate(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }
}
