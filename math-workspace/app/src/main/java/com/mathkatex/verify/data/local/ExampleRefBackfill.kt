package com.mathkatex.verify.data.local

import com.mathkatex.verify.util.LogFileManager

/**
 * 例题关系回填：旧例题只有单一 knowledgeId，这里补出主知识点关联和题型模型关联。
 * 幂等且可增量：按例题逐条检查，缺哪种补哪种。
 */
object ExampleRefBackfill {
    suspend fun run(exampleDao: ExampleDao, graphDao: KnowledgeGraphDao): Int {
        val modelsByKnowledge = graphDao.allModels().groupBy { it.knowledgeId }
        var count = 0
        exampleDao.getAll().forEach { e ->
            if (e.knowledgeId.isBlank()) return@forEach
            var changed = false
            if (exampleDao.knowledgeRefs(e.id).isEmpty()) {
                exampleDao.insertKnowledgeRefs(
                    listOf(ExampleKnowledgeRefEntity(e.id, e.knowledgeId, isPrimary = true, weight = 1f)),
                )
                changed = true
            }
            if (exampleDao.modelRefs(e.id).isEmpty()) {
                val refs = modelsByKnowledge[e.knowledgeId].orEmpty().map {
                    ExampleModelRefEntity(e.id, it.modelName, it.confidence)
                }
                if (refs.isNotEmpty()) {
                    exampleDao.insertModelRefs(refs)
                    changed = true
                }
            }
            if (changed) count++
        }
        if (count > 0) LogFileManager.log("ExampleRefBackfill", "backfilled $count examples")
        return count
    }
}
