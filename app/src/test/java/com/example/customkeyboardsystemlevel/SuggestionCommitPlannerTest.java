package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ModifierKey;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class SuggestionCommitPlannerTest {

    @Test
    public void replacesPrefixWithAccentedSuggestionAndTrailingSpace() {
        SuggestionCommitPlanner.CommitPlan plan = SuggestionCommitPlanner.plan("cancio", "canción");

        assertNotNull(plan);
        assertEquals(6, plan.getDeleteBeforeCount());
        assertEquals("canción ", plan.getTextToCommit());
    }

    @Test
    public void preservesCapitalizationFromCurrentWord() {
        SuggestionCommitPlanner.CommitPlan fromLower = SuggestionCommitPlanner.plan("Hol", "hola");
        assertNotNull(fromLower);
        assertEquals(3, fromLower.getDeleteBeforeCount());
        assertEquals("Hola ", fromLower.getTextToCommit());

        SuggestionCommitPlanner.CommitPlan fromCapitalized = SuggestionCommitPlanner.plan("Hol", "Hola");
        assertNotNull(fromCapitalized);
        assertEquals(3, fromCapitalized.getDeleteBeforeCount());
        assertEquals("Hola ", fromCapitalized.getTextToCommit());
    }

    @Test
    public void preservesAllUppercaseFromCurrentWord() {
        SuggestionCommitPlanner.CommitPlan plan = SuggestionCommitPlanner.plan("HOL", "hola");

        assertNotNull(plan);
        assertEquals(3, plan.getDeleteBeforeCount());
        assertEquals("HOLA ", plan.getTextToCommit());
    }

    @Test
    public void returnsNullWhenSuggestionOrCurrentWordIsMissing() {
        assertNull(SuggestionCommitPlanner.plan("cancio", ""));
        assertNull(SuggestionCommitPlanner.plan("cancio", "   "));
        assertNull(SuggestionCommitPlanner.plan("cancio", null));
        assertNull(SuggestionCommitPlanner.plan("", "canción"));
        assertNull(SuggestionCommitPlanner.plan(null, "canción"));
    }

    @Test
    public void returnsNullWhenCursorMovedToUnrelatedWord() {
        assertNull(SuggestionCommitPlanner.plan("perro", "canción"));
        assertNull(SuggestionCommitPlanner.plan("nin", "niño"));
    }

    @Test
    public void acceptsMatchingEnyePrefix() {
        SuggestionCommitPlanner.CommitPlan plan = SuggestionCommitPlanner.plan("niñ", "niño");

        assertNotNull(plan);
        assertEquals(3, plan.getDeleteBeforeCount());
        assertEquals("niño ", plan.getTextToCommit());
    }

    @Test
    public void consumesShiftOneShotWithoutClearingLockedShift() {
        ModifierStateManager modifiers = new ModifierStateManager();
        modifiers.toggle(ModifierKey.SHIFT);
        assertEquals(ModifierStateManager.ModifierState.ACTIVE, modifiers.getState(ModifierKey.SHIFT));

        SuggestionCommitPlanner.CommitPlan plan = SuggestionCommitPlanner.plan("Hol", "Hola");
        assertNotNull(plan);
        modifiers.consumeOneShot();
        assertEquals(ModifierStateManager.ModifierState.OFF, modifiers.getState(ModifierKey.SHIFT));

        modifiers.lock(ModifierKey.SHIFT);
        assertEquals(ModifierStateManager.ModifierState.LOCKED, modifiers.getState(ModifierKey.SHIFT));
        modifiers.consumeOneShot();
        assertEquals(ModifierStateManager.ModifierState.LOCKED, modifiers.getState(ModifierKey.SHIFT));
    }

    @Test
    public void insertsNextWordAfterSpaceWithoutDeletingPreviousText() {
        CurrentWordExtractor.WordContext ctx = CurrentWordExtractor.extractWordContext("buenos ");
        SuggestionCommitPlanner.CommitPlan plan = SuggestionCommitPlanner.planForContext(ctx, "días");

        assertNotNull(plan);
        assertEquals(0, plan.getDeleteBeforeCount());
        assertEquals("días ", plan.getTextToCommit());
    }

    @Test
    public void returnsNullForNextWordWhenContextHasNoPreviousWordOrNoTrailingSpace() {
        CurrentWordExtractor.WordContext afterPeriod = CurrentWordExtractor.extractWordContext("Hola. ");
        assertNull(SuggestionCommitPlanner.planForContext(afterPeriod, "días"));

        CurrentWordExtractor.WordContext noSpace = CurrentWordExtractor.extractWordContext("Hola.");
        assertNull(SuggestionCommitPlanner.planForContext(noSpace, "días"));

        CurrentWordExtractor.WordContext empty = CurrentWordExtractor.extractWordContext("");
        assertNull(SuggestionCommitPlanner.planForContext(empty, "días"));
    }

    @Test
    public void delegatesToPrefixReplacementWhenContextHasPartialCurrentWord() {
        CurrentWordExtractor.WordContext ctx = CurrentWordExtractor.extractWordContext("buenos d");
        SuggestionCommitPlanner.CommitPlan plan = SuggestionCommitPlanner.planForContext(ctx, "días");

        assertNotNull(plan);
        assertEquals(1, plan.getDeleteBeforeCount());
        assertEquals("días ", plan.getTextToCommit());
    }
}
