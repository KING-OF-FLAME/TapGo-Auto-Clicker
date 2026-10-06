package io.github.kingofflame.tapgo.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One saved workflow. Steps are stored as versioned JSON produced by WorkflowCodec so the
 * step model can evolve without table migrations; [schemaVersion] records which format was used.
 */
@Entity(tableName = "workflows")
data class WorkflowEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "steps_json") val stepsJson: String,
    @ColumnInfo(name = "repeat_json") val repeatJson: String,
    @ColumnInfo(name = "cycle_delay_ms") val cycleDelayMs: Long,
    @ColumnInfo(name = "schema_version") val schemaVersion: Int,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "last_run_at_ms", defaultValue = "0") val lastRunAtMs: Long = 0,
    /** "Run until" rules as JSON (added in database version 2). */
    @ColumnInfo(name = "stop_rules_json", defaultValue = "'[]'") val stopRulesJson: String = "[]",
)
