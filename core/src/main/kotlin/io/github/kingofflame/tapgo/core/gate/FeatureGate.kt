package io.github.kingofflame.tapgo.core.gate

import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.Workflow

/**
 * Free vs Pro rules in one place.
 *
 * Free: tap, multi-point tap, swipe, hold, wait, tap/swipe chains, whole-workflow repeat,
 * Quick Auto Click, up to [FREE_MAX_SAVED_WORKFLOWS] saved workflows.
 * Pro: unlimited workflows, section loops, double tap, import/export.
 */
object FeatureGate {
    const val FREE_MAX_SAVED_WORKFLOWS = 3

    enum class ProFeature { UnlimitedWorkflows, SectionLoop, DoubleTap, ImportExport }

    fun canCreateWorkflow(entitlements: Entitlements, savedCount: Int): Boolean =
        entitlements.pro || savedCount < FREE_MAX_SAVED_WORKFLOWS

    fun isProAction(action: Action): Boolean = action is Action.Loop || action is Action.DoubleTap

    fun canUseAction(entitlements: Entitlements, action: Action): Boolean =
        entitlements.pro || !isProAction(action)

    fun canImportExport(entitlements: Entitlements): Boolean = entitlements.pro

    /** Pro features a workflow uses that the current user does not have (enabled steps only). */
    fun missingFeatures(entitlements: Entitlements, workflow: Workflow): Set<ProFeature> {
        if (entitlements.pro) return emptySet()
        return workflow.steps.filter { it.enabled }.mapNotNull {
            when (it.action) {
                is Action.Loop -> ProFeature.SectionLoop
                is Action.DoubleTap -> ProFeature.DoubleTap
                else -> null
            }
        }.toSet()
    }
}
