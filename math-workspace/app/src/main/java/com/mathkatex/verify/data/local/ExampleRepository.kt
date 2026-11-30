package com.mathkatex.verify.data.local

import android.content.Context
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 首次启动/版本更新时把 assets/examples.json 幂等写入；同 id 覆盖。 */
object ExampleImporter {
    suspend fun importSeed(context: Context, dao: ExampleDao): Int = withContext(Dispatchers.IO) {
        val raw = context.assets.open("examples.json").bufferedReader().use { it.readText() }
        val array = JsonParser.parseString(raw).asJsonArray
        val items = array.map { element ->
            val obj = element.asJsonObject
            ExampleEntity(
                id = obj.get("id").asString,
                knowledgeTitle = obj.get("knowledgeTitle").asString,
                grade = obj.get("grade").asString,
                difficulty = obj.get("difficulty").asInt,
                question = obj.get("question").asString,
                answer = obj.get("answer").asString,
                solution = obj.get("solution").asString,
                source = obj.get("source")?.asString ?: "local",
                type = obj.get("type")?.asString ?: "choice",
                options = obj.get("options")?.toString() ?: "[]",
                knowledgeId = obj.get("knowledgeId")?.asString ?: "",
            )
        }
        dao.insertAll(items)
        items.size
    }
}

/** 例题 + 练习记录 + 收藏的轻量仓库。 */
object ExampleRepository {
    private var exampleDao: ExampleDao? = null
    private var practiceDao: PracticeDao? = null

    suspend fun init(context: Context) {
        if (exampleDao != null) return
        val database = AppDatabase.getInstance(context)
        exampleDao = database.exampleDao()
        practiceDao = database.practiceDao()
        ExampleImporter.importSeed(context, exampleDao!!)
        ExampleRefBackfill.run(exampleDao!!, database.knowledgeGraphDao())
    }

    suspend fun getAll(): List<ExampleEntity> = withContext(Dispatchers.IO) {
        exampleDao?.getAll() ?: emptyList()
    }

    suspend fun byKnowledge(title: String): List<ExampleEntity> = withContext(Dispatchers.IO) {
        exampleDao?.byKnowledge(title) ?: emptyList()
    }

    suspend fun byKnowledgeRef(knowledgeId: String): List<ExampleEntity> = withContext(Dispatchers.IO) {
        exampleDao?.byKnowledgeRef(knowledgeId) ?: emptyList()
    }

    suspend fun byModel(modelName: String): List<ExampleEntity> = withContext(Dispatchers.IO) {
        exampleDao?.byModel(modelName) ?: emptyList()
    }

    suspend fun bySource(source: String): List<ExampleEntity> = withContext(Dispatchers.IO) {
        exampleDao?.bySource(source) ?: emptyList()
    }

    suspend fun variantsOf(parentId: String): List<ExampleEntity> = withContext(Dispatchers.IO) {
        exampleDao?.variantsOf(parentId) ?: emptyList()
    }

    suspend fun modelNames(): List<String> = withContext(Dispatchers.IO) {
        exampleDao?.allModelNames() ?: emptyList()
    }

    suspend fun knowledgeRefs(exampleId: String): List<ExampleKnowledgeRefEntity> = withContext(Dispatchers.IO) {
        exampleDao?.knowledgeRefs(exampleId) ?: emptyList()
    }

    suspend fun modelRefs(exampleId: String): List<ExampleModelRefEntity> = withContext(Dispatchers.IO) {
        exampleDao?.modelRefs(exampleId) ?: emptyList()
    }

    suspend fun existsByQuestion(question: String): Boolean = withContext(Dispatchers.IO) {
        exampleDao?.findByQuestion(question) != null
    }

    suspend fun findByQuestion(question: String): ExampleEntity? = withContext(Dispatchers.IO) {
        exampleDao?.findByQuestion(question)
    }

    /** 新增例题并写入多知识点/多题型关系；composite 按关联知识点数量估算。 */
    suspend fun add(
        example: ExampleEntity,
        knowledgeIds: List<String>,
        primaryKnowledgeId: String,
        modelNames: List<String>,
    ): Boolean = withContext(Dispatchers.IO) {
        val dao = exampleDao ?: return@withContext false
        if (dao.findByQuestion(example.question) != null) return@withContext false
        val distinctKnowledge = knowledgeIds.filter { it.isNotBlank() }.distinct()
        dao.insertAll(
            listOf(
                example.copy(
                    knowledgeId = primaryKnowledgeId,
                    composite = maxOf(1, distinctKnowledge.size),
                    createdAt = if (example.createdAt == 0L) System.currentTimeMillis() else example.createdAt,
                ),
            ),
        )
        if (distinctKnowledge.isNotEmpty()) {
            dao.insertKnowledgeRefs(
                distinctKnowledge.map {
                    ExampleKnowledgeRefEntity(example.id, it, isPrimary = it == primaryKnowledgeId)
                },
            )
        }
        if (modelNames.isNotEmpty()) {
            dao.insertModelRefs(modelNames.distinct().map { ExampleModelRefEntity(example.id, it) })
        }
        true
    }

    suspend fun wrongExamples(): List<ExampleEntity> = withContext(Dispatchers.IO) {
        val ids = practiceDao?.wrongExampleIds() ?: emptyList()
        if (ids.isEmpty()) emptyList() else exampleDao?.getByIds(ids) ?: emptyList()
    }

    suspend fun favoriteExamples(): List<ExampleEntity> = withContext(Dispatchers.IO) {
        val ids = practiceDao?.favoriteIds() ?: emptyList()
        if (ids.isEmpty()) emptyList() else exampleDao?.getByIds(ids) ?: emptyList()
    }

    suspend fun favoriteIds(): Set<String> = withContext(Dispatchers.IO) {
        practiceDao?.favoriteIds()?.toSet() ?: emptySet()
    }

    suspend fun toggleFavorite(exampleId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        if (favorite) practiceDao?.addFavorite(FavoriteEntity(exampleId, System.currentTimeMillis()))
        else practiceDao?.removeFavorite(exampleId)
    }

    suspend fun record(exampleId: String, correct: Boolean, userAnswer: String, knowledgeId: String = "") =
        withContext(Dispatchers.IO) {
            practiceDao?.insertRecord(
                PracticeRecordEntity(
                    exampleId = exampleId,
                    correct = correct,
                    userAnswer = userAnswer,
                    createdAt = System.currentTimeMillis(),
                    knowledgeId = knowledgeId,
                ),
            )
        }

    suspend fun stats(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val total = practiceDao?.totalCount() ?: 0
        val correct = practiceDao?.correctCount() ?: 0
        total to correct
    }
}
