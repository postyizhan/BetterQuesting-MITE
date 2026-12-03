package com.github.postyizhan.betterquesting.questing.commands;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.github.postyizhan.betterquesting.questing.commands.QuestCommandRouter.Root;
import com.github.postyizhan.betterquesting.questing.commands.QuestCommandRouter.Route;
import com.github.postyizhan.betterquesting.questing.commands.QuestCommandRouter.Status;
import com.github.postyizhan.betterquesting.questing.commands.QuestCommandRouter.SubCommand;

class QuestCommandRouterTest {

    private static final SubCommand EDIT = new SubCommand("edit", null, null);
    private static final SubCommand HARDCORE = new SubCommand("hardcore", null, null);
    private static final SubCommand LIVES =
        new SubCommand("lives", "<set|add|get> <value> [username]", args -> args.length >= 2);

    private static QuestCommandRouter admin(SubCommand... subCommands) {
        return new QuestCommandRouter(Root.ADMIN, Arrays.asList(subCommands));
    }

    private static QuestCommandRouter user(SubCommand... subCommands) {
        return new QuestCommandRouter(Root.USER, Arrays.asList(subCommands));
    }

    private static void assertUsage(String expected, String actual) {
        assertEquals(expected, actual, "expected <" + expected + "> but was <" + actual + ">");
    }

    @Nested
    class Permission {

        @Test
        void adminRootRejectsNonOperatorWithRootUsage() {
            QuestCommandRouter router = admin(EDIT);

            Route route = router.route(new String[] {"edit"}, false, false);

            assertEquals(Status.NO_PERMISSION, route.status());
            assertNull(route.subCommand());
            assertEquals("/bq_admin edit", route.usage());
        }

        @Test
        void adminRootDispatchesForOperator() {
            QuestCommandRouter router = admin(EDIT);

            Route route = router.route(new String[] {"edit"}, true, false);

            assertEquals(Status.DISPATCH, route.status());
            assertSame(EDIT, route.subCommand());
        }

        @Test
        void adminRootDispatchesForNonOperatorWhenUnrestricted() {
            QuestCommandRouter router = admin(EDIT);

            Route route = router.route(new String[] {"edit"}, false, true);

            assertEquals(Status.DISPATCH, route.status());
            assertSame(EDIT, route.subCommand());
        }

        @Test
        void userRootDispatchesForNonOperator() {
            QuestCommandRouter router = user(EDIT);

            Route route = router.route(new String[] {"edit"}, false, false);

            assertEquals(Status.DISPATCH, route.status());
            assertSame(EDIT, route.subCommand());
        }

        @Test
        void permissionIsCheckedBeforeArguments() {
            QuestCommandRouter router = admin(EDIT);

            Route empty = router.route(new String[0], false, false);
            Route absent = router.route(null, false, false);

            assertEquals(Status.NO_PERMISSION, empty.status());
            assertEquals(Status.NO_PERMISSION, absent.status());
            assertEquals("/bq_admin edit", empty.usage());
            assertEquals("/bq_admin edit", absent.usage());
        }

        @Test
        void permissionRejectionDoesNotConsultValidArgs() {
            AtomicInteger calls = new AtomicInteger();
            SubCommand hostile = new SubCommand("edit", null, args -> {
                calls.incrementAndGet();
                throw new IllegalStateException("must not be reached");
            });
            QuestCommandRouter router = admin(hostile);

            Route route = router.route(new String[] {"edit", "x"}, false, false);

            assertEquals(Status.NO_PERMISSION, route.status());
            assertEquals(0, calls.get());
        }

        @Test
        void permissionRejectionDoesNotRevealUnknownSubCommand() {
            QuestCommandRouter router = admin(EDIT);

            Route route = router.route(new String[] {"purge", "all"}, false, false);

            assertEquals(Status.NO_PERMISSION, route.status());
            assertNull(route.subCommand());
        }
    }

    @Nested
    class ArgumentShape {

        @Test
        void nullArgsIsWrongUsage() {
            QuestCommandRouter router = admin(EDIT);

            Route route = router.route(null, true, false);

            assertEquals(Status.WRONG_USAGE, route.status());
            assertNull(route.subCommand());
            assertEquals("/bq_admin edit", route.usage());
        }

        @Test
        void emptyArgsIsWrongUsage() {
            QuestCommandRouter router = admin(EDIT);

            Route route = router.route(new String[0], true, false);

            assertEquals(Status.WRONG_USAGE, route.status());
            assertNull(route.subCommand());
            assertEquals("/bq_admin edit", route.usage());
        }

        @Test
        void nullSubCommandNameIsWrongUsage() {
            QuestCommandRouter router = admin(EDIT);

            Route route = router.route(new String[] {null}, true, false);

            assertEquals(Status.WRONG_USAGE, route.status());
            assertNull(route.subCommand());
            assertEquals("/bq_admin edit", route.usage());
        }

