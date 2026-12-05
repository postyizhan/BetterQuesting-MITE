package com.github.postyizhan.betterquesting.network.settings;

import java.util.Objects;
import java.util.Optional;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;

import net.minecraft.NBTTagCompound;

/**
 * Pure-logic core of the upstream {@code betterquesting.network.handlers.NetSettingSync}
 * handler (channel {@code betterquesting:setting_sync}), which carries the whole quest
 * settings database in a {@code "data"} envelope.
 *
 * <p>This class treats the settings as an opaque {@link NBTTagCompound}: it never inspects,
 * interprets or validates any setting key. Reading and writing the settings is the caller's
 * job ({@code settings.writeToNBT(new NBTTagCompound())} on the sending side,
 * {@code settings.readFromNBT(data)} on the receiving side). This class only builds the
 * envelope, extracts the settings from it and decides what a server should do with a
 * request:</p>
 * <ol>
 *   <li>{@link #decide} inspects the request and reports what should happen (pure, no I/O);</li>
 *   <li>{@link #encode} builds the envelope that is sent to the server, to one player or
 *       to everyone;</li>
 *   <li>{@link #decode} extracts the settings compound, both for the server applying a
 *       request and for a client receiving a sync.</li>
 * </ol>
 *
 * <p>This class never touches {@code QuestSettings}, {@code MinecraftServer}, loggers, chat,
 * the save system or the network. Logging strings are returned as data; whether they are
 * actually emitted is up to the caller. The live read-only channel uses the envelope but
 * does not dispatch the upstream edit outcomes.</p>
 */
public final class SettingSync {

    /** Envelope key name. Upstream hard-codes {@code "data"}. */
    public static final String DATA_KEY = "data";

    /** NBT tag id of a compound tag. */
    private static final int TAG_ID_COMPOUND = 10;

    private SettingSync() {
    }

    /**
     * Platform-resolved snapshot of the requesting player. The values come from the server,
     * never from the packet, so a client cannot claim operator status for itself.
     *
     * @param operator    whether the server's configuration manager reports the sender as an
     *                    operator (upstream {@code func_152596_g(sender.getGameProfile())})
     * @param playerName  the sender's command sender name, used only for log text
     * @param playerUuid  the sender's questing UUID in string form, used only for log text
     */
    public record Sender(boolean operator, String playerName, String playerUuid) {
    }

    /**
     * What the handler should do with a request.
     */
    public enum Action {
        /** Silently ignore: no write, no resync, no broadcast, no message. */
        IGNORE,
        /** Sender is not an operator: emit the warning log and send the current settings back
         * to the sender only. */
        REJECT_NOT_OPERATOR,
        /** Envelope is malformed: reject silently without touching the settings (deliberate
         * deviation from upstream, see {@link #decide}). */
        REJECT_BAD_PAYLOAD,
        /** Caller must write the settings, mark the database dirty and broadcast
         * {@link #encode} to all players. */
        APPLY_AND_BROADCAST
    }

    /**
     * The result of {@link #decide}.
     *
     * @param action          what the caller should do
     * @param warnLogMessage  text for a {@code Level.WARN} log entry, or {@code null} for none
     * @param chatMessage     text to send to the sender as chat, or {@code null} for none
     * @param resyncSender    whether the caller must send the current settings to the sender
     *                        only (upstream {@code sendSync(sender)})
     */
    public record Outcome(Action action, String warnLogMessage, String chatMessage, boolean resyncSender) {
    }

