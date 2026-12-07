package com.github.postyizhan.betterquesting.storage;

import com.github.postyizhan.betterquesting.platform.api.WorldStorage;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Records payouts independently of the completion-only progress file.
 * One file reserves one player's payout for one quest.
 */
public final class QuestClaimPersistence {
    private static final int CLAIMED = 1; // Also the entire representation in older worlds.
    private static final int ACTIVE = 2;
    private static final int INTERRUPTED = 3;
    private static final int ACTIVE_WITH_LOOT = 4;

    public enum Phase { READY, ISSUING, CLAIMED, INTERRUPTED }

    public record Claim(Phase phase, String definition, int next, boolean uncertain,
                        Map<Integer, Integer> selections, QuestClaimLoot loot) {
        public Claim {
            selections = Map.copyOf(selections);
            Objects.requireNonNull(loot, "loot");
        }

        public Claim(Phase phase, String definition, int next, boolean uncertain, Map<Integer, Integer> selections) {
            this(phase, definition, next, uncertain, selections, QuestClaimLoot.EMPTY);
        }

        public Claim advance(Phase phase, int next, boolean uncertain) {
            return new Claim(phase, definition, next, uncertain, selections, loot);
        }

        public boolean finished() {
            return phase == Phase.CLAIMED || phase == Phase.INTERRUPTED;
        }
    }

    private final WorldStorage storage;
    private final Map<ClaimKey, Thread> active = new HashMap<>();

    public QuestClaimPersistence(WorldStorage storage) {
        this.storage = Objects.requireNonNull(storage, "storage");
    }

    public boolean exists(UUID playerId, UUID questId) throws IOException {
        return storage.exists(pathFor(playerId, questId));
    }

    public Claim read(UUID playerId, UUID questId) throws IOException {
        return storage.read(pathFor(playerId, questId), stream -> {
            var input = new DataInputStream(stream);
            int format = input.readUnsignedByte();
            if (format == CLAIMED || format == INTERRUPTED) {
                requireEnd(input);
                Phase phase = format == CLAIMED ? Phase.CLAIMED : Phase.INTERRUPTED;
                return new Claim(phase, "", 0, false, Map.of());
            }
            if (format != ACTIVE && format != ACTIVE_WITH_LOOT) throw new IOException("Unknown claim file format");
            String definition = input.readUTF();
            int next = input.readInt();
            int flags = input.readUnsignedByte();
            if (!definition.matches("[0-9a-f]{64}") || next < 0 || flags > 3 || (next == 0 && (flags & 2) != 0)) {
                throw new IOException("Invalid claim cursor");
            }
            int count = input.readUnsignedShort();
            Map<Integer, Integer> selections = new HashMap<>();
            for (int i = 0; i < count; i++) {
                int slot = input.readInt();
                int choice = input.readInt();
                if (slot < 0 || choice < 0 || selections.put(slot, choice) != null) {
                    throw new IOException("Invalid claim selection");
                }
            }
            var loot = format == ACTIVE_WITH_LOOT ? QuestClaimLoot.read(input) : QuestClaimLoot.EMPTY;
            requireEnd(input);
            Phase phase = (flags & 1) == 0 ? Phase.READY : Phase.ISSUING;
            return new Claim(phase, definition, next, (flags & 2) != 0, selections, loot);
        }).orElse(null);
    }

    public void write(UUID playerId, UUID questId, Claim claim) throws IOException {
        storage.writeRequiringAtomicMove(pathFor(playerId, questId), stream -> {
            var output = new DataOutputStream(stream);
            boolean hasLoot = claim.loot().slots() > 0;
            output.writeByte(hasLoot ? ACTIVE_WITH_LOOT : ACTIVE);
            output.writeUTF(claim.definition());
            output.writeInt(claim.next());
            output.writeByte((claim.phase() == Phase.ISSUING ? 1 : 0) | (claim.uncertain() ? 2 : 0));
            output.writeShort(claim.selections().size());
            for (var selection : claim.selections().entrySet()) {
                output.writeInt(selection.getKey());
                output.writeInt(selection.getValue());
            }
            if (hasLoot) claim.loot().write(output);
        });
    }

    public void record(UUID playerId, UUID questId) throws IOException {
        finish(playerId, questId, false);
    }

    public void finish(UUID playerId, UUID questId, boolean uncertain) throws IOException {
        storage.writeRequiringAtomicMove(pathFor(playerId, questId),
            output -> output.write(uncertain ? INTERRUPTED : CLAIMED));
    }

    public void discard(UUID playerId, UUID questId) throws IOException {
        String path = pathFor(playerId, questId);
        storage.delete(path + ".bak");
        storage.delete(path);
    }

    /** Serializes competing payouts for the same claim. */
    public synchronized boolean begin(UUID playerId, UUID questId) {
        var key = new ClaimKey(playerId, questId);
        Thread caller = Thread.currentThread();
        while (active.containsKey(key)) {
            // A payout callback must never wait on an active claim while it owns another payout.
            if (active.containsValue(caller)) return false;
            try {
                wait();
            } catch (InterruptedException interrupted) {
                caller.interrupt();
                return false;
            }
        }
        active.put(key, caller);
        return true;
    }

    public synchronized void end(UUID playerId, UUID questId) {
        if (active.remove(new ClaimKey(playerId, questId), Thread.currentThread())) notifyAll();
    }

    private static void requireEnd(DataInputStream input) throws IOException {
        if (input.read() != -1) throw new IOException("Trailing claim data");
    }

    private static String pathFor(UUID playerId, UUID questId) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(questId, "questId");
        return "QuestClaims/" + playerId + "/" + questId + ".claim";
    }

    private record ClaimKey(UUID playerId, UUID questId) {}
}
