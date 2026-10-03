package io.github.kingofflame.tapgo.core.codec

import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.model.WorkflowEditing
import io.github.kingofflame.tapgo.core.stop.StopCondition
import io.github.kingofflame.tapgo.core.validation.WorkflowValidator
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Versioned JSON format for workflows. Used both for on-device storage of step lists and for
 * user-initiated export/import files.
 *
 * Schema history:
 *  - 1: initial format (tap, double_tap, swipe, long_press, wait, loop; repeat times/until_stopped).
 */
object WorkflowCodec {
    const val FORMAT = "tapgo.workflows"
    const val CURRENT_SCHEMA_VERSION = 1
    const val MAX_IMPORT_BYTES = 512 * 1024
    const val MAX_IMPORT_WORKFLOWS = 100

    private val json = Json {
        classDiscriminator = "type"
        ignoreUnknownKeys = false
        encodeDefaults = true
        prettyPrint = false
    }

    private val exportJson = Json(json) { prettyPrint = true }

    @Serializable
    data class Document(
        val format: String,
        val schemaVersion: Int,
        val exportedAtMs: Long,
        val workflows: List<Workflow>,
    )

    // ---- storage helpers -------------------------------------------------------------------

    fun encodeSteps(steps: List<Step>): String = json.encodeToString(ListSerializer(Step.serializer()), steps)

    fun decodeSteps(text: String, schemaVersion: Int = CURRENT_SCHEMA_VERSION): List<Step> {
        require(schemaVersion in 1..CURRENT_SCHEMA_VERSION) { "Unsupported schema version $schemaVersion" }
        return json.decodeFromString(ListSerializer(Step.serializer()), text)
    }

    /** Whole-workflow JSON, used to survive process death while editing. */
    fun encodeWorkflow(workflow: Workflow): String = json.encodeToString(Workflow.serializer(), workflow)

    fun decodeWorkflowOrNull(text: String): Workflow? = try {
        json.decodeFromString(Workflow.serializer(), text)
    } catch (e: SerializationException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    fun encodeRepeat(repeat: Repeat): String = json.encodeToString(Repeat.serializer(), repeat)

    fun decodeRepeat(text: String): Repeat = json.decodeFromString(Repeat.serializer(), text)

    fun encodeStopRules(rules: List<StopCondition>): String = json.encodeToString(ListSerializer(StopCondition.serializer()), rules)

    /** Unknown or corrupt rules are dropped rather than making the workflow unreadable. */
    fun decodeStopRules(text: String?): List<StopCondition> = try {
        if (text.isNullOrBlank()) emptyList() else json.decodeFromString(ListSerializer(StopCondition.serializer()), text)
    } catch (e: SerializationException) {
        emptyList()
    } catch (e: IllegalArgumentException) {
        emptyList()
    }

    // ---- export / import ---------------------------------------------------------------------

    fun export(workflows: List<Workflow>, nowMs: Long): String = exportJson.encodeToString(
        Document.serializer(),
        Document(FORMAT, CURRENT_SCHEMA_VERSION, nowMs, workflows),
    )

    data class Rejected(val name: String, val reasons: List<String>)

    sealed interface ImportResult {
        /** [accepted] have fresh ids and are never started automatically. */
        data class Success(val accepted: List<Workflow>, val rejected: List<Rejected>) : ImportResult
        data class Failure(val reason: String) : ImportResult
    }

    fun import(text: String, nowMs: Long): ImportResult {
        if (text.toByteArray(Charsets.UTF_8).size > MAX_IMPORT_BYTES) {
            return ImportResult.Failure("The file is too large to be a TapGo workflow export.")
        }
        val root = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (e: SerializationException) {
            null
        } ?: return ImportResult.Failure("The file is not valid TapGo JSON.")

        val format = root["format"]?.jsonPrimitive?.contentOrNull
        if (format != FORMAT) return ImportResult.Failure("This file was not exported by TapGo.")
        val version = root["schemaVersion"]?.jsonPrimitive?.intOrNull
            ?: return ImportResult.Failure("The file has no schema version.")
        if (version > CURRENT_SCHEMA_VERSION) {
            return ImportResult.Failure("This file was made by a newer version of TapGo. Update the app and try again.")
        }
        if (version < 1) return ImportResult.Failure("Unsupported schema version $version.")

        val migrated = migrate(root, fromVersion = version)
        val document = try {
            json.decodeFromJsonElement(Document.serializer(), migrated)
        } catch (e: SerializationException) {
            return ImportResult.Failure("The file contains unknown or malformed values.")
        } catch (e: IllegalArgumentException) {
            return ImportResult.Failure("The file contains unknown or malformed values.")
        }
        if (document.workflows.size > MAX_IMPORT_WORKFLOWS) {
            return ImportResult.Failure("A file can contain at most $MAX_IMPORT_WORKFLOWS workflows.")
        }

        val accepted = mutableListOf<Workflow>()
        val rejected = mutableListOf<Rejected>()
        document.workflows.forEach { workflow ->
            val issues = WorkflowValidator.validate(workflow)
            if (issues.isEmpty()) {
                accepted += WorkflowEditing.cloneWithNewIds(workflow, workflow.name.trim(), nowMs)
            } else {
                rejected += Rejected(workflow.name.take(60), issues.map { it.message }.distinct())
            }
        }
        return ImportResult.Success(accepted, rejected)
    }

    /** Upgrades an older document to the current schema. Version 1 is current, so this is identity. */
    internal fun migrate(root: JsonObject, fromVersion: Int): JsonObject {
        val current = root
        var version = fromVersion
        while (version < CURRENT_SCHEMA_VERSION) {
            // Add `when (version)` branches here when schema 2 is introduced.
            version++
        }
        check(current["schemaVersion"]?.jsonPrimitive?.int != null)
        return current
    }
}

/** Single-chain JSON, used to keep the chain editor's draft across process death. */
object ChainCodec {
    private val json = Json { classDiscriminator = "type"; ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(chain: io.github.kingofflame.tapgo.core.chain.Chain): String =
        json.encodeToString(io.github.kingofflame.tapgo.core.chain.Chain.serializer(), chain)

    fun decodeOrNull(text: String): io.github.kingofflame.tapgo.core.chain.Chain? = try {
        json.decodeFromString(io.github.kingofflame.tapgo.core.chain.Chain.serializer(), text)
    } catch (e: SerializationException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }
}