        @Test
        void subCommandNameIsMatchedCaseInsensitively() {
            QuestCommandRouter router = admin(EDIT);

            assertEquals(Status.DISPATCH, router.route(new String[] {"EDIT"}, true, false).status());
            assertEquals(Status.DISPATCH, router.route(new String[] {"Edit"}, true, false).status());
            assertEquals(Status.DISPATCH, router.route(new String[] {"eDiT"}, true, false).status());
        }

        @Test
        void duplicateNamesResolveToTheFirstRegistration() {
            SubCommand first = new SubCommand("edit", null, args -> true);
            SubCommand second = new SubCommand("edit", null, args -> false);

            QuestCommandRouter router = admin(first, second);

            Route route = router.route(new String[] {"edit", "x"}, true, false);

            assertEquals(Status.DISPATCH, route.status());
            assertSame(first, route.subCommand());
        }

        @Test
        void unknownSubCommandIsWrongUsageWithRootUsage() {
            QuestCommandRouter router = admin(EDIT, HARDCORE);

            Route route = router.route(new String[] {"purge"}, true, false);

            assertEquals(Status.WRONG_USAGE, route.status());
            assertNull(route.subCommand());
            assertEquals("/bq_admin edit, /bq_admin hardcore", route.usage());
        }

        @Test
        void unknownSubCommandWithExtraArgsIsStillWrongUsage() {
            QuestCommandRouter router = admin(EDIT);

            Route route = router.route(new String[] {"purge", "all"}, true, false);

            assertEquals(Status.WRONG_USAGE, route.status());
            assertNull(route.subCommand());
        }
    }

    @Nested
    class ArgumentValidation {

        @Test
        void invalidArgsIsWrongUsageWithBareSubCommandUsage() {
            SubCommand edit = new SubCommand("edit", "", args -> false);

            QuestCommandRouter router = admin(edit);

            Route route = router.route(new String[] {"edit"}, true, false);

            assertEquals(Status.WRONG_USAGE, route.status());
            assertSame(edit, route.subCommand());
            assertEquals("bq_admin edit", route.usage());
        }

        @Test
        void invalidArgsIsWrongUsageWithSuffixUsage() {
            QuestCommandRouter router = admin(LIVES);

            Route route = router.route(new String[] {"lives"}, true, false);

            assertEquals(Status.WRONG_USAGE, route.status());
            assertSame(LIVES, route.subCommand());
            assertEquals("bq_admin lives <set|add|get> <value> [username]", route.usage());
        }

        @Test
        void validArgsReceivesFullArgumentArray() {
            AtomicInteger seen = new AtomicInteger();
            SubCommand probe = new SubCommand("edit", null, args -> {
                seen.set(args.length);
                return true;
            });
            QuestCommandRouter router = admin(probe);

            router.route(new String[] {"edit", "a", "b"}, true, false);

            assertEquals(3, seen.get());
        }

        @Test
        void throwingValidArgsFailsClosedAsWrongUsage() {
            SubCommand hostile = new SubCommand("edit", null, args -> {
                throw new IllegalStateException("boom");
            });
            QuestCommandRouter router = admin(hostile);

            Route route = assertDoesNotThrow(() -> router.route(new String[] {"edit"}, true, false));

            assertEquals(Status.WRONG_USAGE, route.status());
            assertSame(hostile, route.subCommand());
            assertEquals("bq_admin edit", route.usage());
        }

        @Test
        void throwingValidArgsWithSuffixYieldsSuffixUsage() {
            SubCommand hostile = new SubCommand("lives", "<value>", args -> {
                throw new IllegalArgumentException("boom");
            });
            QuestCommandRouter router = admin(hostile);

            Route route = assertDoesNotThrow(() -> router.route(new String[] {"lives"}, true, false));

            assertEquals(Status.WRONG_USAGE, route.status());
            assertEquals("bq_admin lives <value>", route.usage());
        }

        @Test
        void throwingValidArgsDoesNotFallThroughToLaterDuplicate() {
            AtomicInteger laterCalls = new AtomicInteger();
            SubCommand first = new SubCommand("edit", null, args -> {
                throw new IllegalStateException("boom");
            });
            SubCommand second = new SubCommand("edit", null, args -> {
                laterCalls.incrementAndGet();
                return true;
            });
            QuestCommandRouter router = admin(first, second);

            Route route = router.route(new String[] {"edit"}, true, false);

            assertEquals(Status.WRONG_USAGE, route.status());
            assertSame(first, route.subCommand());
            assertEquals(0, laterCalls.get());
        }
    }

    @Nested
    class Usage {

        @Test
        void dispatchUsageIsRootUsage() {
            QuestCommandRouter router = admin(EDIT, LIVES);

            Route route = router.route(new String[] {"lives", "get"}, true, false);

            assertEquals(Status.DISPATCH, route.status());
            assertEquals("/bq_admin edit, /bq_admin lives <set|add|get> <value> [username]", route.usage());
            assertEquals(router.rootUsage(), route.usage());
        }

