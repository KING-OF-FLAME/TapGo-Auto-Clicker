package io.github.kingofflame.tapgo.core.stop

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * A "run until" rule. Rules only use signals Android reports reliably to an app that does not read
 * the screen: the clock, the run's own progress and the battery. A run stops as soon as ANY rule is
 * met; the hard max-run-time limit always applies on top, so no single rule can keep a run going.
 *
 * To add a condition: add a subclass here, teach [StopConditions.isMet] and [StopConditions.describe]
 * about it, and (if it needs a new signal) add that signal to [RunSnapshot].
 */
@Serializable
sealed interface StopCondition {
    /** Stop after this many full cycles of the workflow (or chain). */
    @Serializable
    @SerialName("cycles")
    data class Cycles(val count: Int) : StopCondition

    /** Stop once the run has lasted this long. */
    @Serializable
    @SerialName("elapsed")
    data class Elapsed(val minutes: Int) : StopCondition

    /** Stop at the next occurrence of this local time after the run started. */
    @Serializable
    @SerialName("clock_time")
    data class AtClockTime(val hour: Int, val minute: Int) : StopCondition

    /** Stop when the battery drops below [percent] while not charging. */
    @Serializable
    @SerialName("battery_below")
    data class BatteryBelow(val percent: Int) : StopCondition
}

/** What the engine knows at the moment rules are checked. Null battery = unknown (never "met"). */
data class RunSnapshot(
    val nowMs: Long,
    val startedAtMs: Long,
    val cyclesCompleted: Int,
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
)

object StopConditions {
    const val MAX_RULES = 4
    const val MAX_CYCLES = 1_000_000
    const val MAX_ELAPSED_MINUTES = 24 * 60
    val BATTERY_RANGE = 5..95

    /** The first rule that is met, or null to keep running. */
    fun firstMet(rules: List<StopCondition>, snapshot: RunSnapshot, zone: ZoneId): StopCondition? =
        rules.firstOrNull { isMet(it, snapshot, zone) }

    fun isMet(rule: StopCondition, s: RunSnapshot, zone: ZoneId): Boolean = when (rule) {
        is StopCondition.Cycles -> s.cyclesCompleted >= rule.count
        is StopCondition.Elapsed -> s.nowMs - s.startedAtMs >= rule.minutes * 60_000L
        is StopCondition.AtClockTime -> s.nowMs >= deadline(rule, s.startedAtMs, zone)
        is StopCondition.BatteryBelow -> !s.charging && s.batteryPercent != null && s.batteryPercent < rule.percent
    }

    /** The moment an [StopCondition.AtClockTime] rule fires for a run that started at [startedAtMs]. */
    fun deadline(rule: StopCondition.AtClockTime, startedAtMs: Long, zone: ZoneId): Long {
        val start = Instant.ofEpochMilli(startedAtMs).atZone(zone)
        var at = ZonedDateTime.of(start.toLocalDate(), LocalTime.of(rule.hour, rule.minute), zone)
        if (!at.isAfter(start)) at = at.plusDays(1)
        return at.toInstant().toEpochMilli()
    }

    fun describe(rule: StopCondition): String = when (rule) {
        is StopCondition.Cycles -> if (rule.count == 1) "1 cycle" else "${rule.count} cycles"
        is StopCondition.Elapsed -> when {
            rule.minutes < 60 -> "${rule.minutes} min"
            rule.minutes % 60 == 0 -> "${rule.minutes / 60} h"
            else -> "${rule.minutes / 60} h ${rule.minutes % 60} min"
        }
        is StopCondition.AtClockTime -> "%02d:%02d".format(java.util.Locale.US, rule.hour, rule.minute)
        is StopCondition.BatteryBelow -> "Battery < ${rule.percent}%"
    }

    /** Why a run ended, for history and the floating controls. */
    fun reason(rule: StopCondition): String = when (rule) {
        is StopCondition.Cycles -> "Reached ${describe(rule)}"
        is StopCondition.Elapsed -> "Ran for ${describe(rule)}"
        is StopCondition.AtClockTime -> "Reached ${describe(rule)}"
        is StopCondition.BatteryBelow -> "Battery dropped below ${rule.percent}%"
    }

    /** Problems that make a set of rules unusable; empty when valid. */
    fun validate(rules: List<StopCondition>): List<String> {
        val issues = mutableListOf<String>()
        if (rules.size > MAX_RULES) issues += "Use at most $MAX_RULES stop rules."
        if (rules.groupBy { it::class }.any { it.value.size > 1 }) issues += "Each kind of stop rule can be used once."
        rules.forEach { r ->
            when (r) {
                is StopCondition.Cycles -> if (r.count !in 1..MAX_CYCLES) issues += "Cycles must be between 1 and $MAX_CYCLES."
                is StopCondition.Elapsed -> if (r.minutes !in 1..MAX_ELAPSED_MINUTES) issues += "Duration must be between 1 minute and 24 hours."
                is StopCondition.AtClockTime -> if (r.hour !in 0..23 || r.minute !in 0..59) issues += "Stop time is not a valid time."
                is StopCondition.BatteryBelow -> if (r.percent !in BATTERY_RANGE) {
                    issues += "Battery level must be between ${BATTERY_RANGE.first}% and ${BATTERY_RANGE.last}%."
                }
            }
        }
        return issues
    }
}
