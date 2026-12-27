package com.github.postyizhan.betterquesting.platform.fml;

/** Tracks whether a player has already received the configured starter quest book. */
public interface StarterBookState {
    boolean bq$hasReceivedStarterBook();

    void bq$setReceivedStarterBook(boolean value);
}
