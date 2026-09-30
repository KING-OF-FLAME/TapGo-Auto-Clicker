package io.github.kingofflame.tapgo

import android.app.Application
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.kingofflame.tapgo.ads.AdsManager
import io.github.kingofflame.tapgo.automation.AutomationBridge
import io.github.kingofflame.tapgo.automation.BridgeEvent
import io.github.kingofflame.tapgo.billing.BillingRepository
import io.github.kingofflame.tapgo.core.ads.AdPolicy
import io.github.kingofflame.tapgo.core.model.QuickSessionBuilder
import io.github.kingofflame.tapgo.data.SaveResult
import io.github.kingofflame.tapgo.data.WorkflowRepository
import io.github.kingofflame.tapgo.data.db.TapGoDatabase
import io.github.kingofflame.tapgo.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Manual dependency container; one instance per process, created by [TapGoApplication]. */
class AppContainer(app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val database = TapGoDatabase.create(app)
    val workflowRepository = WorkflowRepository(database.workflowDao())
    val settingsRepository = SettingsRepository(app)
    val automationBridge = AutomationBridge()
    val billing = BillingRepository(app, appScope, settingsRepository)
    val ads = AdsManager(app, appScope, billing, automationBridge, AdPolicy())

    init {
        appScope.launch {
            automationBridge.events.collect { event ->
                when (event) {
                    is BridgeEvent.RunFinished -> {
                        event.workflowId?.let { workflowRepository.markRun(it) }
                    }
                    is BridgeEvent.SaveQuickRequested -> saveQuickSession(event)
                    is BridgeEvent.WorkflowPositionsChanged -> {
                        // Saved workflows keep the new marker positions automatically.
                        if (workflowRepository.get(event.workflow.id) != null) {
                            workflowRepository.save(event.workflow, billing.entitlements.value)
                        }
                    }
                }
            }
        }
    }

    private suspend fun saveQuickSession(event: BridgeEvent.SaveQuickRequested) {
        val name = "Quick " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date())
        val workflow = QuickSessionBuilder.build(name.take(60), event.targets, event.settings)
        val message = when (val result = workflowRepository.save(workflow, billing.entitlements.value)) {
            is SaveResult.Saved -> "Saved as “${result.workflow.name}”."
            SaveResult.LimitReached -> "Free plan holds 3 workflows. Delete one or unlock Pro to save more."
            is SaveResult.Invalid -> result.reasons.firstOrNull() ?: "Could not save."
        }
        automationBridge.showMessage(message)
    }
}

val LocalAppContainer = staticCompositionLocalOf<AppContainer?> { null }
