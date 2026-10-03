package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.history.RunHistory
import io.github.kingofflame.tapgo.core.history.RunRecord
import io.github.kingofflame.tapgo.core.history.RunResult
import io.github.kingofflame.tapgo.core.schedule.Schedule
import io.github.kingofflame.tapgo.core.schedule.Schedules
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ScheduleTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun `once fires today if still ahead, else tomorrow`() {
        val s = Schedule(workflowId = "w", workflowName = "W", hour = 9, minute = 30)
        // Saturday 3 Oct 2026, 08:00
        assertEquals(ms(2026, 10, 3, 9, 30), Schedules.nextFireMs(s, ms(2026, 10, 3, 8, 0), zone))
        assertEquals(ms(2026, 10, 4, 9, 30), Schedules.nextFireMs(s, ms(2026, 10, 3, 9, 30), zone))
    }

    @Test
    fun `weekday schedule skips the weekend`() {
        val s = Schedule(workflowId = "w", workflowName = "W", hour = 7, minute = 0, days = setOf(1, 2, 3, 4, 5))
        // Saturday -> Monday 5 Oct
        assertEquals(ms(2026, 10, 5, 7, 0), Schedules.nextFireMs(s, ms(2026, 10, 3, 12, 0), zone))
        assertEquals("Weekdays", Schedules.describeDays(s.days))
    }

    @Test
    fun `disabled schedules never fire and data round-trips`() {
        val s = Schedule(workflowId = "w", workflowName = "W", hour = 7, minute = 0, enabled = false)
        assertNull(Schedules.nextFireMs(s, 0, zone))
        assertEquals(listOf(s), Schedules.decode(Schedules.encode(listOf(s))))
        assertEquals(emptyList(), Schedules.decode("not json"))
    }

    @Test
    fun `history keeps newest first and is capped`() {
        var h = emptyList<RunRecord>()
        repeat(RunHistory.MAX_RECORDS + 5) {
            h = RunHistory.add(h, RunRecord(workflowName = "n$it", startedAtMs = it.toLong(), endedAtMs = it + 10L, gestures = 1, cycles = 1, result = RunResult.Completed))
        }
        assertEquals(RunHistory.MAX_RECORDS, h.size)
        assertEquals("n${RunHistory.MAX_RECORDS + 4}", h.first().workflowName)
        assertEquals(h, RunHistory.decode(RunHistory.encode(h)))
        assertEquals(10L * RunHistory.MAX_RECORDS, RunHistory.totals(h).durationMs)
    }
}
