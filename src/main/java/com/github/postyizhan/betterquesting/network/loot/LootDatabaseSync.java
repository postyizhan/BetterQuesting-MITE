package com.github.postyizhan.betterquesting.network.loot;

import java.util.Objects;
import java.util.Optional;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;

import net.minecraft.NBTTagCompound;

/**
 * Pure-logic core shared by the two upstream whole-database loot handlers,
 * {@code bq_standard.network.handlers.NetLootSync} (channel {@code bq_standard:loot_database})
 * and {@code bq_standard.network.handlers.NetLootImport} (channel {@code bq_standard:loot_import}).
 *
 * <p>Both upstream handlers wrap the loot database in a {@code "data"} envelope, gate the
 * write behind an operator check, replace the whole registry through
 * {@code readFromNBT(data, false)} and then broadcast the result to every player. This class
 * splits that into three side-effect-free or single-purpose steps so the platform layer only
 * has to resolve the sender, deliver messages and send packets:</p>
 * <ol>
 *   <li>{@link #decide} inspects the request and reports what should happen (pure, no I/O);</li>
 *   <li>{@link #apply} performs the whole-registry replacement (shared by server and client);</li>
 *   <li>{@link #encode} builds the envelope that is broadcast afterwards.</li>
 * </ol>
 *
 * <p>This class never touches {@code GameProfile}, {@code MinecraftServer}, loggers, chat or the
 * network. Logging strings are returned as data; whether they are actually emitted is up to the
 * caller. Callers must run {@link #apply} and {@link #encode} on the server main thread.</p>
 */
public final class LootDatabaseSync {

    /** Envelope key name. Upstream hard-codes {@code "data"}. */
    public static final String DATA_KEY = "data";

    /** NBT tag id of a compound tag. */
    private static final int TAG_ID_COMPOUND = 10;

    private static final String CHAT_NOT_OPERATOR = "\u00a7cYou need to be OP to edit loot!";

    private LootDatabaseSync() {
    }

    /**
     * The upstream channel a request arrived on. The two channels share every rule except the
     * wording of the rejection warning and the presence of the success info log.
     */
    public enum RequestKind {
        /** Channel {@code bq_standard:loot_database} ({@code NetLootSync#requestEdit}). */
        EDIT,
        /** Channel {@code bq_standard:loot_import} ({@code NetLootImport#importLoot}). */
        IMPORT
    }

    /**
     * Platform-resolved snapshot of the requesting player. The values come from the server, never
     * from the packet, so a client cannot claim operator status for itself.
     *
     * @param serverPresent whether the sender is attached to a server ({@code sender.mcServer != null})
     * @param operator      whether the server's configuration manager reports the sender as an
     *                      operator (upstream {@code func_152596_g(sender.getGameProfile())})
     * @param playerName    the sender's command sender name, used only for log text
     * @param playerUuid    the sender's questing UUID in string form, used only for log text
     */
    public record Sender(boolean serverPresent, boolean operator, String playerName, String playerUuid) {
    }

    /**
     * What the handler should do with a request.
     */
    public enum Action {
        /** Silently ignore: no write, no broadcast, no message (upstream's early {@code return}). */
        IGNORE,
        /** Sender is not an operator: emit the warning log and send the red chat message. */
        REJECT_NOT_OPERATOR,
        /** Envelope is malformed: reject silently without touching the registry (deliberate
         *  deviation from upstream, see {@link #decide}). */
        REJECT_BAD_PAYLOAD,
        /** Replace the whole registry; the caller must then broadcast {@link #encode} to all players. */
        APPLY_AND_BROADCAST
    }

    /**
     * The result of {@link #decide}.
     *
     * @param action          what the caller should do
     * @param warnLogMessage   text for a {@code Level.WARN} log entry, or {@code null} for none
     * @param infoLogMessage  text for a {@code Level.INFO} log entry, or {@code null} for none
     * @param chatMessage     text to send to the sender as chat, or {@code null} for none; the text
     *                        already carries its {@code \u00a7c} colour prefix, so the caller must
     *                        not prepend another colour code
     */
    public record Outcome(Action action, String warnLogMessage, String infoLogMessage, String chatMessage) {
    }

