package io.github.kingofflame.tapgo.data

import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.codec.WorkflowCodec
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.model.WorkflowEditing
import io.github.kingofflame.tapgo.core.validation.WorkflowValidator
import io.github.kingofflame.tapgo.data.db.WorkflowDao
import io.github.kingofflame.tapgo.data.db.WorkflowEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

sealed interface SaveResult {
    data class Saved(val workflow: Workflow) : SaveResult
    data object LimitReached : SaveResult
    data class Invalid(val reasons: List<String>) : SaveResult
}

class WorkflowRepository(
    private val dao: WorkflowDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val workflows: Flow<List<Workflow>> = dao.observeAll().map { list -> list.mapNotNull(::toModelOrNull) }
    val count: Flow<Int> = dao.observeCount()

    suspend fun get(id: String): Workflow? = dao.get(id)?.let(::toModelOrNull)

    suspend fun getAll(): List<Workflow> = dao.getAll().mapNotNull(::toModelOrNull)

    /** Saves after validation; creating a new workflow respects the free-tier limit. */
    suspend fun save(workflow: Workflow, entitlements: Entitlements): SaveResult {
        val issues = WorkflowValidator.validate(workflow)
        if (issues.isNotEmpty()) return SaveResult.Invalid(issues.map { it.message }.distinct())
        val existing = dao.get(workflow.id)
        if (existing == null && !FeatureGate.canCreateWorkflow(entitlements, dao.count())) {
            return SaveResult.LimitReached
        }
        val now = clock()
        val toSave = workflow.copy(
            name = workflow.name.trim(),
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now,
        )
        dao.upsert(toEntity(toSave, lastRunAtMs = existing?.lastRunAtMs ?: 0))
        return SaveResult.Saved(toSave)
    }

    suspend fun duplicate(id: String, entitlements: Entitlements): SaveResult {
        val original = get(id) ?: return SaveResult.Invalid(listOf("Workflow not found."))
        val copy = WorkflowEditing.cloneWithNewIds(original, WorkflowEditing.copyName(original.name), clock())
        return save(copy, entitlements)
    }

    suspend fun delete(id: String) = dao.delete(id)

    suspend fun markRun(id: String) = dao.markRun(id, clock())

    fun exportJson(workflows: List<Workflow>): String = WorkflowCodec.export(workflows, clock())

    data class ImportSummary(val imported: Int, val skippedForLimit: Int, val rejected: List<WorkflowCodec.Rejected>)

    /** Imported workflows are saved but never started automatically. */
    suspend fun import(text: String, entitlements: Entitlements): Result<ImportSummary> =
        when (val result = WorkflowCodec.import(text, clock())) {
            is WorkflowCodec.ImportResult.Failure -> Result.failure(IllegalArgumentException(result.reason))
            is WorkflowCodec.ImportResult.Success -> {
                var imported = 0
                var skipped = 0
                result.accepted.forEach { wf ->
                    when (save(wf, entitlements)) {
                        is SaveResult.Saved -> imported++
                        SaveResult.LimitReached -> skipped++
                        is SaveResult.Invalid -> skipped++
                    }
                }
                Result.success(ImportSummary(imported, skipped, result.rejected))
            }
        }

    private fun toEntity(workflow: Workflow, lastRunAtMs: Long) = WorkflowEntity(
        id = workflow.id,
        name = workflow.name,
        stepsJson = WorkflowCodec.encodeSteps(workflow.steps),
        repeatJson = WorkflowCodec.encodeRepeat(workflow.repeat),
        cycleDelayMs = workflow.cycleDelayMs,
        schemaVersion = WorkflowCodec.CURRENT_SCHEMA_VERSION,
        createdAtMs = workflow.createdAtMs,
        updatedAtMs = workflow.updatedAtMs,
        lastRunAtMs = lastRunAtMs,
        stopRulesJson = WorkflowCodec.encodeStopRules(workflow.stopRules),
    )

    private fun toModelOrNull(entity: WorkflowEntity): Workflow? = runCatching {
        Workflow(
            id = entity.id,
            name = entity.name,
            steps = WorkflowCodec.decodeSteps(entity.stepsJson, entity.schemaVersion),
            repeat = WorkflowCodec.decodeRepeat(entity.repeatJson),
            cycleDelayMs = entity.cycleDelayMs,
            createdAtMs = entity.createdAtMs,
            updatedAtMs = entity.updatedAtMs,
            stopRules = WorkflowCodec.decodeStopRules(entity.stopRulesJson),
        )
    }.getOrNull()
}
