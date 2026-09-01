package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * Locks the nesting state machine that stands in for the scissor facilities MITE does not have.
 *
 * <p>MITE's mapped jar contains no {@code glScissor} call at all, so the stack, the intersection with
 * the enclosing scope, and the decision of what to restore on the way out are all this project's own.
 * Every case here is pure: the stack yields an {@link ScissorScopeStack.Action} describing what the
 * caller must ask of GL, and never calls GL itself.</p>
 */
class ScissorScopeStackTest {
    private static final ScissorBox OUTER = new ScissorBox(20, 940, 200, 100);
    private static final ScissorBox INNER = new ScissorBox(100, 1000, 500, 500);
    /** {@code OUTER ∩ INNER}, computed by hand. */
    private static final ScissorBox NESTED = new ScissorBox(100, 1000, 120, 40);

    @Test
    void theOutermostScopeEnablesScissorTestAndInstallsItsOwnBox() {
        ScissorScopeStack stack = new ScissorScopeStack();

        ScissorScopeStack.Action action = stack.begin(OUTER, PriorScissorState::disabled);

        assertEquals(ScissorScopeStack.Action.Kind.ENABLE_AND_SET, action.kind());
        assertEquals(OUTER, action.box());
        assertEquals(1, stack.depth());
    }

    @Test
    void aNestedScopeIsConfinedToTheEnclosingBoxInsteadOfReplacingIt() {
        ScissorScopeStack stack = new ScissorScopeStack();
        stack.begin(OUTER, PriorScissorState::disabled);

        ScissorScopeStack.Action action = stack.begin(INNER, PriorScissorState::disabled);

        assertEquals(ScissorScopeStack.Action.Kind.SET, action.kind());
        assertEquals(NESTED, action.box());
        assertEquals(2, stack.depth());
    }

    /**
     * The behaviour upstream {@code RenderUtils.endScissor} gets wrong for the outer scope's sake:
     * leaving a nested scope must put the enclosing box back, not turn clipping off, or the rest of
     * the parent's content would paint unclipped.
     */
    @Test
    void leavingANestedScopeReinstallsTheEnclosingBoxRatherThanDisablingClipping() {
        ScissorScopeStack stack = new ScissorScopeStack();
        stack.begin(OUTER, PriorScissorState::disabled);
        stack.begin(INNER, PriorScissorState::disabled);

        ScissorScopeStack.Action action = stack.end();

        assertEquals(ScissorScopeStack.Action.Kind.SET, action.kind());
        assertEquals(OUTER, action.box());
        assertEquals(1, stack.depth());
    }

    @Test
    void leavingTheOutermostScopeDisablesScissorTestWhenItWasOffBefore() {
        ScissorScopeStack stack = new ScissorScopeStack();
        stack.begin(OUTER, PriorScissorState::disabled);

        ScissorScopeStack.Action action = stack.end();

        assertEquals(ScissorScopeStack.Action.Kind.DISABLE, action.kind());
        assertEquals(0, stack.depth());
    }

    /**
     * When something outside this mod already had scissor test on, the outermost scope is a nested
     * scope in disguise: its box is confined to the foreign one, and leaving it restores that box with
     * the test still enabled instead of switching clipping off underneath its owner.
     */
    @Test
    void aForeignEnabledScissorBoxIsTreatedAsTheEnclosingScopeAndIsRestoredOnTheWayOut() {
        ScissorBox foreign = new ScissorBox(0, 950, 300, 60);
        ScissorScopeStack stack = new ScissorScopeStack();

        ScissorScopeStack.Action begun = stack.begin(OUTER, () -> PriorScissorState.enabled(foreign));
        assertEquals(ScissorScopeStack.Action.Kind.SET, begun.kind());
        // OUTER x∈[20,220) ∩ foreign x∈[0,300) => [20,220); y∈[940,1040) ∩ [950,1010) => [950,1010).
        assertEquals(new ScissorBox(20, 950, 200, 60), begun.box());

        ScissorScopeStack.Action ended = stack.end();
        assertEquals(ScissorScopeStack.Action.Kind.SET, ended.kind());
        assertEquals(foreign, ended.box());
        assertEquals(0, stack.depth());
    }

    /**
     * Reading GL state stalls the pipeline, so the prior state is sampled once when the outermost
     * scope opens and never for a nested one; a later outermost scope samples again because the
     * state may have changed between frames.
     */
    @Test
    void thePriorStateIsSampledOncePerOutermostScopeAndNeverForANestedOne() {
        AtomicInteger samples = new AtomicInteger();
        Supplier<PriorScissorState> counting = () -> {
            samples.incrementAndGet();
            return PriorScissorState.disabled();
        };
        ScissorScopeStack stack = new ScissorScopeStack();

        stack.begin(OUTER, counting);
        stack.begin(INNER, counting);
        stack.begin(INNER, counting);
        assertEquals(1, samples.get());

        stack.end();
        stack.end();
        stack.end();
        stack.begin(OUTER, counting);
        assertEquals(2, samples.get());
    }

    @Test
    void deeperScopesCanOnlyShrinkAndADisjointChildClipsEverythingAway() {
        ScissorScopeStack stack = new ScissorScopeStack();
        stack.begin(OUTER, PriorScissorState::disabled);

        ScissorScopeStack.Action disjoint = stack.begin(new ScissorBox(500, 940, 100, 100),
            unreachablePriorState());

        assertEquals(0, disjoint.box().width());
        assertTrue(disjoint.box().isEmpty());
        assertEquals(2, stack.depth());
        // The parent is intact once the disjoint child leaves.
        assertEquals(OUTER, stack.end().box());
    }

    @Test
    void anUnbalancedEndFailsLoudlyInsteadOfCorruptingTheEnclosingScope() {
        ScissorScopeStack stack = new ScissorScopeStack();

        assertThrows(IllegalStateException.class, stack::end);

        stack.begin(OUTER, PriorScissorState::disabled);
        stack.end();
        assertThrows(IllegalStateException.class, stack::end);
    }

    @Test
    void aNullRequestedBoxIsRejectedRatherThanInstalledAsAnUnclippedScope() {
        ScissorScopeStack stack = new ScissorScopeStack();

        assertThrows(NullPointerException.class,
            () -> stack.begin(null, PriorScissorState::disabled));
        assertEquals(0, stack.depth());
    }

    /** Fails the test if a nested scope samples the prior GL state, which only depth zero may do. */
    private static Supplier<PriorScissorState> unreachablePriorState() {
        return () -> {
            throw new AssertionError("a nested scope must not sample the prior GL scissor state");
        };
    }
}
