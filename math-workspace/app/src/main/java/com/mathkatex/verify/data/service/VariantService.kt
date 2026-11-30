package com.mathkatex.verify.data.service

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.mathkatex.verify.data.SettingsManager
import com.mathkatex.verify.data.local.ExampleEntity
import com.mathkatex.verify.data.local.ExampleRepository
import com.mathkatex.verify.data.local.KnowledgeRepository
import com.mathkatex.verify.util.LogFileManager
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.util.UUID

/**
 * 举一反三：生成变式 → 另一个模型独立审查 → 通过后自动入库。
 * 只有一个模型时，生成与审查仍走两次独立调用（全新上下文 + 不同提示词/温度）。
 */
object VariantService {
    data class Cfg(val baseUrl: String, val apiKey: String, val model: String)

    data class Draft(
        val question: String,
        val answer: String,
        val solution: String,
        val knowledge: List<String>,
        val models: List<String>,
        val difficulty: Int,
    )

    data class Review(val passed: Boolean, val issues: List<String>)

    data class Outcome(val example: ExampleEntity, val genModel: String, val reviewModel: String, val rounds: Int)

    private data class DraftDto(
        val question: String? = null,
        val answer: String? = null,
        val solution: String? = null,
        val knowledge: List<String>? = null,
        val model: List<String>? = null,
        val difficulty: Int? = null,
    )

    private data class ReviewDto(val pass: Boolean = false, val issues: List<String>? = null)

    private val llm = LLMService()

    private fun primaryCfg() = Cfg(SettingsManager.primaryBaseUrl, SettingsManager.primaryApiKey, SettingsManager.primaryModel)
    private fun complexCfg() = Cfg(SettingsManager.complexBaseUrl, SettingsManager.complexApiKey, SettingsManager.complexModel)

    /** 生成用复杂模型（没配就用主力）；审查用另一个模型。 */
    fun configs(): Pair<Cfg, Cfg> {
        val primary = primaryCfg()
        val complexConfigured = SettingsManager.complexApiKey.isNotBlank()
        return if (complexConfigured) complexCfg() to primary else primary to primary
    }

    fun isConfigured(): Boolean = SettingsManager.primaryApiKey.isNotBlank()

    suspend fun generateAndReview(
        parent: ExampleEntity,
        onProgress: (String) -> Unit = {},
    ): Result<Outcome> = withContext(Dispatchers.IO) {
        val (gen, rev) = configs()
        if (gen.apiKey.isBlank()) return@withContext Result.failure(Exception("请先在设置里配置模型"))

        var feedback = ""
        repeat(3) { round ->
            onProgress(if (round == 0) "生成变式题…" else "第 ${round + 1} 轮重试…")
            val genPrompt = buildGenPrompt(parent, feedback)
            val generated = llm.chatWithConfig(
                gen.baseUrl, gen.apiKey, gen.model,
                "你是初中数学命题老师，只输出 JSON。", genPrompt, temperature = 0.8,
            )
            val draft = generated.getOrNull()?.let(::parseDraft)
            if (draft == null) {
                LogFileManager.log("Variant", "gen parse failed round=${round + 1}")
                feedback = "上次输出不是合法 JSON，请严格按格式输出"
                return@repeat
            }

            onProgress("审查中…")
            val reviewPrompt = buildReviewPrompt(parent, draft)
            val reviewed = llm.chatWithConfig(
                rev.baseUrl, rev.apiKey, rev.model,
                "你是严格的数学审题老师，独立解题后再判断，只输出 JSON。",
                reviewPrompt, temperature = 0.1,
            )
            val review = reviewed.getOrNull()?.let(::parseReview)
            if (review == null) {
                LogFileManager.log("Variant", "review parse failed round=${round + 1}")
                feedback = "审查结果无法解析，请重新出题"
                return@repeat
            }
            if (!review.passed) {
                LogFileManager.log("Variant", "rejected round=${round + 1}: ${review.issues.joinToString("；")}")
                feedback = review.issues.joinToString("；").ifBlank { "质量不达标，请换一种问法" }
                return@repeat
            }

            val example = buildExample(parent, draft, gen.model, rev.model, round + 1)
            val knowledgeIds = draft.knowledge.mapNotNull { KnowledgeRepository.resolveKnowledgeId(it) }
                .ifEmpty { listOfNotNull(parent.knowledgeId.takeIf { it.isNotBlank() }) }
            val ok = ExampleRepository.add(
                example = example,
                knowledgeIds = knowledgeIds,
                primaryKnowledgeId = knowledgeIds.firstOrNull() ?: parent.knowledgeId,
                modelNames = draft.models,
            )
            if (!ok) return@withContext Result.failure(Exception("题目已存在，未重复入库"))
            LogFileManager.log("Variant", "published ${example.id} round=${round + 1}")
            return@withContext Result.success(Outcome(example, gen.model, rev.model, round + 1))
        }
        Result.failure(Exception("3 轮审查仍未通过，已放弃"))
    }

