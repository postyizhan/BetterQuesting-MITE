package com.github.postyizhan.betterquesting.questing.commands;

import java.util.Optional;

/**
 * Pure argument-to-intent-to-message logic of the {@code /bq_admin lives [add|set|max|default] <value>
 * [username|uuid]} command, following upstream
 * {@code betterquesting.commands.admin.QuestCommandLives#runCommand(MinecraftServer, CommandBase, ICommandSender, String[])}
 * (QuestCommandLives.java:57-156) without the Minecraft types, the life database, the quest settings and
 * the network sync.
 * <p>
 * {@link Invocation} is an <b>intent only</b>: it performs no write. The actual database update, the setting
 * update, the network sync and sending the chat message are done by the platform layer ({@code LifeDatabase},
 * {@code QuestSettings} and the {@code NetLifeSync} port or wiring belong to the caller).
 * <ul>
 *     <li>{@code SET} and {@code MAX}/{@code DEFAULT} clamp the value with {@code max(1, v)} (upstream
 *     QuestCommandLives.java:79, 146, 150).</li>
 *     <li>{@code ADD} does <b>not</b> clamp: {@code add -100} may drive a life count negative; how that is
 *     stored is decided by {@code LifeDatabase}, not here (QuestCommandLives.java:106, 134).</li>
 *     <li>{@link Scope#ALL} covers <b>online</b> players only: upstream iterates
 *     {@code playerEntityList} (QuestCommandLives.java:96, 131); offline players are not affected. A
 *     {@link Scope#PLAYER} target may be offline: upstream still writes the database and only skips the
 *     sync when the player is not online (QuestCommandLives.java:83-92).</li>
 *     <li>{@code MAX}/{@code DEFAULT} write a setting and never touch a player, so {@code scope} is ignored
 *     for them by upstream.</li>
 * </ul>
 */
public final class LivesCommand {

    private LivesCommand() {
    }

    /** Command action; matched case-insensitively by {@link #parse(String, String, boolean)}. */
    public enum Action {
        SET,
        ADD,
        MAX,
        DEFAULT
    }

    /** Target of a life write. */
    public enum Scope {
        /** A single named player, online or offline. */
        PLAYER,
        /** Every player currently online; offline players are not affected. */
        ALL
    }

    /**
     * One parsed command: what to do, to whom and with which value. An intent, never executed here.
     */
    public static final class Invocation {

        private final Action action;
        private final Scope scope;
        private final int value;

        private Invocation(Action action, Scope scope, int value) {
            this.action = action;
            this.scope = scope;
            this.value = value;
        }

        /** @return the parsed action */
        public Action action() {
            return action;
        }

        /** @return {@link Scope#PLAYER} when a username was given, otherwise {@link Scope#ALL} */
        public Scope scope() {
            return scope;
        }

        /**
         * @return for {@code SET}/{@code MAX}/{@code DEFAULT} the value clamped with {@code max(1, v)}; for
         *     {@code ADD} the raw delta, which may be negative or {@code 0}
         */
        public int value() {
            return value;
        }

        /** @return {@code true} for {@code SET}/{@code ADD}: the action writes a player's life count */
        public boolean writesLives() {
            return action == Action.SET || action == Action.ADD;
        }

        /** @return {@code true} for {@code MAX}/{@code DEFAULT}: the action writes a quest setting */
        public boolean writesSetting() {
            return action == Action.MAX || action == Action.DEFAULT;
        }

