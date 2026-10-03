package io.github.kingofflame.tapgo.core.gate

import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.billing.Tier
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.Workflow

/**
 * Plan rules in one place. Each plan includes everything below it.
 *
 * Free: tap, multi-point tap, swipe, hold, scroll, wait, whole-workflow repeat, Quick Auto Click,
 * up to [FREE_MAX_SAVED_WORKFLOWS] saved workflows, runs up to [FREE_MAX_RUN_MINUTES] minutes.
 * Plus: no ads, unlimited workflows, double tap, run history.
 * Pro: section loops, multi-finger tap, scheduled start, import/export.
 * Max: Watch Me recorder, runs up to [MAX_RUN_MINUTES_MAX_TIER] minutes.
 */
object FeatureGate {
    const val FREE_MAX_SAVED_WORKFLOWS = 3

    /** Longest run on Free, Plus and Pro. */
    const val FREE_MAX_RUN_MINUTES = 8 * 60

    /** Longest run on Max. */
    const val MAX_RUN_MINUTES_MAX_TIER = 24 * 60

    enum class ProFeature(val tier: Tier, val title: String) {
        UnlimitedWorkflows(Tier.Plus, "Unlimited workflows"),
        DoubleTap(Tier.Plus, "Double tap"),
        RunHistory(Tier.Plus, "Run history"),
        SectionLoop(Tier.Pro, "Section loops"),
        MultiTap(Tier.Pro, "Multi-finger tap"),
        ScheduledStart(Tier.Pro, "Scheduled start"),
        ImportExport(Tier.Pro, "Import / export"),
        WatchMe(Tier.Max, "Watch Me recorder"),
        LongRuns(Tier.Max, "Runs up to 24 hours"),
    }

    fun has(entitlements: Entitlements, feature: ProFeature): Boolean = entitlements.tier >= feature.tier

    fun canCreateWorkflow(entitlements: Entitlements, savedCount: Int): Boolean =
        has(entitlements, ProFeature.UnlimitedWorkflows) || savedCount < FREE_MAX_SAVED_WORKFLOWS

    /** The paid feature an action needs, or null if it is free. */
    fun featureFor(action: Action): ProFeature? = when (action) {
        is Action.Loop -> ProFeature.SectionLoop
        is Action.DoubleTap -> ProFeature.DoubleTap
        is Action.MultiTap -> ProFeature.MultiTap
        else -> null
    }

    fun isProAction(action: Action): Boolean = featureFor(action) != null

    fun canUseAction(entitlements: Entitlements, action: Action): Boolean =
        featureFor(action)?.let { has(entitlements, it) } ?: true

    fun canImportExport(entitlements: Entitlements): Boolean = has(entitlements, ProFeature.ImportExport)

    fun maxRunMinutes(entitlements: Entitlements): Int =
        if (has(entitlements, ProFeature.LongRuns)) MAX_RUN_MINUTES_MAX_TIER else FREE_MAX_RUN_MINUTES

    /** Paid features a workflow uses that the current user does not have (enabled steps only). */
    fun missingFeatures(entitlements: Entitlements, workflow: Workflow): Set<ProFeature> =
        workflow.steps.filter { it.enabled }
            .mapNotNull { featureFor(it.action) }
            .filterNot { has(entitlements, it) }
            .toSet()
}