    private fun buildGenPrompt(parent: ExampleEntity, feedback: String): String = buildString {
        append("基于下面这道题，生成 1 道同知识点、同题型的变式题，难度相近，不要只改数字。\n")
        append("原题：").append(parent.question).append("\n")
        append("知识点：").append(parent.knowledgeTitle).append("\n")
        if (feedback.isNotBlank()) append("上一版的问题（必须避免）：").append(feedback).append("\n")
        append("只输出 JSON：")
        append("""{"question":"题干","answer":"最终答案","solution":"完整解析","knowledge":["知识点"],"model":["题型"],"difficulty":2}""")
    }

    private fun buildReviewPrompt(parent: ExampleEntity, draft: Draft): String = buildString {
        append("先独立解一遍「待审题」，再检查：可解、答案正确、表述无歧义、与原题同知识点同难度、不是简单改数字。\n")
        append("原题：").append(parent.question).append("\n")
        append("待审题：").append(draft.question).append("\n")
        append("声称答案：").append(draft.answer).append("\n")
        append("声称解析：").append(draft.solution).append("\n")
        append("只输出 JSON：")
        append("""{"pass":true,"issues":["问题"]}""")
    }

    private fun parseDraft(raw: String): Draft? {
        return try {
        val json = extractJson(raw) ?: return null
        val dto = Gson().fromJson(json, DraftDto::class.java)
        val q = dto.question?.takeIf { it.isNotBlank() } ?: return null
        val a = dto.answer?.takeIf { it.isNotBlank() } ?: return null
        Draft(
            question = q,
            answer = a,
            solution = dto.solution.orEmpty(),
            knowledge = dto.knowledge.orEmpty(),
            models = dto.model.orEmpty(),
            difficulty = dto.difficulty ?: 2,
        )
    } catch (e: Exception) {
        null
    }
    }

    private fun parseReview(raw: String): Review? {
        return try {
            val json = extractJson(raw) ?: return null
            val dto = Gson().fromJson(json, ReviewDto::class.java)
            Review(dto.pass, dto.issues.orEmpty())
        } catch (e: Exception) {
            null
        }
    }

    private fun extractJson(raw: String): String? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return raw.substring(start, end + 1)
    }

    private fun buildExample(
        parent: ExampleEntity,
        draft: Draft,
        genModel: String,
        reviewModel: String,
        rounds: Int,
    ): ExampleEntity = ExampleEntity(
        id = "VAR_" + System.currentTimeMillis() + "_" + UUID.randomUUID().toString().take(4),
        knowledgeTitle = parent.knowledgeTitle,
        grade = parent.grade,
        difficulty = draft.difficulty.coerceIn(1, 3),
        question = draft.question,
        answer = draft.answer,
        solution = draft.solution,
        source = "variant",
        type = "fill",
        options = "[]",
        knowledgeId = parent.knowledgeId,
        parentId = parent.id,
        reviewStatus = "passed",
        genModel = genModel,
        reviewModel = reviewModel,
        reviewRounds = rounds,
        createdAt = System.currentTimeMillis(),
    )
}