        /**
         * @return {@code true} for {@code SET}/{@code ADD} (upstream {@code NetLifeSync.sendSync}, only for
         *     players that are online); {@code false} for {@code MAX}/{@code DEFAULT}
         */
        public boolean syncsLives() {
            return writesLives();
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Invocation other)) return false;
            return value == other.value && action == other.action && scope == other.scope;
        }

        @Override
        public int hashCode() {
            int result = action.hashCode();
            result = 31 * result + scope.hashCode();
            result = 31 * result + value;
            return result;
        }

        @Override
        public String toString() {
            return "Invocation[action=" + action + ", scope=" + scope + ", value=" + value + "]";
        }
    }

    /** A translation key with its format arguments, ready for the platform layer to send. */
    public record Message(String key, Object[] args) {
    }

    /**
     * Parses the action, the value text and whether a target was given.
     * <p>
     * Rejected with {@link Optional#empty()} (upstream throws the generic command exception in each case):
     * a {@code null} or unknown {@code action} (case-insensitive match, QuestCommandLives.java:78, 104, 145,
     * 149, 154); a {@code null} {@code valueText} or one {@link Integer#parseInt(String)} throws on, which
     * includes surrounding whitespace such as {@code " 5 "}, an empty string, a non-numeric string and an
     * overflow such as {@code "2147483648"} (QuestCommandLives.java:62-66).
     * <p>
     * The value is clamped with {@code max(1, v)} for {@code SET}/{@code MAX}/{@code DEFAULT} and left raw
     * for {@code ADD}, as documented by {@link Invocation#value()}.
     *
     * @param action raw action word; may be {@code null}
     * @param valueText raw value word; may be {@code null}
     * @param targetGiven whether a username/uuid argument was present
     * @return the parsed invocation, or {@link Optional#empty()} when rejected
     */
    public static Optional<Invocation> parse(String action, String valueText, boolean targetGiven) {
        Action parsed;
        if (action == null) {
            return Optional.empty();
        } else if (action.equalsIgnoreCase("set")) {
            parsed = Action.SET;
        } else if (action.equalsIgnoreCase("add")) {
            parsed = Action.ADD;
        } else if (action.equalsIgnoreCase("max")) {
            parsed = Action.MAX;
        } else if (action.equalsIgnoreCase("default")) {
            parsed = Action.DEFAULT;
        } else {
            return Optional.empty();
        }

        int value;
        try {
            value = Integer.parseInt(valueText);
        } catch (RuntimeException e) {
            return Optional.empty();
        }

        if (parsed != Action.ADD) {
            value = Math.max(1, value);
        }

        return Optional.of(new Invocation(parsed, targetGiven ? Scope.PLAYER : Scope.ALL, value));
    }

    /**
     * Builds the chat message for an invocation that the platform layer has executed.
     * <p>
     * {@code ADD} with a negative value reports {@link Math#abs}(value). For {@link Integer#MIN_VALUE} this is
     * still negative ({@code Math.abs(Integer.MIN_VALUE) == Integer.MIN_VALUE}); the raw {@code int} is kept
     * on purpose, neither widened to {@code long} nor special-cased, because upstream does the same
     * (QuestCommandLives.java:126, 142).
     * <p>
     * <b>Upstream bug kept on purpose:</b> {@code DEFAULT} uses the translation key
     * {@code "betterquesting.cmd.lives.default" + value} and no arguments: upstream concatenates the value
     * onto the key (QuestCommandLives.java:152), so the key can never match a lang entry and the value is not
     * a format argument. This port reproduces that concatenation verbatim instead of
     * {@code "betterquesting.cmd.lives.default"} with {@code (value)}; the behaviour is locked by tests. It is
     * not to be "fixed" here without a deliberate decision to deviate from upstream.
     *
     * @param invocation the parsed invocation; must not be {@code null}
     * @param playerName display name of the target player; only used for {@link Scope#PLAYER} messages
     * @param livesAfter the target's life count after the write; only used by the {@code ADD} player message
     * @return the translation key and its arguments; the argument array is empty when the key takes none
     */
    public static Message message(Invocation invocation, String playerName, int livesAfter) {
        Action action = invocation.action();
        boolean player = invocation.scope() == Scope.PLAYER;
        int value = invocation.value();

        if (action == Action.SET) {
            if (player) {
                return new Message("betterquesting.cmd.lives.set_player", new Object[] { playerName, value });
            }
            return new Message("betterquesting.cmd.lives.set_all", new Object[] { value });
        } else if (action == Action.ADD) {
            if (player) {
                if (value >= 0) {
                    return new Message(
                        "betterquesting.cmd.lives.add_player", new Object[] { value, playerName, livesAfter });
                }
                return new Message(
                    "betterquesting.cmd.lives.remove_player",
                    new Object[] { Math.abs(value), playerName, livesAfter });
            }
            if (value >= 0) {
                return new Message("betterquesting.cmd.lives.add_all", new Object[] { value });
            }
            return new Message("betterquesting.cmd.lives.remove_all", new Object[] { Math.abs(value) });
        } else if (action == Action.MAX) {
            return new Message("betterquesting.cmd.lives.max", new Object[] { value });
        }
        return new Message("betterquesting.cmd.lives.default" + value, new Object[0]);
    }
}
