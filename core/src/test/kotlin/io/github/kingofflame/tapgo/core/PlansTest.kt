package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.billing.AD_PASS_DURATION_MS
import io.github.kingofflame.tapgo.core.billing.CachedEntitlements
import io.github.kingofflame.tapgo.core.billing.EntitlementReconciler
import io.github.kingofflame.tapgo.core.billing.PlanChange
import io.github.kingofflame.tapgo.core.billing.EntitlementResolver
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.billing.ProductIds
import io.github.kingofflame.tapgo.core.billing.PurchaseRecord
import io.github.kingofflame.tapgo.core.billing.PurchaseStatus
import io.github.kingofflame.tapgo.core.billing.Tier
import io.github.kingofflame.tapgo.core.billing.extendAdPass
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.gate.Capability
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.validation.ValidationIssue
import io.github.kingofflame.tapgo.core.validation.WorkflowValidator
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlansTest {
    private fun owned(vararg ids: String) =
        EntitlementResolver.resolve(ids.map { PurchaseRecord(listOf(it), PurchaseStatus.Purchased, true, "t-$it") })

    @Test
    fun `highest owned plan wins across subscriptions and lifetime`() {
        assertEquals(Tier.Plus, owned(ProductIds.PLUS_SUB).tier)
        assertEquals(Tier.Max, owned(ProductIds.PLUS_LIFETIME, ProductIds.MAX_SUB).tier)
        assertEquals(Tier.Pro, owned(ProductIds.PRO_LIFETIME, ProductIds.REMOVE_ADS_LIFETIME).tier)
    }

    @Test
    fun `every paid plan is ad free`() {
        Tier.entries.drop(1).forEach { assertTrue(Entitlements.lifetime(it).adFree, "$it") }
        assertFalse(Entitlements.Free.adFree)
    }

    @Test
    fun `ad pass removes ads only while it lasts and stacks`() {
        val now = 1_000_000L
        assertTrue(Entitlements(adPassUntilMs = now + 1).adPassActive(now))
        assertFalse(Entitlements(adPassUntilMs = now).adPassActive(now))
        assertEquals(now + AD_PASS_DURATION_MS, extendAdPass(0, now))
        assertEquals(now + 2 * AD_PASS_DURATION_MS, extendAdPass(now + AD_PASS_DURATION_MS, now))
        assertFalse(Entitlements(adPassUntilMs = now + 5).pro)
    }

    @Test
    fun `features unlock by plan`() {
        val plus = Entitlements.lifetime(Tier.Plus)
        val pro = Entitlements.lifetime(Tier.Pro)
        val max = Entitlements.lifetime(Tier.Max)
        assertTrue(FeatureGate.has(plus, Capability.ExecutionHistory))
        assertFalse(FeatureGate.has(plus, Capability.MultiFinger))
        assertTrue(FeatureGate.has(pro, Capability.ScheduledStart))
        assertFalse(FeatureGate.has(pro, Capability.WatchMe))
        assertTrue(FeatureGate.has(max, Capability.WatchMe))
        assertTrue(FeatureGate.canCreateWorkflow(plus, 100))
        assertEquals(FeatureGate.MAX_RUN_MINUTES_MAX_TIER, FeatureGate.maxRunMinutes(max))
        assertEquals(FeatureGate.FREE_MAX_RUN_MINUTES, FeatureGate.maxRunMinutes(pro))
    }

    @Test
    fun `multi tap needs pro and two to five fingers`() {
        val two = Action.MultiTap(listOf(NormalizedPoint(0.2f, 0.5f), NormalizedPoint(0.8f, 0.5f)))
        assertFalse(FeatureGate.canUseAction(Entitlements.lifetime(Tier.Plus), two))
        assertTrue(FeatureGate.canUseAction(Entitlements.lifetime(Tier.Pro), two))
        assertEquals(setOf(Capability.MultiFinger), FeatureGate.missing(Entitlements.Free, Workflow(name = "m", steps = listOf(Step(action = two)))))

        assertTrue(WorkflowValidator.validate(Workflow(name = "ok", steps = listOf(Step(action = two)))).isEmpty())
        val one = Action.MultiTap(listOf(NormalizedPoint.Center))
        val issues = WorkflowValidator.validate(Workflow(name = "bad", steps = listOf(Step(action = one))))
        assertTrue(issues.any { it.code == ValidationIssue.Code.MULTI_TAP_POINTS })
    }
}

class PlanChangeTest {
    @Test
    fun `subscription changes pick the right kind`() {
        assertEquals(PlanChange.Kind.New, PlanChange.kind(Tier.Free, Tier.Pro))
        assertEquals(PlanChange.Kind.Upgrade, PlanChange.kind(Tier.Plus, Tier.Max))
        assertEquals(PlanChange.Kind.Downgrade, PlanChange.kind(Tier.Max, Tier.Plus))
        assertEquals(PlanChange.Kind.ChangePeriod, PlanChange.kind(Tier.Pro, Tier.Pro))
    }

    @Test
    fun `lifetime and subscription tiers combine and redundant subscriptions are flagged`() {
        val e = Entitlements(lifetimeTier = Tier.Pro, subscriptionTier = Tier.Plus)
        assertEquals(Tier.Pro, e.tier)
        assertTrue(e.redundantSubscription)
        assertTrue(PlanChange.alreadyCovered(e, Tier.Plus))
        assertFalse(PlanChange.alreadyCovered(e, Tier.Max))
    }

    @Test
    fun `offline, subscriptions lapse after the short grace but lifetime stays`() {
        val reconciler = EntitlementReconciler(offlineGraceMs = 1_000, subscriptionGraceMs = 100)
        val cache = CachedEntitlements(Entitlements(lifetimeTier = Tier.Plus, subscriptionTier = Tier.Max), 0)
        assertEquals(Tier.Max, reconciler.onPlayUnavailable(cache, 50).entitlements.tier)
        assertEquals(Tier.Plus, reconciler.onPlayUnavailable(cache, 500).entitlements.tier)
        assertEquals(Tier.Plus, reconciler.onPlayUnavailable(cache, 5_000).entitlements.tier)
    }

    @Test
    fun `expired subscription disappears when Play no longer reports it`() {
        val reconciler = EntitlementReconciler()
        val active = reconciler.onPlayResult(listOf(PurchaseRecord(listOf(ProductIds.PRO_SUB), PurchaseStatus.Purchased, true, "t")), 0)
        assertEquals(Tier.Pro, active.entitlements.tier)
        val expired = reconciler.onPlayResult(emptyList(), 10)
        assertEquals(Tier.Free, expired.entitlements.tier)
        assertEquals(Tier.Free, expired.cache!!.entitlements.subscriptionTier)
    }
}