    /**
     * Decides how a server-side request should be handled, in upstream's exact check order.
     *
     * <p>Order of checks, each one terminating the decision:</p>
     * <ol>
     *   <li>{@code sender} is {@code null}: {@link Action#IGNORE}, silently. Fail-closed
     *       default for a request the platform layer could not resolve.</li>
     *   <li>{@code !sender.operator()}: {@link Action#REJECT_NOT_OPERATOR} with the upstream
     *       warning text and {@code resyncSender == true}. Upstream sends no chat message
     *       here, so {@code chatMessage} is {@code null}.</li>
     *   <li>The envelope is {@code null}, has no {@code "data"} key, or that key does not hold
     *       a compound tag: {@link Action#REJECT_BAD_PAYLOAD}, silently.</li>
     *   <li>Otherwise {@link Action#APPLY_AND_BROADCAST}. A well-formed but <em>empty</em>
     *       {@code "data"} compound is not malformed: it is a legitimate write that resets
     *       every setting to its default, exactly as upstream applies it.</li>
     * </ol>
     *
     * <p><b>Deliberate deviation from upstream.</b> Upstream calls
     * {@code payload.getCompoundTag("data")}, which for a missing key returns a fresh
     * <em>empty</em> compound. The following {@code QuestSettings.INSTANCE.readFromNBT(empty)}
     * then reads every setting back to its default value, so a single malformed packet resets
     * the settings of the whole server and the reset result is broadcast to everyone. This
     * repository rejects such packets instead and leaves the settings, the dirty flag and
     * the broadcast untouched. The permission check intentionally runs first, as upstream
     * does, so a non-operator still gets the operator warning and the resync rather than a
     * silent rejection.</p>
     *
     * <p>Upstream logs nothing on success, so {@link Action#APPLY_AND_BROADCAST} carries no
     * message.</p>
     *
     * <p>This method is a pure function: it neither writes any settings, never modifies
     * {@code payload}, and performs no I/O.</p>
     *
     * @param sender  the server-resolved sender snapshot, may be {@code null}
     * @param payload the request envelope, may be {@code null}
     * @return the outcome; never {@code null}
     */
    public static Outcome decide(Sender sender, NBTTagCompound payload) {
        if (sender == null) {
            return new Outcome(Action.IGNORE, null, null, false);
        }
        if (!sender.operator()) {
            String warn = "Player " + sender.playerName() + " (UUID: " + sender.playerUuid()
                    + ") tried to edit settings without OP permissions!";
            return new Outcome(Action.REJECT_NOT_OPERATOR, warn, null, true);
        }
        if (decode(payload).isEmpty()) {
            return new Outcome(Action.REJECT_BAD_PAYLOAD, null, null, false);
        }
        return new Outcome(Action.APPLY_AND_BROADCAST, null, null, false);
    }

    /**
     * Builds the {@code "data"} envelope for the given settings, mirroring upstream
     * {@code NetSettingSync#requestEdit} and {@code NetSettingSync#sendSync}.
     *
     * <p>The settings compound is deep-copied on every call, so the returned envelope is a
     * snapshot and is not affected by later changes to the given compound. The same envelope
     * shape is used for the edit request, the broadcast ({@code sendSync(null)}) and the
     * single-player sync ({@code sendSync(player)}), which differ only in the recipient
     * set.</p>
     *
     * @param settings the settings to wrap, typically
     *                 {@code settings.writeToNBT(new NBTTagCompound())}, never {@code null}
     * @return a new envelope compound holding a copy of {@code settings} under {@link #DATA_KEY}
     * @throws NullPointerException if {@code settings} is {@code null}
     */
    public static NBTTagCompound encode(NBTTagCompound settings) {
        Objects.requireNonNull(settings, "settings");
        NBTTagCompound envelope = new NBTTagCompound();
        envelope.setTag(DATA_KEY, settings.copy());
        return envelope;
    }

    /**
     * Extracts the settings compound from the envelope, as upstream's handlers pass
     * {@code payload.getCompoundTag("data")} to {@code readFromNBT}.
     *
     * <p>Fail-closed: when {@code payload} is {@code null}, lacks the {@code "data"} key, or
     * the key does not hold a compound tag, this returns empty. A well-formed but empty
     * {@code "data"} compound is <em>not</em> malformed; it is returned as an empty compound
     * and means "reset every setting to its default".</p>
     *
     * <p>The returned compound is a deep copy and is detached from {@code payload}; the
     * caller may hand it to {@code readFromNBT} or modify it freely.</p>
     *
     * @param payload the envelope, may be {@code null}
     * @return a detached copy of the compound held under {@link #DATA_KEY}, or empty for a
     *         {@code null} payload, a missing key or a non-compound value
     */
    public static Optional<NBTTagCompound> decode(NBTTagCompound payload) {
        if (payload == null || NbtCompat.getTagId(payload, DATA_KEY) != TAG_ID_COMPOUND) {
            return Optional.empty();
        }
        return Optional.of((NBTTagCompound) payload.getCompoundTag(DATA_KEY).copy());
    }
}
