package io.github.kingofflame.tapgo.data.chain

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.kingofflame.tapgo.core.chain.Chain
import io.github.kingofflame.tapgo.core.chain.Chains
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.chainStore: DataStore<Preferences> by preferencesDataStore(name = "tapgo_chains")

/** Saved workflow chains, on the device only. */
class ChainRepository(private val context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    private val key = stringPreferencesKey("chains")

    val chains: Flow<List<Chain>> = context.chainStore.data.map { Chains.decode(it[key]) }

    suspend fun get(id: String): Chain? = chains.first().firstOrNull { it.id == id }

    /** Returns false when the maximum number of chains is reached. */
    suspend fun save(chain: Chain): Boolean {
        var ok = true
        context.chainStore.edit { p ->
            val list = Chains.decode(p[key])
            val existing = list.firstOrNull { it.id == chain.id }
            if (existing == null && list.size >= Chains.MAX_CHAINS) {
                ok = false
                return@edit
            }
            val now = clock()
            val saved = chain.copy(name = chain.name.trim(), createdAtMs = existing?.createdAtMs ?: now, updatedAtMs = now)
            p[key] = Chains.encode(if (existing == null) list + saved else list.map { if (it.id == chain.id) saved else it })
        }
        return ok
    }

    suspend fun delete(id: String) {
        context.chainStore.edit { p -> p[key] = Chains.encode(Chains.decode(p[key]).filterNot { it.id == id }) }
    }
}
