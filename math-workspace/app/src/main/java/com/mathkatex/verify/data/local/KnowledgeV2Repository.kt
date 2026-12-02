package com.mathkatex.verify.data.local

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

/** v2 知识库单条记录（assets/knowledge-base.json）。 */
data class KnowledgePoint(
    val id: String,
    val name: String,
    val aliases: List<String> = emptyList(),
    val grade: String,
    @SerializedName("grade_order") val gradeOrder: Int,
    val track: String,
    @SerializedName("track_name") val trackName: String,
    val stage: String,
    @SerializedName("stage_name") val stageName: String,
    @SerializedName("stage_order") val stageOrder: Int,
    val domain: String,
    val level: String,
    val kind: String,
    val status: String,
    val prereq: List<String> = emptyList(),
    val next: List<String> = emptyList(),
    val links: List<String> = emptyList(),
    val formula: String,
    val note: String,
    val scenario: List<String> = emptyList(),
    val method: List<String> = emptyList(),
    @SerializedName("applies_to") val appliesTo: List<String> = emptyList(),
    @SerializedName("global_order") val globalOrder: Int,
)

data class KnowledgeBrief(
    val name: String,
    val grade: String,
    val track: String,
    val stage: String,
    val level: String,
    val status: String,
)

data class KnowledgeSearchIndex(
    val total: Int = 0,
    val index: Map<String, List<String>> = emptyMap(),
    @SerializedName("by_id") val byId: Map<String, KnowledgeBrief> = emptyMap(),
    val facets: Map<String, Map<String, List<String>>> = emptyMap(),
)

/**
 * v2 知识库：assets 只读 JSON + 内存索引，不进 Room。
 * 202 条规模，一次载入即可；搜索走 search-index 的倒排，不用 name.contains 硬扫。
 */
object KnowledgeV2Repository {
    private const val KB_ASSET = "knowledge-base.json"
    private const val INDEX_ASSET = "search-index.json"

    @Volatile private var loaded = false

    var points: List<KnowledgePoint> = emptyList()
        private set
    var byId: Map<String, KnowledgePoint> = emptyMap()
        private set
    var searchIndex: KnowledgeSearchIndex = KnowledgeSearchIndex()
        private set

    fun init(context: Context): Boolean {
        if (loaded) return true
        synchronized(this) {
            if (loaded) return true
            return try {
                val gson = Gson()
                val kb = context.assets.open(KB_ASSET).bufferedReader().use { it.readText() }
                val idx = context.assets.open(INDEX_ASSET).bufferedReader().use { it.readText() }
                val list = gson.fromJson(kb, Array<KnowledgePoint>::class.java)?.toList().orEmpty()
                val index = gson.fromJson(idx, KnowledgeSearchIndex::class.java) ?: KnowledgeSearchIndex()
                points = list.sortedBy { it.globalOrder }
                byId = points.associateBy { it.id }
                searchIndex = index
                loaded = points.isNotEmpty()
                loaded
            } catch (e: Exception) {
                loaded = false
                false
            }
        }
    }

    fun get(id: String): KnowledgePoint? = byId[id]

    fun trackPoints(track: String): List<KnowledgePoint> =
        points.filter { it.track == track && it.status != "已删除" }

    fun stagesOf(track: String): List<Pair<String, String>> =
        trackPoints(track)
            .groupBy { it.stage }
            .map { (stage, list) -> stage to (list.firstOrNull()?.stageName ?: stage) }
            .sortedBy { pair -> trackPoints(track).firstOrNull { it.stage == pair.first }?.stageOrder ?: 0 }

    data class KnowledgeSearchHit(val point: KnowledgePoint, val fullTextOnly: Boolean = false)

    data class KnowledgeSearchOutcome(val hits: List<KnowledgeSearchHit>, val fullTextCount: Int)

    private val fullTextCache = mutableMapOf<String, String>()

    private fun normalizeSearchText(value: String?): String =
        (value ?: "").lowercase().replace(Regex("\\s+"), "")

