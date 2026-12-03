package com.github.postyizhan.betterquesting.network.party;

import com.github.postyizhan.betterquesting.network.party.PartyActionRouter.Context;
import com.github.postyizhan.betterquesting.network.party.PartyActionRouter.Route;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Deterministic, fixture-free unit tests for {@link PartyActionRouter}.
 */
class PartyActionRouterTest {

    private static final int PARTY_ID = 1;

    // ------------------------------------------------------------------
    // Message builders. Centralised so a signature change in
    // PartyActionMessage only touches this block.
    // ------------------------------------------------------------------

    private static PartyActionMessage create() {
        return PartyActionMessage.create("Party");
    }

    private static PartyActionMessage delete() {
        return PartyActionMessage.delete(PARTY_ID);
    }

    private static PartyActionMessage edit() {
        return PartyActionMessage.edit(PARTY_ID, new NBTTagCompound());
    }

    private static PartyActionMessage invite() {
        return PartyActionMessage.invite(PARTY_ID, "Invitee", 1_000L);
    }

    private static PartyActionMessage acceptInvite() {
        return PartyActionMessage.acceptInvite(PARTY_ID);
    }

    private static PartyActionMessage kick() {
        return PartyActionMessage.kick(PARTY_ID, "Target");
    }

    private static Context ctx(boolean partyExists, int level, boolean inParty) {
        return new Context(partyExists, level, inParty);
    }

    private static void assertRoute(Route expected, PartyActionMessage message, Context context) {
        Route actual = PartyActionRouter.decide(message, context);
        assertNotNull(actual);
        assertEquals(expected, actual,
                () -> "expected " + expected
                        + " for action " + (message == null ? "null" : message.action())
                        + " with " + context);
    }

    // ------------------------------------------------------------------
    // 1. Full matrix with partyExists == true.
    // ------------------------------------------------------------------

    @Test
    void gatedActionsWithExistingParty() {
        for (int level = 0; level <= 4; level++) {
            Context context = ctx(true, level, false);

            Route expectedDelete = level >= 3 ? Route.DELETE : Route.IGNORED;
            Route expectedEdit = level >= 2 ? Route.EDIT : Route.IGNORED;
            Route expectedInvite = level >= 2 ? Route.INVITE : Route.IGNORED;

            assertRoute(expectedDelete, delete(), context);
            assertRoute(expectedEdit, edit(), context);
            assertRoute(expectedInvite, invite(), context);
        }
    }

    // ------------------------------------------------------------------
    // 2. Same matrix with partyExists == false: effective level collapses
    //    to 0, so everything gated is IGNORED.
    // ------------------------------------------------------------------

    @Test
    void gatedActionsWithMissingPartyCollapseToZero() {
        for (int level = 0; level <= 4; level++) {
            Context context = ctx(false, level, false);

            assertRoute(Route.IGNORED, delete(), context);
            assertRoute(Route.IGNORED, edit(), context);
            assertRoute(Route.IGNORED, invite(), context);
        }
    }

    // ------------------------------------------------------------------
    // 3. CREATE is always routed, regardless of level, party existence, or
    //    prior membership (the planner decides, not the router).
    // ------------------------------------------------------------------

    @Test
    void createIsAlwaysRouted() {
        for (int level = 0; level <= 4; level++) {
            for (boolean partyExists : new boolean[] {true, false}) {
                for (boolean alreadyInParty : new boolean[] {true, false}) {
                    assertRoute(Route.CREATE, create(), ctx(partyExists, level, alreadyInParty));
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 4. ACCEPT_INVITE is always routed, including for operators (level 4):
    //    the one action an operator cannot force is still routed — the
    //    invitation machinery itself validates the invitation.
    // ------------------------------------------------------------------

    @Test
    void acceptInviteIsAlwaysRouted() {
        for (int level = 0; level <= 4; level++) {
            for (boolean partyExists : new boolean[] {true, false}) {
                assertRoute(Route.ACCEPT_INVITE, acceptInvite(), ctx(partyExists, level, false));
            }
        }
    }

    // ------------------------------------------------------------------
    // 5. KICK is always routed; the permission gate lives in
    //    PartyRemoval.remove (self-kick is always allowed).
    // ------------------------------------------------------------------

    @Test
    void kickIsAlwaysRouted() {
        for (int level = 0; level <= 4; level++) {
            for (boolean partyExists : new boolean[] {true, false}) {
                assertRoute(Route.KICK, kick(), ctx(partyExists, level, false));
            }
        }
    }

    // ------------------------------------------------------------------
    // 6. Null inputs fail closed.
    // ------------------------------------------------------------------

    @Test
    void nullMessageIsIgnored() {
        assertRoute(Route.IGNORED, null, ctx(true, 4, false));
    }

    @Test
    void nullContextIsIgnored() {
        assertRoute(Route.IGNORED, delete(), null);
        assertRoute(Route.IGNORED, create(), null);
        assertRoute(Route.IGNORED, kick(), null);
    }

    @Test
    void bothNullIsIgnored() {
        assertEquals(Route.IGNORED, PartyActionRouter.decide(null, null));
    }

    // ------------------------------------------------------------------
    // 7. Route mirrors PartyAction one-to-one for the six executable names,
    //    so a future enum change cannot silently desynchronise them.
    // ------------------------------------------------------------------

    @Test
    void routeNamesMirrorPartyActions() {
        for (PartyAction action : PartyAction.values()) {
            Route route = Route.valueOf(action.name());
            assertNotNull(route, "Route missing constant for " + action.name());
            assertEquals(action.name(), route.name(),
                    "Route constant name diverged from PartyAction." + action.name());
        }
    }

    @Test
    void negativeSenderLevelIsTreatedAsNoPermission() {
        Context context = new Context(true, -1, false);
        assertRoute(Route.IGNORED, delete(), context);
        assertRoute(Route.IGNORED, edit(), context);
        assertRoute(Route.IGNORED, invite(), context);
        assertRoute(Route.CREATE, create(), context);
        assertRoute(Route.ACCEPT_INVITE, acceptInvite(), context);
        assertRoute(Route.KICK, kick(), context);
    }
}
