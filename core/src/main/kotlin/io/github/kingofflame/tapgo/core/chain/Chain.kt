package io.github.kingofflame.tapgo.core.chain

import io.github.kingofflame.tapgo.core.model.Limits
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.model.newId
import io.github.kingofflame.tapgo.core.stop.StopCondition
import io.github.kingofflame.tapgo.core.stop.StopConditions
import io.github.kingofflame.tapgo.core.validation.WorkflowValidator
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** What a chain does when one of its workflows fails. */
@Serializable
enum class OnFailure {
    @SerialName("stop") StopChain,
    @SerialName("skip") SkipAndContinue,
}

/**
 * One workflow in a chain. [repeatTimes] overrides the workflow's own repeat setting for this
 * chain only; [delayAfterMs] is the pause before the next item.
 */
@Serializable
data class ChainItem(
    val id: String = newId(),
    val workflowId: String,
    val repeatTimes: Int? = null,
    val delayAfterMs: Long = 0,
)

/**
 * Several saved workflows run one after another as a single automation. Chains reference
 * workflows only — never other chains — so a chain can never contain itself or recurse.
 */
@Serializable
data class Chain(
    val id: String = newId(),
    val name: String,
    val items: List<ChainItem>,
    val repeat: Repeat = Repeat.Times(1),
    val onFailure: OnFailure = OnFailure.StopChain,
    val stopRules: List<StopCondition> = emptyList(),
    val createdAtMs: Long = 0,
    val updatedAtMs: Long = 0,
)

object Chains {
    const val MAX_ITEMS = 20
    const val MAX_CHAINS = 50
    const val MAX_ITEM_REPEAT = 10_000

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; classDiscriminator = "type" }
    private val serializer = ListSerializer(Chain.serializer())

    fun encode(list: List<Chain>): String = json.encodeToString(serializer, list)

    fun decode(text: String?): List<Chain> {
        if (text.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString(serializer, text)
        } catch (e: SerializationException) {
            emptyList()
        } catch (e: IllegalArgumentException) {
            emptyList()
        }
    }

    /**
     * Problems that make [chain] impossible to run, given the saved [workflows] by id. Empty when
     * the chain is valid.
     */
    fun validate(chain: Chain, workflows: Map<String, Workflow>): List<String> {
        val issues = mutableListOf<String>()
        val name = chain.name.trim()
        if (name.isEmpty()) issues += "Give the chain a name."
        if (name.length > Limits.MAX_NAME_LENGTH) issues += "Name must be ${Limits.MAX_NAME_LENGTH} characters or fewer."
        if (chain.items.isEmpty()) issues += "Add at least one workflow."
        if (chain.items.size > MAX_ITEMS) issues += "A chain can hold at most $MAX_ITEMS workflows."
        if (chain.items.map { it.id }.toSet().size != chain.items.size) issues += "Chain items must be unique."
        when (val r = chain.repeat) {
            is Repeat.Times -> if (r.count !in Limits.MIN_REPEAT_COUNT..Limits.MAX_REPEAT_COUNT) {
                issues += "Chain repeat must be between ${Limits.MIN_REPEAT_COUNT} and ${Limits.MAX_REPEAT_COUNT}."
            }
            Repeat.UntilStopped -> Unit
        }
        issues += StopConditions.validate(chain.stopRules)
        chain.items.forEachIndexed { i, item ->
            val label = "Item ${i + 1}"
            val wf = workflows[item.workflowId]
            if (wf == null) {
                issues += "$label: its workflow was deleted. Remove it from the chain."
                return@forEachIndexed
            }
            if (item.delayAfterMs !in Limits.MIN_WAIT_MS..Limits.MAX_WAIT_MS) issues += "$label: delay must be 0 ms – 1 hour."
            item.repeatTimes?.let { if (it !in 1..MAX_ITEM_REPEAT) issues += "$label: repeat must be between 1 and $MAX_ITEM_REPEAT." }
            if (item.repeatTimes == null && wf.repeat == Repeat.UntilStopped) {
                issues += "$label: “${wf.name}” repeats until stopped, so the chain would never move on. Give it a repeat count."
            }
            if (WorkflowValidator.validate(wf).isNotEmpty()) issues += "$label: “${wf.name}” has problems. Fix it in the editor first."
        }
        return issues.distinct()
    }

    /** The workflows to run, in order, with each item's repeat override applied. */
    fun resolve(chain: Chain, workflows: Map<String, Workflow>): List<Workflow> = chain.items.mapNotNull { item ->
        val wf = workflows[item.workflowId] ?: return@mapNotNull null
        item.repeatTimes?.let { wf.copy(repeat = Repeat.Times(it)) } ?: wf
    }

    /** Ids of every workflow a chain uses; deleting one of them breaks the chain. */
    fun workflowIds(chain: Chain): Set<String> = chain.items.map { it.workflowId }.toSet()
}
