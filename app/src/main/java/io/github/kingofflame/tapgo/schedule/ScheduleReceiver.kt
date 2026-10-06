package io.github.kingofflame.tapgo.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.kingofflame.tapgo.TapGoApplication
import kotlinx.coroutines.launch

/** Fires scheduled runs and re-arms alarms after reboot, app update or a clock change. */
class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as TapGoApplication).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                when (intent.action) {
                    ScheduleAlarms.ACTION_FIRE ->
                        intent.getStringExtra(ScheduleAlarms.EXTRA_ID)?.let { container.runScheduled(it) }
                    else -> ScheduleAlarms.sync(context, container.schedules.current())
                }
            } finally {
                pending.finish()
            }
        }
    }
}