        @Test
        void rootUsageJoinsMixedSuffixesWithCommaAndNoTrailingSpace() {
            QuestCommandRouter router = admin(LIVES, EDIT, new SubCommand("hardcore", "<true|false>", null));

            assertUsage(
                "/bq_admin lives <set|add|get> <value> [username], /bq_admin edit, /bq_admin hardcore <true|false>",
                router.rootUsage());
            assertFalse(router.rootUsage().endsWith(" "));
        }

        @Test
        void rootUsageWithSingleSubCommandHasNoSeparator() {
            QuestCommandRouter router = admin(EDIT);

            assertUsage("/bq_admin edit", router.rootUsage());
        }

        @Test
        void rootUsageWithEmptyListIsEmptyString() {
            assertUsage("", admin().rootUsage());
        }

        @Test
        void rootUsageWithNullListIsEmptyString() {
            assertUsage("", new QuestCommandRouter(Root.ADMIN, null).rootUsage());
        }

        @Test
        void userRootUsesUserRootName() {
            QuestCommandRouter router = user(new SubCommand("claim", null, null), new SubCommand("party", "<name>", null));

            assertUsage("/bq_user claim, /bq_user party <name>", router.rootUsage());
            Route route = router.route(new String[] {"party", "name"}, false, false);
            assertEquals(Status.WRONG_USAGE, route.status());
            assertEquals("bq_user party <name>", route.usage());
        }

        @Test
        void emptyListRoutesEveryInputToWrongUsage() {
            QuestCommandRouter router = admin();

            Route route = router.route(new String[] {"edit"}, true, false);

            assertEquals(Status.WRONG_USAGE, route.status());
            assertNull(route.subCommand());
            assertEquals("", route.usage());
        }
    }

    @Nested
    class Construction {

        @Test
        void nullRootIsRejected() {
            assertThrows(IllegalArgumentException.class, () -> new QuestCommandRouter(null, Collections.emptyList()));
        }

        @Test
        void nullNameIsRejected() {
            SubCommand subCommand = new SubCommand(null, null, null);

            assertThrows(IllegalArgumentException.class, () -> admin(subCommand));
        }

        @Test
        void blankNameIsRejected() {
            SubCommand blank = new SubCommand("", null, null);
            SubCommand spaces = new SubCommand("   ", null, null);

            assertThrows(IllegalArgumentException.class, () -> admin(blank));
            assertThrows(IllegalArgumentException.class, () -> admin(spaces));
        }

        @Test
        void nullValidArgsFallsBackToDefaultLengthOne() {
            QuestCommandRouter router = admin(EDIT);

            assertEquals(Status.DISPATCH, router.route(new String[] {"edit"}, true, false).status());
            assertEquals(Status.WRONG_USAGE, router.route(new String[] {"edit", "x"}, true, false).status());
        }

        @Test
        void nullElementsAreSkipped() {
            QuestCommandRouter router = admin(null, EDIT, null, HARDCORE, null);

            assertUsage("/bq_admin edit, /bq_admin hardcore", router.rootUsage());
            assertEquals(Status.DISPATCH, router.route(new String[] {"hardcore"}, true, false).status());
        }

        @Test
        void nullUsageSuffixIsTreatedAsEmpty() {
            QuestCommandRouter router = admin(new SubCommand("edit", null, null));

            assertUsage("/bq_admin edit", router.rootUsage());
            assertEquals("bq_admin edit", router.route(new String[] {"edit", "x"}, true, false).usage());
        }

        @Test
        void laterRegistrationIsUnaffectedByEarlierSkippedEntry() {
            SubCommand suffixed = new SubCommand("edit", "<id>", null);
            QuestCommandRouter router = admin(null, suffixed);

            assertUsage("/bq_admin edit <id>", router.rootUsage());
        }

        @Test
        void mutationsToTheInputListDoNotAffectTheRouter() {
            List<SubCommand> mutable = new ArrayList<>();
            mutable.add(EDIT);
            QuestCommandRouter router = adminOf(mutable);

            mutable.add(HARDCORE);

            assertUsage("/bq_admin edit", router.rootUsage());
            assertEquals(Status.WRONG_USAGE, router.route(new String[] {"hardcore"}, true, false).status());
        }

        private QuestCommandRouter adminOf(List<SubCommand> list) {
            return new QuestCommandRouter(Root.ADMIN, list);
        }

        @Test
        void nullValidArgsWithExtraArgsIsWrongUsageWithBareSubCommandUsage() {
            QuestCommandRouter router = user(EDIT);

            Route route = router.route(new String[] {"edit", "x"}, false, false);

            assertEquals(Status.WRONG_USAGE, route.status());
            assertSame(EDIT, route.subCommand());
            assertEquals("bq_user edit", route.usage());
        }

        @Test
        void explicitFalsePredicateNeverDispatches() {
            SubCommand never = new SubCommand("edit", null, args -> false);
            QuestCommandRouter router = user(never);

            assertEquals(Status.WRONG_USAGE, router.route(new String[] {"edit"}, false, false).status());
        }
    }
}
