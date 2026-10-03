package io.github.kingofflame.tapgo

import android.app.Application
import android.app.KeyguardManager
import android.os.PowerManager
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.kingofflame.tapgo.ads.AdsManager
import io.github.kingofflame.tapgo.automation.AutomationBridge
import io.github.kingofflame.tapgo.automation.BridgeEvent
import io.github.kingofflame.tapgo.automation.RunOptions
import io.github.kingofflame.tapgo.automation.SessionRequest
import io.github.kingofflame.tapgo.billing.BillingRepository
import io.github.kingofflame.tapgo.core.ads.AdPolicy
import io.github.kingofflame.tapgo.core.engine.RunOutcome
import io.github.kingofflame.tapgo.core.gate.Capability
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.history.RunRecord
import io.github.kingofflame.tapgo.core.history.RunResult
import io.github.kingofflame.tapgo.core.model.QuickSessionBuilder
import io.github.kingofflame.tapgo.data.SaveResult
import io.github.kingofflame.tapgo.data.WorkflowRepository
import io.github.kingofflame.tapgo.data.db.TapGoDatabase
import io.github.kingofflame.tapgo.data.history.RunHistoryRepository
import io.github.kingofflame.tapgo.data.settings.SettingsRepository
import io.github.kingofflame.tapgo.schedule.ScheduleAlarms
import io.github.kingofflame.tapgo.schedule.ScheduleRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Manual dependency container; one instance per process, created by [TapGoApplication]. */
class AppContainer(private val app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val database = TapGoDatabase.create(app)
    val workflowRepository = WorkflowRepository(database.workflowDao())
    val settingsRepository = SettingsRepository(app)
    val runHistory = RunHistoryRepository(app)
    val schedules = ScheduleRepository(app)
    val automationBridge = AutomationBridge()
    val billing = BillingRepository(app, appScope, settingsRepository)
    val ads = AdsManager(app, appScope, billing, automationBridge, AdPolicy())

    init {
        appScope.launch {
            automationBridge.events.collect { event ->
                when (event) {
                    is BridgeEvent.RunFinished -> {
                        event.workflowId?.let { workflowRepository.markRun(it) }
                        runHistory.add(
                            RunRecord(
                                workflowId = event.workflowId,
                                workflowName = event.workflowName,
                                startedAtMs = event.startedAtMs,
                                endedAtMs = System.currentTimeMillis(),
                                gestures = event.gestures,
                                cycles = event.cycles,
                                result = RunResult.of(event.outcome),
                                detail = (event.outcome as? RunOutcome.Failed)?.message,
                                scheduled = event.scheduled,
                            ),
                        )
                    }
                    is BridgeEvent.SaveQuickRequested -> saveQuickSession(event)
                    is BridgeEvent.SaveRecordingRequested -> {
                        val message = when (val result = workflowRepository.save(event.workflow, billing.entitlements.value)) {
                            is SaveResult.Saved -> "Saved “${result.workflow.name}”. Open it from Workflows to run or edit it."
                            SaveResult.LimitReached -> "Your workflow limit is reached. Delete one to save this recording."
                            is SaveResult.Invalid -> result.reasons.firstOrNull() ?: "Could not save the recording."
                        }
                        automationBridge.showMessage(message)
                    }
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

    /**
     * Runs schedule [id] if everything needed is in place; otherwise records why it was skipped.
     * Re-arms repeating schedules and switches one-off schedules off.
     */
    suspend fun runScheduled(id: String) {
        val schedule = schedules.current().firstOrNull { it.id == id } ?: return
        if (schedule.repeats) ScheduleAlarms.sync(app, schedules.current()) else schedules.setEnabled(id, false)
        if (!schedule.enabled) return

        val workflow = workflowRepository.get(schedule.workflowId)
        val entitlements = billing.entitlements.value
        val power = app.getSystemService(PowerManager::class.java)
        val keyguard = app.getSystemService(KeyguardManager::class.java)
        val settings = settingsRepository.current()
        val skipReason = when {
            workflow == null -> "The workflow was deleted."
            !FeatureGate.has(entitlements, Capability.ScheduledStart) -> "Scheduled start needs TapGo Pro."
            FeatureGate.missing(entitlements, workflow).isNotEmpty() -> "The workflow uses steps your plan doesn't include."
            !automationBridge.serviceConnected.value -> "TapGo's accessibility service was off."
            power?.isInteractive != true || keyguard?.isKeyguardLocked == true -> "The phone was locked or the screen was off."
            automationBridge.runState.value.isActive -> "Another run was already going."
            else -> null
        }
        val started = skipReason == null && automationBridge.openAndStart(
            SessionRequest.RunWorkflow(workflow!!, RunOptions(settings.maxRunMinutes, settings.stopOnScreenOff)),
            scheduled = true,
        )
        if (!started) {
            val now = System.currentTimeMillis()
            runHistory.add(
                RunRecord(
                    workflowId = schedule.workflowId,
                    workflowName = schedule.workflowName,
                    startedAtMs = now,
                    endedAtMs = now,
                    gestures = 0,
                    cycles = 0,
                    result = RunResult.Skipped,
                    detail = skipReason ?: "The run could not be started.",
                    scheduled = true,
                ),
            )
        }
    }

    private suspend fun saveQuickSession(event: BridgeEvent.SaveQuickRequested) {
        val name = "Quick " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date())
        val workflow = QuickSessionBuilder.build(name.take(60), event.targets, event.settings)
        val message = when (val result = workflowRepository.save(workflow, billing.entitlements.value)) {
            is SaveResult.Saved -> "Saved as “${result.workflow.name}”."
            SaveResult.LimitReached -> "Free plan holds 3 workflows. Delete one or get TapGo Plus to save more."
            is SaveResult.Invalid -> result.reasons.firstOrNull() ?: "Could not save."
        }
        automationBridge.showMessage(message)
    }
}

val LocalAppContainer = staticCompositionLocalOf<AppContainer?> { null }
