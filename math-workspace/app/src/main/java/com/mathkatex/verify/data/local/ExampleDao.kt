package com.mathkatex.verify.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ExampleDao {
    @Query("SELECT * FROM examples ORDER BY difficulty, id")
    suspend fun getAll(): List<ExampleEntity>

    @Query("SELECT * FROM examples WHERE knowledgeTitle = :title ORDER BY difficulty, id")
    suspend fun byKnowledge(title: String): List<ExampleEntity>

    @Query("SELECT * FROM examples WHERE knowledgeId = :knowledgeId ORDER BY difficulty, id")
    suspend fun byKnowledgeId(knowledgeId: String): List<ExampleEntity>

    @Query("UPDATE examples SET knowledgeId = :knowledgeId WHERE id = :exampleId")
    suspend fun updateKnowledgeId(exampleId: String, knowledgeId: String)

    @Query("SELECT COUNT(*) FROM examples")
    suspend fun count(): Int

    @Query("SELECT * FROM examples WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<ExampleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ExampleEntity>)

    @Query("SELECT * FROM examples WHERE id = :id")
    suspend fun get(id: String): ExampleEntity?

    @Query("SELECT * FROM examples WHERE question = :question LIMIT 1")
    suspend fun findByQuestion(question: String): ExampleEntity?

    @Query("SELECT * FROM examples WHERE source = :source ORDER BY createdAt DESC, id")
    suspend fun bySource(source: String): List<ExampleEntity>

    @Query("SELECT * FROM examples WHERE parentId = :parentId ORDER BY createdAt DESC, id")
    suspend fun variantsOf(parentId: String): List<ExampleEntity>

    @Query(
        "SELECT e.* FROM examples e INNER JOIN example_knowledge_refs r ON e.id = r.exampleId " +
            "WHERE r.knowledgeId = :knowledgeId ORDER BY e.difficulty, e.id"
    )
    suspend fun byKnowledgeRef(knowledgeId: String): List<ExampleEntity>

    @Query(
        "SELECT e.* FROM examples e INNER JOIN example_model_refs m ON e.id = m.exampleId " +
            "WHERE m.modelName = :modelName ORDER BY e.difficulty, e.id"
    )
    suspend fun byModel(modelName: String): List<ExampleEntity>

    @Query("SELECT * FROM example_knowledge_refs WHERE exampleId = :exampleId")
    suspend fun knowledgeRefs(exampleId: String): List<ExampleKnowledgeRefEntity>

    @Query("SELECT * FROM example_model_refs WHERE exampleId = :exampleId")
    suspend fun modelRefs(exampleId: String): List<ExampleModelRefEntity>

    @Query("SELECT DISTINCT modelName FROM example_model_refs ORDER BY modelName")
    suspend fun allModelNames(): List<String>

    @Query("SELECT COUNT(*) FROM example_knowledge_refs")
    suspend fun knowledgeRefCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKnowledgeRefs(items: List<ExampleKnowledgeRefEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertModelRefs(items: List<ExampleModelRefEntity>)

    @Query("DELETE FROM examples WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM example_knowledge_refs WHERE exampleId = :exampleId")
    suspend fun clearKnowledgeRefs(exampleId: String)

    @Query("DELETE FROM example_model_refs WHERE exampleId = :exampleId")
    suspend fun clearModelRefs(exampleId: String)
}
