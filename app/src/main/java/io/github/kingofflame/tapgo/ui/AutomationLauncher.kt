package io.github.kingofflame.tapgo.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.automation.AccessibilityStatus
import io.github.kingofflame.tapgo.automation.SessionRequest
import io.github.kingofflame.tapgo.core.gate.Capability
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.ui.navigation.Routes
import kotlinx.coroutines.launch

fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Single entry point for starting floating controls. Enforces the consent order:
 * disclosure accepted → service enabled → session opened. The app then steps aside so the user
 * can switch to the app they want to automate; nothing runs until they press Play.
 */
@Composable
fun rememberAutomationLauncher(nav: NavController): (SessionRequest) -> Unit {
    val context = LocalContext.current
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    return remember(nav, container) {
        { request ->
            scope.launch {
                val c = container ?: return@launch
                val settings = c.settingsRepository.current()
                when {
                    !settings.disclosureAccepted -> nav.navigate(Routes.DISCLOSURE)
                    !c.automationBridge.serviceConnected.value || !AccessibilityStatus.isEnabled(context) ->
                        nav.navigate(Routes.HELP)
                    c.automationBridge.open(request) -> context.findActivity()?.moveTaskToBack(true)
                    else -> nav.navigate(Routes.HELP)
                }
            }
        }
    }
}

/**
 * Runs a workflow through the floating controls after checking plan rules. [onNeedsPlan] receives
 * the capabilities the workflow uses that the user's plan doesn't include.
 */
@Composable
fun rememberWorkflowRunner(
    nav: NavController,
    onNeedsPlan: (Set<Capability>) -> Unit,
): (io.github.kingofflame.tapgo.core.model.Workflow) -> Unit {
    val container = LocalAppContainer.current
    val openSession = rememberAutomationLauncher(nav)
    val scope = rememberCoroutineScope()
    return remember(nav, container, openSession) {
        { workflow ->
            scope.launch {
                val c = container ?: return@launch
                val entitlements = c.billing.entitlements.value
                val missing = FeatureGate.missing(entitlements, workflow)
                if (missing.isNotEmpty()) {
                    onNeedsPlan(missing)
                } else {
                    val s = c.settingsRepository.current()
                    openSession(
                        SessionRequest.RunWorkflow(
                            workflow,
                            io.github.kingofflame.tapgo.automation.RunOptions(s.maxRunMinutes, s.stopOnScreenOff),
                        ),
                    )
                }
            }
        }
    }
}

/**
 * Runs a chain through the floating controls after checking plan rules for the chain and every
 * workflow in it. [onNeedsPlan] receives what's missing.
 */
@Composable
fun rememberChainRunner(
    nav: NavController,
    onNeedsPlan: (Set<Capability>) -> Unit,
): (io.github.kingofflame.tapgo.core.chain.Chain) -> Unit {
    val container = LocalAppContainer.current
    val openSession = rememberAutomationLauncher(nav)
    val scope = rememberCoroutineScope()
    return remember(nav, container, openSession) {
        { chain ->
            scope.launch {
                val c = container ?: return@launch
                val entitlements = c.billing.entitlements.value
                val workflows = c.workflowRepository.getAll().associateBy { it.id }
                val used = chain.items.mapNotNull { workflows[it.workflowId] }
                val missing = buildSet {
                    if (!FeatureGate.has(entitlements, Capability.WorkflowChaining)) add(Capability.WorkflowChaining)
                    FeatureGate.capabilityFor(chain.stopRules)?.takeUnless { FeatureGate.has(entitlements, it) }?.let(::add)
                    used.forEach { addAll(FeatureGate.missing(entitlements, it)) }
                }
                if (missing.isNotEmpty()) {
                    onNeedsPlan(missing)
                } else {
                    val s = c.settingsRepository.current()
                    openSession(
                        SessionRequest.RunChain(
                            chain,
                            workflows.filterKeys { id -> chain.items.any { it.workflowId == id } },
                            io.github.kingofflame.tapgo.automation.RunOptions(s.maxRunMinutes, s.stopOnScreenOff),
                        ),
                    )
                }
            }
        }
    }
}
