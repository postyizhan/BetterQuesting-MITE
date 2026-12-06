package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.claim.RewardClaimCheck;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimResult;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import org.apache.logging.log4j.LogManager;

/** Client-thread claim state for one connection, shared by the quest book's screens. */
public final class QuestClaimSession {
    private static final long TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(10);

    public enum State {
        UNKNOWN, CHECKING, CHECK_FAILED, CHECK_TIMEOUT, INCOMPLETE, READY, PENDING,
        CLAIMED, ALREADY_CLAIMED, NOT_CLAIMABLE, PARTIAL_FAILURE, REJECTED, SEND_FAILED, TIMEOUT,
        DISCONNECTED, CHOICE_REQUIRED, INTERRUPTED;

        public boolean claimed() {
            return this == CLAIMED || this == ALREADY_CLAIMED;
        }

        public boolean canClaim() {
            return this == READY || this == SEND_FAILED || this == REJECTED || this == PARTIAL_FAILURE;
        }

        public boolean canCheck() {
            return this == CHECK_FAILED || this == CHECK_TIMEOUT || this == TIMEOUT || this == NOT_CLAIMABLE;
        }

        boolean canChoose() {
            return this == CHOICE_REQUIRED || this == REJECTED || this == SEND_FAILED || this == PARTIAL_FAILURE;
        }

        private boolean settled() {
            return claimed() || this == INTERRUPTED;
        }
    }

    private record Entry(State state, long started, RewardClaimCheck check, boolean awaitingClaim) {}

    private final LongSupplier nanoClock;
    private final Predicate<RewardClaimCheck> sendCheck;
    private final Predicate<RewardClaimRequest> sendClaim;
    private final Map<UUID, Entry> entries = new HashMap<>();
    private int nextCheckId;
    private boolean closed;

    public QuestClaimSession(LongSupplier nanoClock, Predicate<RewardClaimCheck> sendCheck,
                             Predicate<RewardClaimRequest> sendClaim) {
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
        this.sendCheck = Objects.requireNonNull(sendCheck, "sendCheck");
        this.sendClaim = Objects.requireNonNull(sendClaim, "sendClaim");
    }

    public State state(UUID quest) {
        if (closed) {
            return State.DISCONNECTED;
        }
        Entry entry = entries.get(quest);
        if (entry == null) {
            return State.UNKNOWN;
        }
        State state = entry.state();
        if ((state == State.CHECKING || state == State.PENDING) && nanoClock.getAsLong() - entry.started() >= TIMEOUT_NANOS) {
            state = state == State.CHECKING ? State.CHECK_TIMEOUT : State.TIMEOUT;
            entries.put(quest, new Entry(state, entry.started(), entry.check(), entry.awaitingClaim()));
        }
        return state;
    }

    public void refresh(UUID quest) {
        State state = state(quest);
        if (state == State.DISCONNECTED || state == State.CHECKING || state == State.PENDING
            || state.settled()) {
            return;
        }
        Entry previous = entries.get(quest);
        boolean awaitingClaim = previous != null && previous.awaitingClaim();
        var request = new RewardClaimCheck(quest, ++nextCheckId);
        Entry checking = new Entry(State.CHECKING, nanoClock.getAsLong(), request, awaitingClaim);
        entries.put(quest, checking);
        if (!trySend(() -> sendCheck.test(request))) {
            entries.replace(quest, checking, new Entry(State.CHECK_FAILED, 0, null, awaitingClaim));
        }
    }

    public boolean claim(UUID quest) {
        if (!state(quest).canClaim()) {
            return false;
        }
        return send(new RewardClaimRequest(quest, RewardClaimRequest.NO_CHOICE));
    }

    public boolean choose(UUID quest, Map<Integer, Integer> selections) {
        if (selections.isEmpty() || !state(quest).canChoose()) {
            return false;
        }
        return send(new RewardClaimRequest(quest, selections));
    }

    private boolean send(RewardClaimRequest request) {
        UUID quest = request.questId();
        Entry pending = new Entry(State.PENDING, nanoClock.getAsLong(), null, true);
        entries.put(quest, pending);
        if (!trySend(() -> sendClaim.test(request))) {
            entries.replace(quest, pending, new Entry(State.SEND_FAILED, 0, null, false));
            return false;
        }
        return true;
    }

    public void receiveCheck(RewardClaimCheck.Result result) {
        UUID quest = result.request().questId();
        Entry entry = entries.get(quest);
        if (entry == null || !result.request().equals(entry.check())) {
            return;
        }
        State state = switch (result.state()) {
            case UNAVAILABLE -> entry.state().settled() ? entry.state() : State.CHECK_FAILED;
            case INCOMPLETE -> State.INCOMPLETE;
            case UNCLAIMED -> State.READY;
            case CLAIMED -> State.CLAIMED;
            case CHOICE_REQUIRED -> State.CHOICE_REQUIRED;
            case INTERRUPTED -> State.INTERRUPTED;
        };
        entries.put(quest, new Entry(state, 0, null, state == State.CHECK_FAILED && entry.awaitingClaim()));
    }

    public void receiveClaim(RewardClaimResult result) {
        UUID quest = result.questId();
        Entry entry = entries.get(quest);
        if (entry == null || !entry.awaitingClaim()) {
            return;
        }
        State state = switch (result.status()) {
            case CLAIMED -> State.CLAIMED;
            case ALREADY_CLAIMED -> State.ALREADY_CLAIMED;
            case NOT_CLAIMABLE -> State.NOT_CLAIMABLE;
            case PARTIAL_FAILURE -> State.PARTIAL_FAILURE;
            case REJECTED -> State.REJECTED;
            case CHOICE_REQUIRED -> State.CHOICE_REQUIRED;
            case INTERRUPTED -> State.INTERRUPTED;
        };
        // A refresh sent after a timeout can still deliver a newer authoritative state.
        if (entry.check() != null && !state.settled()) {
            state = entry.state();
        }
        entries.put(quest, new Entry(state, entry.started(), entry.check(), false));
    }

    public void close() {
        closed = true;
        entries.clear();
    }

    private static boolean trySend(BooleanSupplier send) {
        try {
            return send.getAsBoolean();
        } catch (RuntimeException failure) {
            LogManager.getLogger(QuestClaimSession.class).warn("Could not queue a reward claim packet", failure);
            return false;
        }
    }
}