    /** 精讲/公式/备注拼成全文检索文本；只第一次访问时构建。 */
    private fun fullTextOf(point: KnowledgePoint): String = fullTextCache.getOrPut(point.id) {
        val rich = KnowledgeRichRepository.get(point.id)
        buildString {
            append(point.formula).append(' ').append(point.note).append(' ')
            append(point.method.joinToString(" ")).append(' ')
            append(point.scenario.joinToString(" ")).append(' ')
            if (rich != null) {
                append(rich.hook).append(' ')
                rich.intro.forEach { append(it).append(' ') }
                rich.sections.forEach { section ->
                    append(section.title).append(' ')
                    section.paras.forEach { append(it).append(' ') }
                    if (section.formula.isNotBlank()) append(section.formula).append(' ')
                }
                rich.examples.forEach { example ->
                    append(example.question).append(' ')
                    example.analysis.forEach { append(it).append(' ') }
                    example.solution.forEach { append(it).append(' ') }
                    example.stepNotes.forEach { append(it).append(' ') }
                    append(example.answer).append(' ')
                    append(example.key).append(' ')
                    append(example.variant).append(' ')
                }
                rich.pitfalls.forEach { append(it).append(' ') }
                rich.selfCheck.forEach { append(it.q).append(' ').append(it.a).append(' ') }
            }
        }
    }

    private fun matchesFilters(point: KnowledgePoint, grade: String, level: String): Boolean =
        point.status != "已删除" &&
            (grade == "全部" || point.grade == grade) &&
            (level == "全部" || point.level == level)

    /**
     * 普通搜索仍以名称/别名倒排为主；只有主命中太少（<5）时才补全文命中。
     * 全文命中排在主命中之后，UI 用「全文」徽标区分。
     */
    fun searchWithFullText(query: String, grade: String = "全部", level: String = "全部"): KnowledgeSearchOutcome {
        val primary = search(query, grade, level)
        val normalized = normalizeSearchText(query)
        if (normalized.length < 2 || primary.size >= 5) {
            return KnowledgeSearchOutcome(primary.map { KnowledgeSearchHit(it) }, 0)
        }
        val primaryIds = primary.map { it.id }.toSet()
        val extra = points.asSequence()
            .filter { it.id !in primaryIds && matchesFilters(it, grade, level) }
            .filter { fullTextOf(it).contains(normalized) }
            .sortedWith(compareBy({ if (it.status == "必学") 0 else 1 }, { it.globalOrder }))
            .take(20)
            .toList()
        val hits = primary.map { KnowledgeSearchHit(it) } + extra.map { KnowledgeSearchHit(it, fullTextOnly = true) }
        return KnowledgeSearchOutcome(hits, extra.size)
    }

    /** 与原型一致：精确 → 键包含/被包含（防短键噪声）→ 名称兜底。 */
    fun search(query: String, grade: String = "全部", level: String = "全部"): List<KnowledgePoint> {
        val q = query.trim().lowercase().replace(Regex("\\s+"), "")
        if (q.isEmpty()) return emptyList()
        val ids = linkedSetOf<String>()
        searchIndex.index[q]?.let { ids.addAll(it) }
        for ((key, values) in searchIndex.index) {
            if (key.contains(q) || (q.length >= 2 && key.length >= 3 && q.contains(key))) {
                ids.addAll(values)
            }
        }
        points.filter { it.name.lowercase().contains(q) }.forEach { ids.add(it.id) }
        return ids.asSequence()
            .mapNotNull { byId[it] }
            .filter { it.status != "已删除" }
            .filter { grade == "全部" || it.grade == grade }
            .filter { level == "全部" || it.level == level }
            .sortedWith(compareBy({ if (it.status == "必学") 0 else 1 }, { it.globalOrder }))
            .toList()
    }

    fun isReady(point: KnowledgePoint): Boolean {
        return point.prereq.all { pid ->
            val p = byId[pid] ?: return@all true
            if (p.kind == "method" || p.gradeOrder == 0) return@all true
            if (p.gradeOrder < point.gradeOrder) return@all true
            if (p.gradeOrder > point.gradeOrder) return@all false
            if (p.track == point.track) {
                p.stageOrder < point.stageOrder ||
                    (p.stageOrder == point.stageOrder && p.globalOrder < point.globalOrder)
            } else {
                p.globalOrder < point.globalOrder
            }
        }
    }

    /** 前置链去重 + 拓扑序（从根到当前）。 */
    fun prerequisiteChain(id: String): List<KnowledgePoint> {
        val out = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        fun walk(cur: String) {
            if (!seen.add(cur)) return
            byId[cur]?.prereq?.forEach { walk(it) }
            out.add(cur)
        }
        walk(id)
        return out.mapNotNull { byId[it] }.sortedBy { it.globalOrder }
    }
}
