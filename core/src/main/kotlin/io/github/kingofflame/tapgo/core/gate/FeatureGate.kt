package io.github.kingofflame.tapgo.core.gate

import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.billing.Tier
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.stop.StopCondition

/**
 * Everything a paid plan can unlock, mapped to the lowest plan that includes it. This enum is the
 * single source of truth for plan rules: screens, the paywall comparison and the automation layer
 * all ask [FeatureGate] instead of checking plans themselves.
 *
 * Free stays genuinely useful: taps, multi-point taps, swipes, scrolls, holds, waits, repeats,
 * Quick Auto Click, stop on repeat count / max run time / screen off, and three saved workflows.
 */
enum class Capability(val tier: Tier, val title: String, val description: String) {
    RemoveAds(Tier.Plus, "No ads", "Every ad is gone, everywhere in the app."),
    UnlimitedWorkflows(Tier.Plus, "Unlimited workflows", "Save as many workflows as you like."),
    DoubleTap(Tier.Plus, "Double tap", "A quick two-tap step with an adjustable gap."),
    ExecutionHistory(Tier.Plus, "Run history", "Every run logged on your device, with filters and details."),
    AdvancedStop(Tier.Plus, "Auto stop", "Stop after a number of cycles, a duration or at a set time."),
    SectionLoops(Tier.Pro, "Section loops", "Repeat part of a workflow inside a run."),
    MultiFinger(Tier.Pro, "Multi-finger tap", "Press 2–5 points at exactly the same moment."),
    ScheduledStart(Tier.Pro, "Scheduled start", "Start a saved workflow at a time you pick."),
    SmartConditions(Tier.Pro, "Smart stop conditions", "Battery level and combined “run until” rules."),
    WorkflowChaining(Tier.Pro, "Workflow chains", "Run several workflows in sequence as one automation."),
    ImportExport(Tier.Pro, "Import / export", "Back up and share workflows as files."),
    WatchMe(Tier.Max, "Watch Me recorder", "Do it once. TapGo does the repetition."),
    LongRuns(Tier.Max, "24-hour runs", "Raise the safety limit from 8 to 24 hours."),
    ;

    companion object {
        fun forTier(tier: Tier): List<Capability> = entries.filter { it.tier == tier }
    }
}

object FeatureGate {
    const val FREE_MAX_SAVED_WORKFLOWS = 3

    /** Longest run on Free, Plus and Pro. */
    const val FREE_MAX_RUN_MINUTES = 8 * 60

    /** Longest run on Max. */
    const val MAX_RUN_MINUTES_MAX_TIER = 24 * 60

    fun has(entitlements: Entitlements, capability: Capability): Boolean = when (capability) {
        // The 7-day pass and Remove Ads forever also remove ads without a plan.
        Capability.RemoveAds -> entitlements.adFree
        else -> entitlements.tier >= capability.tier
    }

    fun canCreateWorkflow(entitlements: Entitlements, savedCount: Int): Boolean =
        has(entitlements, Capability.UnlimitedWorkflows) || savedCount < FREE_MAX_SAVED_WORKFLOWS

    /** The paid capability an action needs, or null if it is free. */
    fun capabilityFor(action: Action): Capability? = when (action) {
        is Action.Loop -> Capability.SectionLoops
        is Action.DoubleTap -> Capability.DoubleTap
        is Action.MultiTap -> Capability.MultiFinger
        else -> null
    }

    fun canUseAction(entitlements: Entitlements, action: Action): Boolean =
        capabilityFor(action)?.let { has(entitlements, it) } ?: true

    /**
     * The capability a set of "run until" rules needs. Battery rules and combining several rules are
     * smart conditions; a single cycle / duration / clock rule is auto stop.
     */
    fun capabilityFor(conditions: List<StopCondition>): Capability? = when {
        conditions.isEmpty() -> null
        conditions.size > 1 || conditions.any { it is StopCondition.BatteryBelow } -> Capability.SmartConditions
        else -> Capability.AdvancedStop
    }

    fun canImportExport(entitlements: Entitlements): Boolean = has(entitlements, Capability.ImportExport)

    fun maxRunMinutes(entitlements: Entitlements): Int =
        if (has(entitlements, Capability.LongRuns)) MAX_RUN_MINUTES_MAX_TIER else FREE_MAX_RUN_MINUTES

    /** Paid capabilities a workflow uses that the current user does not have (enabled steps only). */
    fun missing(entitlements: Entitlements, workflow: Workflow): Set<Capability> =
        (workflow.steps.filter { it.enabled }.mapNotNull { capabilityFor(it.action) } + listOfNotNull(capabilityFor(workflow.stopRules)))
            .filterNot { has(entitlements, it) }
            .toSet()

    /** The lowest plan that unlocks every capability in [needed]. */
    fun planFor(needed: Collection<Capability>): Tier = needed.maxOfOrNull { it.tier } ?: Tier.Free
}
