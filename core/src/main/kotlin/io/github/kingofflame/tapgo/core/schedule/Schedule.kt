package io.github.kingofflame.tapgo.core.schedule

import io.github.kingofflame.tapgo.core.model.newId
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Starts a saved workflow at a set time of day. [days] holds ISO day numbers (1 = Monday ... 7 =
 * Sunday); empty means "once", at the next occurrence of the time.
 */
@Serializable
data class Schedule(
    val id: String = newId(),
    val workflowId: String,
    val workflowName: String,
    val hour: Int,
    val minute: Int,
    val days: Set<Int> = emptySet(),
    /** One-off schedules turn themselves off after firing. */
    val enabled: Boolean = true,
) {
    init {
        require(hour in 0..23 && minute in 0..59) { "Invalid time" }
        require(days.all { it in 1..7 }) { "Invalid day" }
    }

    val repeats: Boolean get() = days.isNotEmpty()
}

object Schedules {
    const val MAX_SCHEDULES = 20

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(Schedule.serializer())

    fun encode(list: List<Schedule>): String = json.encodeToString(serializer, list)

    fun decode(text: String?): List<Schedule> {
        if (text.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString(serializer, text)
        } catch (e: SerializationException) {
            emptyList()
        } catch (e: IllegalArgumentException) {
            emptyList()
        }
    }

    /**
     * Next time [schedule] should fire strictly after [nowMs], or null if it is disabled.
     * Handles DST gaps by letting java.time shift the local time forward.
     */
    fun nextFireMs(schedule: Schedule, nowMs: Long, zone: ZoneId): Long? {
        if (!schedule.enabled) return null
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        val time = LocalTime.of(schedule.hour, schedule.minute)
        var date: LocalDate = now.toLocalDate()
        repeat(8) {
            val candidate = ZonedDateTime.of(date, time, zone)
            val dayOk = !schedule.repeats || date.dayOfWeek.value in schedule.days
            if (dayOk && candidate.isAfter(now)) return candidate.toInstant().toEpochMilli()
            date = date.plusDays(1)
        }
        return null
    }

    /** Short human text such as "Daily", "Weekdays", "Mon, Wed" or "Once". */
    fun describeDays(days: Set<Int>): String = when {
        days.isEmpty() -> "Once"
        days.size == 7 -> "Every day"
        days == setOf(1, 2, 3, 4, 5) -> "Weekdays"
        days == setOf(6, 7) -> "Weekends"
        else -> days.sorted().joinToString(", ") { d ->
            DayOfWeek.of(d).name.lowercase().replaceFirstChar { it.uppercase() }.take(3)
        }
    }
}
