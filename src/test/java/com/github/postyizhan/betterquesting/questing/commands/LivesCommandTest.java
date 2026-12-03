package com.github.postyizhan.betterquesting.questing.commands;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.questing.commands.LivesCommand.Action;
import com.github.postyizhan.betterquesting.questing.commands.LivesCommand.Invocation;
import com.github.postyizhan.betterquesting.questing.commands.LivesCommand.Message;
import com.github.postyizhan.betterquesting.questing.commands.LivesCommand.Scope;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class LivesCommandTest {

    private static Invocation parseOrFail(String action, String valueText, boolean targetGiven) {
        Optional<Invocation> parsed = LivesCommand.parse(action, valueText, targetGiven);
        assertTrue(parsed.isPresent(), "expected '" + action + " " + valueText + "' to parse");
        return parsed.get();
    }

    private static void assertRejected(String action, String valueText) {
        for (boolean targetGiven : new boolean[] { false, true }) {
            assertTrue(
                LivesCommand.parse(action, valueText, targetGiven).isEmpty(),
                "expected '" + action + " " + valueText + "' targetGiven=" + targetGiven + " to be rejected");
        }
    }

    @Nested
    class Parse {

        @Test
        void parsesEveryAction() {
            assertEquals(Action.SET, parseOrFail("set", "5", false).action());
            assertEquals(Action.ADD, parseOrFail("add", "5", false).action());
            assertEquals(Action.MAX, parseOrFail("max", "5", false).action());
            assertEquals(Action.DEFAULT, parseOrFail("default", "5", false).action());
        }

        @Test
        void matchesActionIgnoringCase() {
            assertEquals(Action.SET, parseOrFail("SeT", "5", false).action());
            assertEquals(Action.SET, parseOrFail("SET", "5", false).action());
            assertEquals(Action.ADD, parseOrFail("aDd", "5", false).action());
            assertEquals(Action.ADD, parseOrFail("ADD", "5", false).action());
            assertEquals(Action.MAX, parseOrFail("Max", "5", false).action());
            assertEquals(Action.DEFAULT, parseOrFail("DeFaUlT", "5", false).action());
            assertEquals(Action.DEFAULT, parseOrFail("DEFAULT", "5", false).action());
        }

        @Test
        void commandNameIsNotAnAction() {
            // "lives" is the sub command name (QuestCommandLives.java:25), not one of the four actions
            assertRejected("lives", "5");
            assertRejected("LiVeS", "5");
            assertRejected("LIVES", "5");
        }

        @Test
        void parsesPlainInteger() {
            assertEquals(5, parseOrFail("add", "5", false).value());
            assertEquals(-3, parseOrFail("add", "-3", false).value());
            assertEquals(0, parseOrFail("add", "0", false).value());
            assertEquals(12, parseOrFail("add", "+12", false).value());
        }

        @Test
        void rejectsSurroundingWhitespace() {
            // Integer.parseInt throws on whitespace: upstream converts that to the generic exception
            assertRejected("add", " 5 ");
            assertRejected("set", "5 ");
            assertRejected("add", " 5");
        }

        @Test
        void rejectsMalformedValue() {
            assertRejected("add", "%");
            assertRejected("set", "");
            assertRejected("add", "1.5");
            assertRejected("max", "five");
        }

        @Test
        void rejectsNullValue() {
            assertRejected("add", null);
            assertRejected("set", null);
        }

        @Test
        void rejectsOverflow() {
            assertRejected("add", "2147483648");
            assertRejected("set", "-2147483649");
            assertRejected("max", "99999999999");
        }

        @Test
        void acceptsExtremeIntegers() {
            assertEquals(Integer.MAX_VALUE, parseOrFail("set", "2147483647", false).value());
            assertEquals(Integer.MIN_VALUE, parseOrFail("add", "-2147483648", false).value());
        }

        @Test
        void rejectsUnknownAction() {
            assertRejected("lives", "5");
            assertRejected("remove", "5");
            assertRejected("", "5");
        }

        @Test
        void rejectsNullAction() {
            assertRejected(null, "5");
            assertRejected(null, null);
        }
    }

    @Nested
    class Clamp {

        @Test
        void setClampsToAtLeastOne() {
            assertEquals(1, parseOrFail("set", "0", false).value());
            assertEquals(1, parseOrFail("set", "-5", false).value());
            assertEquals(1, parseOrFail("set", "1", false).value());
            assertEquals(7, parseOrFail("set", "7", false).value());
            assertEquals(1, parseOrFail("set", "-5", true).value());
        }

        @Test
        void maxClampsToAtLeastOne() {
            assertEquals(1, parseOrFail("max", "0", false).value());
            assertEquals(1, parseOrFail("max", "-5", false).value());
            assertEquals(7, parseOrFail("max", "7", false).value());
        }

        @Test
        void defaultClampsToAtLeastOne() {
            assertEquals(1, parseOrFail("default", "0", false).value());
            assertEquals(1, parseOrFail("default", "-5", false).value());
            assertEquals(7, parseOrFail("default", "7", false).value());
        }

        @Test
        void addIsNotClamped() {
            assertEquals(-5, parseOrFail("add", "-5", false).value());
            assertEquals(-5, parseOrFail("add", "-5", true).value());
            assertEquals(0, parseOrFail("add", "0", false).value());
            assertEquals(-100, parseOrFail("add", "-100", false).value());
        }
    }

    @Nested
    class ScopeAndFlags {

        @Test
        void noTargetMeansAllPlayers() {
            for (Action action : Action.values()) {
                assertEquals(Scope.ALL, parseOrFail(action.name(), "5", false).scope(), action.name());
            }
        }

        @Test
        void targetMeansSinglePlayer() {
            for (Action action : Action.values()) {
                assertEquals(Scope.PLAYER, parseOrFail(action.name(), "5", true).scope(), action.name());
            }
        }

        @Test
        void writesLivesOnlyForSetAndAdd() {
            assertTrue(parseOrFail("set", "5", false).writesLives());
            assertTrue(parseOrFail("add", "5", false).writesLives());
            assertFalse(parseOrFail("max", "5", false).writesLives());
            assertFalse(parseOrFail("default", "5", false).writesLives());
        }

        @Test
        void writesSettingOnlyForMaxAndDefault() {
            assertFalse(parseOrFail("set", "5", false).writesSetting());
            assertFalse(parseOrFail("add", "5", false).writesSetting());
            assertTrue(parseOrFail("max", "5", false).writesSetting());
            assertTrue(parseOrFail("default", "5", false).writesSetting());
        }

        @Test
        void syncsLivesOnlyForSetAndAdd() {
            assertTrue(parseOrFail("set", "5", false).syncsLives());
            assertTrue(parseOrFail("add", "5", false).syncsLives());
            assertFalse(parseOrFail("max", "5", false).syncsLives());
            assertFalse(parseOrFail("default", "5", false).syncsLives());
        }

        @Test
        void exactlyOneWriteKindPerAction() {
            for (Action action : Action.values()) {
                Invocation invocation = parseOrFail(action.name(), "5", false);
                assertTrue(invocation.writesLives() ^ invocation.writesSetting(), action.name());
            }
        }

        @Test
        void flagsDoNotDependOnScopeOrValue() {
            for (boolean targetGiven : new boolean[] { false, true }) {
                for (String value : new String[] { "5", "-5", "0" }) {
                    Invocation set = parseOrFail("set", value, targetGiven);
                    assertTrue(set.writesLives() && !set.writesSetting() && set.syncsLives());
                    Invocation add = parseOrFail("add", value, targetGiven);
                    assertTrue(add.writesLives() && !add.writesSetting() && add.syncsLives());
                    Invocation max = parseOrFail("max", value, targetGiven);
                    assertTrue(!max.writesLives() && max.writesSetting() && !max.syncsLives());
                    Invocation def = parseOrFail("default", value, targetGiven);
                    assertTrue(!def.writesLives() && def.writesSetting() && !def.syncsLives());
                }
            }
        }

        @Test
        void invocationEqualsAndToString() {
            Invocation a = parseOrFail("set", "5", true);
            Invocation b = parseOrFail("SeT", "5", true);
            Invocation c = parseOrFail("set", "5", false);

            assertEquals(a, b);
            assertEquals(a.hashCode(), b.hashCode());
            assertNotEquals(a, c);
            assertNotEquals(a, null);
            assertNotEquals(a, "set");
            assertEquals("Invocation[action=SET, scope=PLAYER, value=5]", a.toString());
        }
    }

    @Nested
    class Messages {

        private static final String NAME = "Alice";

        private static Message of(String action, String value, boolean targetGiven, int livesAfter) {
            return LivesCommand.message(parseOrFail(action, value, targetGiven), NAME, livesAfter);
        }

        private static void assertMessage(Message message, String key, Object... args) {
            assertEquals(key, message.key());
            assertArrayEquals(args, message.args());
        }

        @Test
        void setPlayer() {
            assertMessage(of("set", "7", true, 0), "betterquesting.cmd.lives.set_player", NAME, 7);
        }

        @Test
        void setPlayerUsesClampedValue() {
            assertMessage(of("set", "0", true, 0), "betterquesting.cmd.lives.set_player", NAME, 1);
        }

        @Test
        void setAll() {
            assertMessage(of("set", "7", false, 0), "betterquesting.cmd.lives.set_all", 7);
        }

        @Test
        void addPlayerPositive() {
            assertMessage(
                of("add", "4", true, 9), "betterquesting.cmd.lives.add_player", 4, NAME, 9);
        }

        @Test
        void addPlayerZeroCountsAsAdd() {
            assertMessage(of("add", "0", true, 5), "betterquesting.cmd.lives.add_player", 0, NAME, 5);
        }

        @Test
        void addPlayerNegativeReportsAbsoluteValue() {
            assertMessage(of("add", "-3", true, 2), "betterquesting.cmd.lives.remove_player", 3, NAME, 2);
        }

        @Test
        void addAllPositive() {
            assertMessage(of("add", "4", false, 0), "betterquesting.cmd.lives.add_all", 4);
        }

        @Test
        void addAllZeroUsesTheAddBranch() {
            assertMessage(of("add", "0", false, 0), "betterquesting.cmd.lives.add_all", 0);
        }

        @Test
        void addAllNegativeReportsAbsoluteValue() {
            assertMessage(of("add", "-3", false, 0), "betterquesting.cmd.lives.remove_all", 3);
        }

        @Test
        void max() {
            assertMessage(of("max", "20", false, 0), "betterquesting.cmd.lives.max", 20);
            assertMessage(of("max", "20", true, 0), "betterquesting.cmd.lives.max", 20);
        }

        @Test
        void defaultConcatenatesValueOntoKeyWithNoArgs() {
            // Upstream QuestCommandLives.java:152 concatenates the value onto the translation key and passes
            // no format argument: kept verbatim on purpose
            Message message = of("default", "5", false, 0);
            assertEquals("betterquesting.cmd.lives.default5", message.key());
            assertEquals(0, message.args().length);

            Message clamped = of("default", "0", true, 0);
            assertEquals("betterquesting.cmd.lives.default1", clamped.key());
            assertEquals(0, clamped.args().length);
        }

        @Test
        void argsAreBoxedIntegersAndStrings() {
            Message message = of("add", "4", true, 9);
            assertInstanceOf(Integer.class, message.args()[0]);
            assertInstanceOf(String.class, message.args()[1]);
            assertInstanceOf(Integer.class, message.args()[2]);
        }

        @Test
        void ignoresPlayerNameAndLivesAfterWhereUpstreamDoes() {
            Message setAll = LivesCommand.message(parseOrFail("set", "2", false), null, -1);
            assertMessage(setAll, "betterquesting.cmd.lives.set_all", 2);

            Message max = LivesCommand.message(parseOrFail("max", "2", false), null, -1);
            assertMessage(max, "betterquesting.cmd.lives.max", 2);
        }
    }

    @Nested
    class Boundaries {

        @Test
        void addPlayerMinValueKeepsNegativeAbsoluteValue() {
            // Upstream boundary: Math.abs(Integer.MIN_VALUE) is still negative and upstream passes that raw
            // int straight into the chat component (QuestCommandLives.java:126); not widened to long on purpose
            assertMessageRaw(LivesCommand.message(parseOrFail("add", "-2147483648", true), "Bob", 0), "betterquesting.cmd.lives.remove_player", Integer.MIN_VALUE, "Bob", 0);
        }

        @Test
        void addAllMinValueKeepsNegativeAbsoluteValue() {
            assertMessageRaw(LivesCommand.message(parseOrFail("add", "-2147483648", false), "NULL", 0), "betterquesting.cmd.lives.remove_all", Integer.MIN_VALUE);
        }

        @Test
        void setMaxValueIsKeptAsIs() {
            Invocation invocation = parseOrFail("set", "2147483647", true);
            assertEquals(Integer.MAX_VALUE, invocation.value());
            Object[] args = LivesCommand.message(invocation, "Bob", 0).args();
            assertEquals(Integer.MAX_VALUE, args[1]);
            assertEquals(Integer.class, args[1].getClass());
        }

        @Test
        void setMinValueClampsToOne() {
            assertEquals(1, parseOrFail("set", "-2147483648", false).value());
            assertEquals(1, parseOrFail("max", "-2147483648", false).value());
        }

        private void assertMessageRaw(Message message, String key, Object... args) {
            assertEquals(key, message.key());
            assertArrayEquals(args, message.args());
        }
    }
}
