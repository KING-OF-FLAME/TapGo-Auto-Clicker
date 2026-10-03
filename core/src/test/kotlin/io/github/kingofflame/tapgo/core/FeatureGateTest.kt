package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.billing.Tier
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.gate.FeatureGate.ProFeature
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.QuickSessionBuilder
import io.github.kingofflame.tapgo.core.model.QuickSettings
import io.github.kingofflame.tapgo.core.model.QuickTarget
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.validation.WorkflowValidator
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeatureGateTest {
    private val free = Entitlements.Free
    private val pro = Entitlements(tier = Tier.Pro)
    private val adFreeOnly = Entitlements(removeAds = true)

    @Test
    fun `free tier is limited to three saved workflows`() {
        assertTrue(FeatureGate.canCreateWorkflow(free, 2))
        assertFalse(FeatureGate.canCreateWorkflow(free, 3))
        assertFalse(FeatureGate.canCreateWorkflow(adFreeOnly, 3))
        assertTrue(FeatureGate.canCreateWorkflow(pro, 500))
    }

    @Test
    fun `core gestures are free, advanced ones are pro`() {
        assertTrue(FeatureGate.canUseAction(free, Action.Tap(NormalizedPoint.Center)))
        assertTrue(FeatureGate.canUseAction(free, Action.LongPress(NormalizedPoint.Center)))
        assertTrue(FeatureGate.canUseAction(free, Action.Wait(10)))
        assertFalse(FeatureGate.canUseAction(free, Action.Loop(2, 1)))
        assertFalse(FeatureGate.canUseAction(free, Action.DoubleTap(NormalizedPoint.Center)))
        assertTrue(FeatureGate.canUseAction(pro, Action.Loop(2, 1)))
        assertFalse(FeatureGate.canImportExport(adFreeOnly))
    }

    @Test
    fun `missing features ignore disabled steps`() {
        val wf = workflow(tap(), loop(2, 1), Step(action = Action.DoubleTap(NormalizedPoint.Center), enabled = false))
        assertEquals(setOf(ProFeature.SectionLoop), FeatureGate.missingFeatures(free, wf))
        assertEquals(emptySet(), FeatureGate.missingFeatures(pro, wf))
    }

    @Test
    fun `quick session builds a valid tap and swipe chain`() {
        val targets = listOf(
            QuickTarget.TapTarget(point = NormalizedPoint(0.2f, 0.2f)),
            QuickTarget.SwipeTarget(start = NormalizedPoint(0.5f, 0.9f), end = NormalizedPoint(0.5f, 0.1f)),
            QuickTarget.TapTarget(point = NormalizedPoint(0.8f, 0.8f), enabled = false),
        )
        val wf = QuickSessionBuilder.build("Quick", targets, QuickSettings(intervalMs = 10, repeat = Repeat.UntilStopped))
        assertEquals(6, wf.steps.size)
        assertEquals(2, wf.enabledGestureCount)
        assertEquals(50L, (wf.steps[1].action as Action.Wait).durationMs) // interval clamped to minimum
        assertTrue(WorkflowValidator.validate(wf).isEmpty())
    }
}
