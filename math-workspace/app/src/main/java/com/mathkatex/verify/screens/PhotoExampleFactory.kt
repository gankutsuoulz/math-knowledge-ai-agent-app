package com.mathkatex.verify.screens

import android.content.Context
import android.graphics.Bitmap
import com.mathkatex.verify.data.local.ExampleEntity
import com.mathkatex.verify.data.local.ExampleRepository
import com.mathkatex.verify.data.local.KnowledgeRepository
import com.mathkatex.verify.util.LogFileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 把拍照结果落成一条例题（幂等：同题干已存在则复用）。 */
object PhotoExampleFactory {

    suspend fun savePhoto(context: Context, bitmap: Bitmap?, id: String): String = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.filesDir, "photo_solves").apply { mkdirs() }
            val f = File(dir, "$id.jpg")
            if (!f.exists()) bitmap?.compress(Bitmap.CompressFormat.JPEG, 85, f.outputStream())
            f.absolutePath
        } catch (e: Exception) {
            LogFileManager.logError("PhotoSolve", "save photo failed: ${e.message}", e)
            ""
        }
    }

    suspend fun ensure(
        id: String,
        knowledge: List<String>,
        question: String,
        check: String,
        steps: List<String>,
        imagePath: String,
        models: List<String> = emptyList(),
    ): ExampleEntity {
        val q = question.takeIf { it.isNotBlank() } ?: "（未识别题目）"
        ExampleRepository.findByQuestion(q)?.let { return it }

        val knowledgeIds = knowledge.mapNotNull { KnowledgeRepository.resolveKnowledgeId(it) }.distinct()
        val example = ExampleEntity(
            id = id,
            knowledgeTitle = knowledge.firstOrNull().orEmpty(),
            grade = "",
            difficulty = 2,
            question = q,
            answer = check,
            solution = steps.joinToString("\n"),
            source = "photo",
            type = "fill",
            options = "[]",
            knowledgeId = knowledgeIds.firstOrNull().orEmpty(),
            imagePath = imagePath,
            reviewStatus = "none",
            createdAt = System.currentTimeMillis(),
        )
        ExampleRepository.add(
            example = example,
            knowledgeIds = knowledgeIds,
            primaryKnowledgeId = knowledgeIds.firstOrNull().orEmpty(),
            modelNames = models,
        )
        return ExampleRepository.findByQuestion(q) ?: example
    }
}
