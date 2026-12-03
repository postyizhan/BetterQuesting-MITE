package com.github.postyizhan.betterquesting.network.party;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;

import java.util.Objects;
import java.util.Optional;

/**
 * NBT codec for {@link PartyActionMessage}, matching the upstream
 * {@code NetPartyAction} wire layout exactly.
 *
 * <p>Deliberate divergence from upstream: upstream used
 * {@code NBTTagCompound.getInteger}/{@code getString} directly. In MITE,
 * {@code getInteger} throws {@code ReportedException} for byte/short tags and
 * {@code getString} is unreliable for non-string tags, so this codec inspects
 * tag ids via {@link NbtCompat#getTagId} and reads numeric values through
 * {@link NbtNumbers#readAsInt}. The on-disk/wire format itself is unchanged.</p>
 *
 * <p>Validation asymmetry: {@link #encode} throws on invalid values because a
 * locally constructed message with an over-long name is a caller bug and should
 * surface immediately; {@link #decode} returns
 * {@link Optional#empty()} instead, because wire data is untrusted and must be
 * rejected without propagating exceptions.</p>
 */
public final class PartyActionCodec {

    /** Maximum {@code "name"} length in Java chars, enforced on both sides. */
    public static final int MAX_NAME_CHARS = 64;

    /** Maximum {@code "username"} length in Java chars, enforced on both sides. */
    public static final int MAX_USERNAME_CHARS = 64;

    private static final int TAG_END = 0;
    private static final int TAG_BYTE = 1;
    private static final int TAG_DOUBLE = 6;
    private static final int TAG_LONG = 4;
    private static final int TAG_STRING = 8;
    private static final int TAG_COMPOUND = 10;

    private PartyActionCodec() {
        // static utility
    }

    /**
     * Serialises a message to its wire representation. Never returns null.
     *
     * <p>Always writes {@code "action"} (int) and {@code "partyID"} (int),
     * even when the party id is the default. Action-specific keys:
     * {@code "name"} for CREATE, {@code "data"} (a copy) for EDIT,
     * {@code "username"} + {@code "expiry"} for INVITE, {@code "username"}
     * for KICK; DELETE and ACCEPT_INVITE write nothing beyond the common
     * keys.</p>
     *
     * @param message the message to serialise, never null
     * @return the payload compound
     * @throws NullPointerException     if {@code message} is null
     * @throws IllegalArgumentException if the name or username exceeds its
     *                                  {@code MAX_*_CHARS} limit, or when an INVITE/KICK
     *                                  username is blank (a caller bug)
     */
    public static NBTTagCompound encode(PartyActionMessage message) {
        Objects.requireNonNull(message, "message");
        NBTTagCompound payload = new NBTTagCompound();
        payload.setInteger("action", message.action().wireCode());
        payload.setInteger("partyID", message.partyId());
        switch (message.action()) {
            case CREATE:
                String name = message.name();
                if (name.length() > MAX_NAME_CHARS) {
                    throw new IllegalArgumentException(
                            "name exceeds MAX_NAME_CHARS (" + MAX_NAME_CHARS + "): " + name.length());
                }
                payload.setString("name", name);
                break;
            case EDIT:
                payload.setTag("data", message.data().copy());
                break;
            case INVITE:
                String inviteUsername = message.username();
                if (inviteUsername.length() > MAX_USERNAME_CHARS) {
                    throw new IllegalArgumentException(
                            "username exceeds MAX_USERNAME_CHARS (" + MAX_USERNAME_CHARS + "): "
                                    + inviteUsername.length());
                }
                if (inviteUsername.isBlank()) {
                    throw new IllegalArgumentException("username must not be blank");
                }
                payload.setString("username", inviteUsername);
                payload.setLong("expiry", message.expiry());
                break;
            case KICK:
                String kickUsername = message.username();
                if (kickUsername.length() > MAX_USERNAME_CHARS) {
                    throw new IllegalArgumentException(
                            "username exceeds MAX_USERNAME_CHARS (" + MAX_USERNAME_CHARS + "): "
                                    + kickUsername.length());
                }
                if (kickUsername.isBlank()) {
                    throw new IllegalArgumentException("username must not be blank");
                }
                payload.setString("username", kickUsername);
                break;
            case DELETE:
            case ACCEPT_INVITE:
            default:
                // action + partyID only
                break;
        }
        return payload;
    }

