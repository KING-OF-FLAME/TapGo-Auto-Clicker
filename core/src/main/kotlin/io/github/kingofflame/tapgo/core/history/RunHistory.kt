package io.github.kingofflame.tapgo.core.history

import io.github.kingofflame.tapgo.core.engine.RunOutcome
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** One finished (or skipped) run, kept on the device only. */
@Serializable
data class RunRecord(
    val workflowId: String? = null,
    val workflowName: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val gestures: Long,
    val cycles: Int,
    val result: RunResult,
    /** Why it ended (failure message, stop rule, skip reason…); null for a normal finish. */
    val detail: String? = null,
    val scheduled: Boolean = false,
    /** A workflow chain rather than a single workflow. */
    val chain: Boolean = false,
    /** Where it failed, e.g. "Step 3 · Tap". */
    val failedStep: String? = null,
    /** Chains with "Skip & continue": workflows that failed but were skipped. */
    val skippedFailures: Int = 0,
) {
    val durationMs: Long get() = (endedAtMs - startedAtMs).coerceAtLeast(0)
}

@Serializable
enum class RunResult {
    @SerialName("completed") Completed,
    @SerialName("stopped") Stopped,
    @SerialName("time_limit") TimeLimit,
    @SerialName("screen_off") ScreenOff,
    @SerialName("service_off") ServiceOff,
    @SerialName("failed") Failed,
    @SerialName("skipped") Skipped,
    @SerialName("condition_met") ConditionMet,
    ;

    companion object {
        fun of(outcome: RunOutcome): RunResult = when (outcome) {
            RunOutcome.Completed -> Completed
            RunOutcome.StoppedByUser -> Stopped
            RunOutcome.TimeLimitReached -> TimeLimit
            RunOutcome.ScreenTurnedOff -> ScreenOff
            RunOutcome.ServiceDisconnected -> ServiceOff
            is RunOutcome.Failed -> Failed
            is RunOutcome.ConditionMet -> ConditionMet
        }
    }
}

/** Newest-first list of runs, capped at [MAX_RECORDS]. */
object RunHistory {
    const val MAX_RECORDS = 200

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(RunRecord.serializer())

    fun add(history: List<RunRecord>, record: RunRecord): List<RunRecord> = (listOf(record) + history).take(MAX_RECORDS)

    fun encode(history: List<RunRecord>): String = json.encodeToString(serializer, history)

    /** Corrupt or missing data reads as an empty history rather than crashing. */
    fun decode(text: String?): List<RunRecord> {
        if (text.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString(serializer, text)
        } catch (e: SerializationException) {
            emptyList()
        } catch (e: IllegalArgumentException) {
            emptyList()
        }
    }

    data class Totals(val runs: Int, val gestures: Long, val durationMs: Long)

    fun totals(history: List<RunRecord>): Totals = Totals(
        runs = history.count { it.result != RunResult.Skipped },
        gestures = history.sumOf { it.gestures },
        durationMs = history.sumOf { it.durationMs },
    )
}
