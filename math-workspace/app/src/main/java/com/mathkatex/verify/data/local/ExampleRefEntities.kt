package com.mathkatex.verify.data.local

import androidx.room.Entity
import androidx.room.Index

/** 例题 ↔ 知识点多对多；isPrimary 标记主知识点，weight 用于综合度计算。 */
@Entity(
    tableName = "example_knowledge_refs",
    primaryKeys = ["exampleId", "knowledgeId"],
    indices = [Index("knowledgeId")],
)
data class ExampleKnowledgeRefEntity(
    val exampleId: String,
    val knowledgeId: String,
    val isPrimary: Boolean = false,
    val weight: Float = 1f,
)

/** 例题 ↔ 题型模型（questionModels）多对多。 */
@Entity(
    tableName = "example_model_refs",
    primaryKeys = ["exampleId", "modelName"],
    indices = [Index("modelName")],
)
data class ExampleModelRefEntity(
    val exampleId: String,
    val modelName: String,
    val confidence: Float = 0.5f,
)
