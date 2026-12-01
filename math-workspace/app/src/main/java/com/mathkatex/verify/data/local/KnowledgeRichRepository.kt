package com.mathkatex.verify.data.local

import android.content.Context
import com.google.gson.Gson

data class RichSection(
    val title: String = "",
    val paras: List<String> = emptyList(),
    val formula: String = "",
)

data class RichExample(
    val question: String = "",
    val analysis: List<String> = emptyList(),
    val solution: List<String> = emptyList(),
    val stepNotes: List<String> = emptyList(),
    val answer: String = "",
    val key: String = "",
    val variant: String = "",
)

data class RichConnection(
    val id: String = "",
    val reason: String = "",
)

data class RichSelfCheck(
    val q: String = "",
    val a: String = "",
)

data class RichPoint(
    val hook: String = "",
    val intro: List<String> = emptyList(),
    val sections: List<RichSection> = emptyList(),
    val examples: List<RichExample> = emptyList(),
    val pitfalls: List<String> = emptyList(),
    val connections: List<RichConnection> = emptyList(),
    val selfCheck: List<RichSelfCheck> = emptyList(),
)

data class RichContentFile(
    val version: String = "",
    val updated: String = "",
    val points: Map<String, RichPoint> = emptyMap(),
)

/** 精讲层：assets/rich-content.json，按知识点 ID 按需读取，缺失时详情页回落到 formula/note。 */
object KnowledgeRichRepository {
    @Volatile private var loaded = false
    var points: Map<String, RichPoint> = emptyMap()
        private set

    fun init(context: Context): Boolean {
        if (loaded) return true
        synchronized(this) {
            if (loaded) return true
            return try {
                val raw = context.assets.open("rich-content.json").bufferedReader().use { it.readText() }
                val file = Gson().fromJson(raw, RichContentFile::class.java) ?: return false
                points = file.points
                loaded = points.isNotEmpty()
                loaded
            } catch (e: Exception) {
                loaded = false
                false
            }
        }
    }

    fun get(id: String): RichPoint? = points[id]
}
