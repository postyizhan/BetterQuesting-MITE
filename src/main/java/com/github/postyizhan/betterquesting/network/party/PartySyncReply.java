package com.github.postyizhan.betterquesting.network.party;

import java.util.List;

/** The request outcome and snapshot, carried alongside the existing party-sync payload. */
public record PartySyncReply(Status status, PartySyncPayload payload) {
    public enum Status {
        SNAPSHOT(0), NO_PARTY(1), EMPTY_SELECTION(2), STALE_SELECTION(3), UNAVAILABLE(4), TOO_LARGE(5),
        EXPIRED(-1); // Client-side request timeout.

        private final int wireId;

        Status(int wireId) {
            this.wireId = wireId;
        }

        int wireId() {
            return wireId;
        }

        static Status fromWire(int id) {
            for (Status status : values()) {
                if (id >= 0 && status.wireId == id) return status;
            }
            return null;
        }

        public boolean appliesSnapshot() {
            return this == SNAPSHOT || this == NO_PARTY || this == STALE_SELECTION;
        }
    }

    public static PartySyncReply empty(Status status, PartySyncRequest request) {
        return new PartySyncReply(status, PartySyncPayload.of(List.of(), request.idsSpecified()));
    }
}
