package com.github.postyizhan.betterquesting.standard.tasks;

/**
 * Comparison applied by {@link TaskScoreboard} between the player's raw score and the configured
 * target. Ported verbatim from upstream's nested {@code TaskScoreboard.ScoreOperation}
 * (TaskScoreboard.java:128-165).
 */
public enum ScoreOperation {
    EQUAL("="),
    LESS_THAN("<"),
    MORE_THAN(">"),
    LESS_OR_EQUAL("<="),
    MORE_OR_EQUAL(">="),
    NOT("=/=");

    private final String text;

    ScoreOperation(String text) {
        this.text = text;
    }

    public String getText() {
        return text;
    }

    /**
     * Returns whether {@code n1 <this> n2} holds. The trailing {@code return false} mirrors
     * upstream: the switch above is exhaustive, so it is unreachable but kept.
     */
    public boolean checkValues(int n1, int n2) {
        switch (this) {
            case EQUAL:
                return n1 == n2;
            case LESS_THAN:
                return n1 < n2;
            case MORE_THAN:
                return n1 > n2;
            case LESS_OR_EQUAL:
                return n1 <= n2;
            case MORE_OR_EQUAL:
                return n1 >= n2;
            case NOT:
                return n1 != n2;
        }

        return false;
    }

    /**
     * Returns the constant with the exact given name, or {@link #MORE_OR_EQUAL} when
     * {@code name} is {@code null} or matches no constant. Deliberately case-sensitive like
     * upstream's {@code valueOf}: {@code "equal"} is not {@link #EQUAL}.
     *
     * <p>{@code null} is checked up front because {@code Enum.valueOf(null)} throws
     * {@code NullPointerException} rather than {@code IllegalArgumentException}; upstream catches
     * {@code Exception} and so never surfaces either.
     */
    public static ScoreOperation parseOrDefault(String name) {
        if (name == null) {
            return MORE_OR_EQUAL;
        }
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            return MORE_OR_EQUAL;
        }
    }
}
