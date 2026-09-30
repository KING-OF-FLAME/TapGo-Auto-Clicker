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
 * Runs a saved workflow through the floating controls after checking Pro-only steps.
 * [onNeedsPro] is invoked instead when the workflow uses features the user has not unlocked.
 */
@Composable
fun rememberWorkflowRunner(nav: NavController, onNeedsPro: () -> Unit): (io.github.kingofflame.tapgo.core.model.Workflow) -> Unit {
    val container = LocalAppContainer.current
    val openSession = rememberAutomationLauncher(nav)
    val scope = rememberCoroutineScope()
    return remember(nav, container, openSession) {
        { workflow ->
            scope.launch {
                val c = container ?: return@launch
                val entitlements = c.billing.entitlements.value
                if (io.github.kingofflame.tapgo.core.gate.FeatureGate.missingFeatures(entitlements, workflow).isNotEmpty()) {
                    onNeedsPro()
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
