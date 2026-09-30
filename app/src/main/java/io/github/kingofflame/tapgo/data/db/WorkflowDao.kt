package io.github.kingofflame.tapgo.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkflowDao {
    @Query("SELECT * FROM workflows ORDER BY updated_at_ms DESC")
    fun observeAll(): Flow<List<WorkflowEntity>>

    @Query("SELECT * FROM workflows WHERE id = :id")
    suspend fun get(id: String): WorkflowEntity?

    @Query("SELECT * FROM workflows ORDER BY updated_at_ms DESC")
    suspend fun getAll(): List<WorkflowEntity>

    @Query("SELECT COUNT(*) FROM workflows")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM workflows")
    fun observeCount(): Flow<Int>

    @Upsert
    suspend fun upsert(entity: WorkflowEntity)

    @Query("DELETE FROM workflows WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE workflows SET last_run_at_ms = :timeMs WHERE id = :id")
    suspend fun markRun(id: String, timeMs: Long)
}