    /**
     * Deserialises a message from untrusted wire data, failing closed.
     *
     * <p>Returns {@link Optional#empty()} when the payload is null, the
     * {@code "action"} tag is missing / non-numeric / unknown, the
     * {@code "partyID"} tag (when present) is non-numeric, an action-specific
     * string is missing (where required), non-string, blank, or over-long,
     * the {@code "expiry"} tag (when present) is non-numeric, or the
     * {@code "data"} tag (when present) is not a compound.</p>
     *
     * <p>Unknown extra keys are <em>ignored</em> so the protocol can evolve;
     * callers must still validate the action-specific fields they actually
     * use. This method never mutates {@code payload}, and the returned message
     * owns deep copies — mutating {@code payload} afterwards does not change
     * the decoded message.</p>
     *
     * @param payload the raw wire compound, may be null
     * @return the decoded message, or empty for malformed input
     */
    public static Optional<PartyActionMessage> decode(NBTTagCompound payload) {
        if (payload == null) {
            return Optional.empty();
        }

        int actionTagId = NbtCompat.getTagId(payload, "action");
        if (!isNumeric(actionTagId)) {
            return Optional.empty();
        }
        PartyAction action = PartyAction.fromWire(NbtNumbers.readAsInt(payload.getTag("action")));
        if (action == null) {
            return Optional.empty();
        }

        int partyTagId = NbtCompat.getTagId(payload, "partyID");
        int partyId;
        if (partyTagId == TAG_END) {
            partyId = -1; // upstream default when absent
        } else if (isNumeric(partyTagId)) {
            partyId = NbtNumbers.readAsInt(payload.getTag("partyID"));
        } else {
            return Optional.empty();
        }

        switch (action) {
            case CREATE: {
                int nameTagId = NbtCompat.getTagId(payload, "name");
                if (nameTagId == TAG_END) {
                    return Optional.of(PartyActionMessage.of(
                            action, partyId, "", "", 0L, new NBTTagCompound()));
                }
                if (nameTagId != TAG_STRING) {
                    return Optional.empty();
                }
                String name = payload.getString("name");
                if (name.length() > MAX_NAME_CHARS) {
                    return Optional.empty();
                }
                return Optional.of(PartyActionMessage.of(
                        action, partyId, name, "", 0L, new NBTTagCompound()));
            }
            case DELETE:
            case ACCEPT_INVITE: {
                return Optional.of(PartyActionMessage.of(
                        action, partyId, "", "", 0L, new NBTTagCompound()));
            }
            case EDIT: {
                int dataTagId = NbtCompat.getTagId(payload, "data");
                NBTTagCompound data;
                if (dataTagId == TAG_END) {
                    data = new NBTTagCompound();
                } else if (dataTagId != TAG_COMPOUND) {
                    return Optional.empty();
                } else {
                    data = (NBTTagCompound) payload.getTag("data").copy();
                }
                return Optional.of(PartyActionMessage.of(
                        action, partyId, "", "", 0L, data));
            }
            case INVITE: {
                String username = readRequiredUsername(payload);
                if (username == null) {
                    return Optional.empty();
                }
                int expiryTagId = NbtCompat.getTagId(payload, "expiry");
                long expiry;
                if (expiryTagId == TAG_END) {
                    expiry = 0L; // upstream getLong default when absent
                } else if (isNumeric(expiryTagId)) {
                    expiry = readNumericAsLong(payload, "expiry");
                } else {
                    return Optional.empty();
                }
                return Optional.of(PartyActionMessage.of(
                        action, partyId, "", username, expiry, new NBTTagCompound()));
            }
            case KICK:
            default: {
                String username = readRequiredUsername(payload);
                if (username == null) {
                    return Optional.empty();
                }
                return Optional.of(PartyActionMessage.of(
                        action, partyId, "", username, 0L, new NBTTagCompound()));
            }
        }
    }

    /**
     * Reads a required, non-blank, length-limited string tag; returns null
     * when the tag fails any of those requirements.
     */
    private static String readRequiredUsername(NBTTagCompound payload) {
        if (NbtCompat.getTagId(payload, "username") != TAG_STRING) {
            return null;
        }
        String username = payload.getString("username");
        if (username.isBlank() || username.length() > MAX_USERNAME_CHARS) {
            return null;
        }
        return username;
    }

    /**
     * Reads a numeric tag (id already verified to be in 1..6) as a long
     * without truncating long tags; non-long numerics are widened from their
     * int projection, mirroring upstream {@code getLong} semantics closely
     * enough for timestamp values while avoiding MITE's throwing getters.
     */
    private static long readNumericAsLong(NBTTagCompound payload, String key) {
        NBTBase tag = payload.getTag(key);
        if (tag.getId() == TAG_LONG) {
            // Safe: the tag has been verified to be a long tag, so this
            // cannot trigger MITE's type-mismatch ReportedException.
            return payload.getLong(key);
        }
        return (long) NbtNumbers.readAsInt(tag);
    }

    private static boolean isNumeric(int tagId) {
        return tagId >= TAG_BYTE && tagId <= TAG_DOUBLE;
    }
}
