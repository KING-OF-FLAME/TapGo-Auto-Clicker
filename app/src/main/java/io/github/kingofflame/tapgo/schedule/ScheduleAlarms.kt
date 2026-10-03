package io.github.kingofflame.tapgo.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.kingofflame.tapgo.core.schedule.Schedule
import io.github.kingofflame.tapgo.core.schedule.Schedules
import java.time.ZoneId

/**
 * Arms one alarm per enabled schedule. Uses exact alarms when the user allowed them ("Alarms &
 * reminders"), otherwise Android may run the schedule a few minutes late.
 */
object ScheduleAlarms {
    const val ACTION_FIRE = "io.github.kingofflame.tapgo.action.SCHEDULE_FIRE"
    const val EXTRA_ID = "schedule_id"

    fun canUseExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    /** Re-arms [schedules] and cancels alarms for any that are disabled. */
    fun sync(context: Context, schedules: List<Schedule>, nowMs: Long = System.currentTimeMillis()) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val known = prefs(context).getStringSet(KEY_ARMED, emptySet()).orEmpty()
        // Cancel alarms of schedules that no longer exist.
        (known - schedules.map { it.id }.toSet()).forEach { am.cancel(pending(context, it)) }
        schedules.forEach { schedule ->
            val at = Schedules.nextFireMs(schedule, nowMs, ZoneId.systemDefault())
            val intent = pending(context, schedule.id)
            if (at == null) {
                am.cancel(intent)
            } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
                try {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
                } catch (e: SecurityException) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
                }
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            }
        }
        prefs(context).edit().putStringSet(KEY_ARMED, schedules.map { it.id }.toSet()).apply()
    }

    private fun pending(context: Context, id: String): PendingIntent {
        val intent = Intent(context, ScheduleReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            context,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun prefs(context: Context) = context.getSharedPreferences("tapgo_schedule_alarms", Context.MODE_PRIVATE)

    private const val KEY_ARMED = "armed_ids"
}