    /**
     * Decides how a server-side request should be handled, in upstream's exact check order.
     *
     * <p>Order of checks, each one terminating the decision:</p>
     * <ol>
     *   <li>{@code kind} or {@code sender} is {@code null}: {@link Action#IGNORE}. Fail-closed
     *       default for a request the platform layer could not classify.</li>
     *   <li>{@code !sender.serverPresent()}: {@link Action#IGNORE}, even for a non-operator.
     *       Upstream returns on {@code sender.mcServer == null} before the permission check, so
     *       no message is produced.</li>
     *   <li>{@code !sender.operator()}: {@link Action#REJECT_NOT_OPERATOR} with the warning and
     *       chat message. The warning reads {@code tried to edit loot chests without OP permissions!}
     *       for {@link RequestKind#EDIT} and {@code tried to import loot without OP permissions!}
     *       for {@link RequestKind#IMPORT}; the chat text is the same for both.</li>
     *   <li>The envelope is {@code null}, has no {@code "data"} key, or that key does not hold a
     *       compound tag: {@link Action#REJECT_BAD_PAYLOAD}, silently.</li>
     *   <li>Otherwise {@link Action#APPLY_AND_BROADCAST}.</li>
     * </ol>
     *
     * <p><b>Deliberate deviation from upstream.</b> Upstream calls
     * {@code data.getCompoundTag("data")}, which for a missing key returns a fresh <em>empty</em>
     * compound. The following {@code readFromNBT(empty, false)} then resets the whole registry,
     * so a single malformed packet from an operator wipes the loot database and the empty result
     * is broadcast to everyone. This repository rejects such packets instead and leaves the
     * registry and the broadcast untouched. The permission check intentionally runs first, as
     * upstream does, so a non-operator still gets the operator warning rather than a silent
     * rejection.</p>
     *
     * <p>This method is a pure function: it reads neither writes any registry, never modifies
     * {@code payload}, and performs no I/O.</p>
     *
     * @param kind    the channel the request arrived on
     * @param sender  the server-resolved sender snapshot
     * @param payload the request envelope, may be {@code null}
     * @return the outcome; never {@code null}
     */
    public static Outcome decide(RequestKind kind, Sender sender, NBTTagCompound payload) {
        if (kind == null || sender == null) {
            return new Outcome(Action.IGNORE, null, null, null);
        }
        if (!sender.serverPresent()) {
            return new Outcome(Action.IGNORE, null, null, null);
        }
        if (!sender.operator()) {
            String verb = kind == RequestKind.IMPORT ? "import loot" : "edit loot chests";
            String warn = "Player " + sender.playerName() + " (UUID:" + sender.playerUuid()
                    + ") tried to " + verb + " without OP permissions!";
            return new Outcome(Action.REJECT_NOT_OPERATOR, warn, null, CHAT_NOT_OPERATOR);
        }
        if (dataOf(payload).isEmpty()) {
            return new Outcome(Action.REJECT_BAD_PAYLOAD, null, null, null);
        }
        String info = kind == RequestKind.IMPORT
                ? null
                : "Player " + sender.playerName() + " edited loot chests";
        return new Outcome(Action.APPLY_AND_BROADCAST, null, info, null);
    }

    /**
     * Builds the broadcast envelope for the given registry, mirroring upstream
     * {@code NetLootSync#sendSync}: a fresh compound holding the registry's full NBT
     * (all groups, {@code null} subset) under {@link #DATA_KEY}.
     *
     * <p>The registry is read on every call, so the returned envelope is a snapshot and is not
     * affected by later changes to the registry. The same envelope is used for the broadcast
     * ({@code sendSync(null)}) and for a single-player sync (upstream {@code sendSync(player)}),
     * which differs only in the recipient set.</p>
     *
     * @param registry the registry to serialize, never {@code null}
     * @return a new envelope compound
     * @throws NullPointerException if {@code registry} is {@code null}
     */
    public static NBTTagCompound encode(LootRegistry registry) {
        Objects.requireNonNull(registry, "registry");
        NBTTagCompound envelope = new NBTTagCompound();
        envelope.setTag(DATA_KEY, registry.writeToNBT(new NBTTagCompound(), null));
        return envelope;
    }

    /**
     * Replaces the whole content of the given registry with the groups inside the envelope's
     * {@code "data"} compound ({@code merge = false}), exactly as upstream's server and client
     * handlers both call {@code readFromNBT(message.getCompoundTag("data"), false)}.
     *
     * <p>Fail-closed: when {@code payload} is {@code null}, lacks the {@code "data"} key, or the
     * key does not hold a compound tag, this returns {@code false} and leaves the registry
     * completely untouched. A well-formed but empty {@code "data"} compound (no {@code groups}
     * list) is <em>not</em> malformed: it clears the registry and returns {@code true}, which is
     * upstream's replace semantics.</p>
     *
     * <p>Server and client share this method. This repository's {@link LootRegistry} has no
     * {@code updateUI} flag (upstream sets {@code LootRegistry.INSTANCE.updateUI = true} on the
     * client), so a client handler that receives {@code true} must trigger its own UI refresh.</p>
     *
     * <p>This method does not broadcast; after a {@code true} return on the server the caller
     * must send {@link #encode} to all players.</p>
     *
     * @param registry the registry to replace, never {@code null}
     * @param payload  the request envelope, may be {@code null}
     * @return {@code true} if the registry was replaced, {@code false} if the envelope was malformed
     * @throws NullPointerException if {@code registry} is {@code null}
     */
    public static boolean apply(LootRegistry registry, NBTTagCompound payload) {
        Objects.requireNonNull(registry, "registry");
        Optional<NBTTagCompound> data = dataOf(payload);
        if (data.isEmpty()) {
            return false;
        }
        registry.readFromNBT(data.get(), false);
        return true;
    }

    /**
     * Extracts the {@code "data"} compound from the envelope.
     *
     * @param payload the envelope, may be {@code null}
     * @return the compound held under {@link #DATA_KEY}, or empty for a {@code null} payload,
     *         a missing key or a non-compound value
     */
    private static Optional<NBTTagCompound> dataOf(NBTTagCompound payload) {
        if (payload == null || NbtCompat.getTagId(payload, DATA_KEY) != TAG_ID_COMPOUND) {
            return Optional.empty();
        }
        return Optional.of(payload.getCompoundTag(DATA_KEY));
    }
}
