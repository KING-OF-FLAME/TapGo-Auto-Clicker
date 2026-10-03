package io.github.kingofflame.tapgo.data.history

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.kingofflame.tapgo.core.history.RunHistory
import io.github.kingofflame.tapgo.core.history.RunRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.historyStore: DataStore<Preferences> by preferencesDataStore(name = "tapgo_history")

/** On-device run history. Recorded on every plan; viewing it is a Plus feature. */
class RunHistoryRepository(private val context: Context) {
    private val key = stringPreferencesKey("runs")

    val history: Flow<List<RunRecord>> = context.historyStore.data.map { RunHistory.decode(it[key]) }

    suspend fun add(record: RunRecord) {
        context.historyStore.edit { it[key] = RunHistory.encode(RunHistory.add(RunHistory.decode(it[key]), record)) }
    }

    suspend fun clear() {
        context.historyStore.edit { it.remove(key) }
    }
}
