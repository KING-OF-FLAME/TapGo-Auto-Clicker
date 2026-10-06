package io.github.kingofflame.tapgo.schedule

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.kingofflame.tapgo.core.schedule.Schedule
import io.github.kingofflame.tapgo.core.schedule.Schedules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.scheduleStore: DataStore<Preferences> by preferencesDataStore(name = "tapgo_schedules")

/** Saved schedules. Every change re-arms the alarms through [ScheduleAlarms]. */
class ScheduleRepository(private val context: Context) {
    private val key = stringPreferencesKey("schedules")

    val schedules: Flow<List<Schedule>> = context.scheduleStore.data.map { Schedules.decode(it[key]) }

    suspend fun current(): List<Schedule> = schedules.first()

    suspend fun upsert(schedule: Schedule) = update { list ->
        if (list.any { it.id == schedule.id }) list.map { if (it.id == schedule.id) schedule else it } else list + schedule
    }

    suspend fun remove(id: String) = update { list -> list.filterNot { it.id == id } }

    suspend fun setEnabled(id: String, enabled: Boolean) = update { list ->
        list.map { if (it.id == id) it.copy(enabled = enabled) else it }
    }

    /** Drops schedules whose workflow was deleted. */
    suspend fun removeForWorkflow(workflowId: String) = update { list -> list.filterNot { it.workflowId == workflowId } }

    private suspend fun update(transform: (List<Schedule>) -> List<Schedule>) {
        var result = emptyList<Schedule>()
        context.scheduleStore.edit {
            result = transform(Schedules.decode(it[key])).take(Schedules.MAX_SCHEDULES)
            it[key] = Schedules.encode(result)
        }
        ScheduleAlarms.sync(context, result)
    }
}
