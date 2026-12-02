package com.mathkatex.verify.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mathkatex.verify.data.local.KnowledgePoint
import com.mathkatex.verify.data.local.KnowledgeRichRepository
import com.mathkatex.verify.data.local.KnowledgeV2Repository
import com.mathkatex.verify.ui.theme.AppColors
import com.mathkatex.verify.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface KV2View {
    object Home : KV2View
    data class Detail(val id: String) : KV2View
    data class Chain(val id: String) : KV2View
    data class Path(val track: String) : KV2View
    data class Rich(val id: String) : KV2View
}

private val GRADES = listOf("全部", "五年级", "六年级", "初一", "初二", "初三", "高一", "高二", "高三", "全程")
private val LEVELS = listOf("全部", "L1", "L2", "L3", "L4")
private val TRACK_NAMES = mapOf("A" to "数与式", "B" to "图形与空间", "C" to "数据与随机", "D" to "思想方法")
private val TRACK_SUBS = mapOf(
    "A" to "从数感到变化率",
    "B" to "从直观度量到向量化",
    "C" to "从数据描述到统计推断",
    "D" to "贯穿全程的元层",
)

@Composable
fun KnowledgeV2Screen() {
    val context = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        ready = withContext(Dispatchers.IO) {
            val ok = KnowledgeV2Repository.init(context)
            KnowledgeRichRepository.init(context)
            ok
        }
        failed = !ready
    }
    when {
        failed -> Box(Modifier.fillMaxSize().background(LocalAppColors.current.background), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("知识库没有加载出来", color = LocalAppColors.current.text2)
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = {
                    ready = KnowledgeV2Repository.init(context)
                    failed = !ready
                }) { Text("重试") }
            }
        }
        !ready -> Box(Modifier.fillMaxSize().background(LocalAppColors.current.background), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = LocalAppColors.current.primary)
        }
        else -> KnowledgeV2Content()
    }
}

@Composable
private fun KnowledgeV2Content() {
    val colors = LocalAppColors.current
    var view by remember { mutableStateOf<KV2View>(KV2View.Home) }
    val backStack = remember { mutableStateListOf<KV2View>() }
    var query by remember { mutableStateOf("") }
    var grade by remember { mutableStateOf("全部") }
    var level by remember { mutableStateOf("全部") }

    // 每个列表单独保存滚动位置，返回上级时精确回到点击的那一条。
    val homeListState = rememberLazyListState()
    val pathStates = remember { mutableMapOf<String, LazyListState>() }
    val chainStates = remember { mutableMapOf<String, LazyListState>() }
    val detailStates = remember { mutableMapOf<String, ScrollState>() }
    val stageExpanded = remember { mutableStateMapOf<String, Boolean>() }
    val electiveExpanded = remember { mutableStateMapOf<String, Boolean>() }
    val richScroll = remember { mutableMapOf<String, Int>() }

    fun navigate(next: KV2View) {
        backStack.add(view)
        view = next
    }

    fun goBack(): Boolean {
        if (backStack.isEmpty()) return false
        view = backStack.removeAt(backStack.lastIndex)
        return true
    }

    BackHandler(enabled = backStack.isNotEmpty()) { goBack() }

    when (val v = view) {
        is KV2View.Home -> KnowledgeHome(
            colors = colors,
            query = query,
            onQuery = { query = it },
            grade = grade,
            onGrade = { grade = it },
            level = level,
            onLevel = { level = it },
            listState = homeListState,
            onDetail = { navigate(KV2View.Detail(it)) },
            onPath = { navigate(KV2View.Path(it)) },
        )
        is KV2View.Detail -> KnowledgeDetail(
            colors = colors,
            id = v.id,
            scrollState = detailStates.getOrPut(v.id) { ScrollState(0) },
            onBack = { goBack() },
            onChain = { navigate(KV2View.Chain(it)) },
            onRich = { navigate(KV2View.Rich(v.id)) },
            onPath = { track -> navigate(KV2View.Path(track)) },
            onDetail = { navigate(KV2View.Detail(it)) },
        )
        is KV2View.Chain -> KnowledgeChain(
            colors = colors,
            id = v.id,
            listState = chainStates.getOrPut(v.id) { LazyListState() },
            onBack = { goBack() },
            onDetail = { navigate(KV2View.Detail(it)) },
        )
        is KV2View.Rich -> KnowledgeRichScreen(
            id = v.id,
            onBack = { goBack() },
            onOpenPoint = { target -> if (KnowledgeV2Repository.get(target) != null) navigate(KV2View.Detail(target)) },
            initialScrollY = richScroll[v.id] ?: 0,
            onScrollY = { richScroll[v.id] = it },
        )
        is KV2View.Path -> KnowledgePath(
            colors = colors,
            track = v.track,
            listState = pathStates.getOrPut(v.track) { LazyListState() },
            stageExpanded = stageExpanded,
            electiveExpanded = electiveExpanded,
            onBack = { goBack() },
            onTrack = { view = KV2View.Path(it) },
            onDetail = { navigate(KV2View.Detail(it)) },
        )
    }
}

@Composable
private fun KnowledgeHome(
    colors: AppColors,
    query: String,
    onQuery: (String) -> Unit,
    grade: String,
    onGrade: (String) -> Unit,
    level: String,
    onLevel: (String) -> Unit,
    listState: LazyListState,
    onDetail: (String) -> Unit,
    onPath: (String) -> Unit,
) {
    val all = KnowledgeV2Repository.points
    val filtering = query.isNotBlank() || grade != "全部" || level != "全部"
    val results: List<KnowledgeV2Repository.KnowledgeSearchHit> = remember(query, grade, level) {
        when {
            query.isNotBlank() -> KnowledgeV2Repository.searchWithFullText(query, grade, level).hits
            filtering -> all.filter { it.status != "已删除" }
                .filter { grade == "全部" || it.grade == grade }
                .filter { level == "全部" || it.level == level }
                .sortedBy { it.globalOrder }
                .map { KnowledgeV2Repository.KnowledgeSearchHit(it) }
            else -> emptyList()
        }
    }
    val fullTextCount = results.count { it.fullTextOnly }
    val primaryCount = results.size - fullTextCount

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background).statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        state = listState,
    ) {
        item {
            Column {
                Text("知识库 v2", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                Spacer(Modifier.height(8.dp))
                Text("先查清楚，\n再往下学。", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = colors.text, lineHeight = 31.sp)
                Spacer(Modifier.height(5.dp))
                Text("${all.size} 个原子知识点 · 4 条渐进主线 · 每条都能追前置", fontSize = 11.5.sp, color = colors.text3)
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                placeholder = { Text("搜知识点、公式、俗称，如 韦达定理", fontSize = 13.sp, color = colors.text3) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.text3) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "清空", tint = colors.text3)
                        }
                    }
                },
            )
        }
        item { FilterRow(colors, "年级", GRADES, grade, onGrade) }
        item { FilterRow(colors, "认知层级", LEVELS, level, onLevel) }

        if (filtering) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            query.isBlank() -> "筛选结果"
                            primaryCount == 0 && fullTextCount > 0 -> "全文命中"
                            else -> "搜索结果"
                        },
                        fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.text,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (fullTextCount > 0) "${results.size} 条 · 全文 $fullTextCount" else "${results.size} 条",
                        fontSize = 11.5.sp, color = colors.text3,
                    )
                }
            }
            if (results.isEmpty()) {
                item { EmptyCard(colors, "未找到相关知识点", "换个说法试试，比如「根与系数关系」「抛物线顶点」。") }
            } else {
                items(results.take(80), key = { it.point.id }) { hit ->
                    KnowledgeRow(colors, hit.point, hit.fullTextOnly, onDetail)
                }
                if (results.size > 80) {
                    item { Text("仅展示前 80 条，继续加筛选条件缩小范围。", fontSize = 11.5.sp, color = colors.text3) }
                }
            }
        } else {
            item { SectionTitle(colors, "按主线浏览", "4 条 · 25 阶段") }
            items(listOf("A", "B", "C", "D")) { track ->
                TrackCard(colors, track, onPath)
            }
            item {
                Surface(color = colors.surface, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, colors.line)) {
                    Column(Modifier.padding(15.dp)) {
                        Text("怎么用", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.text)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "直接搜“韦达定理”“根与系数关系”都能命中同一条；点进卡片可追前置链。路径页按主线 → 阶段走，前置只做提示、不做强制解锁。",
                            fontSize = 12.sp, color = colors.text2, lineHeight = 19.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterRow(colors: AppColors, label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column {
        Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.text3)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            options.forEach { option ->
                val active = option == selected
                Surface(
                    modifier = Modifier.clickable { onSelect(option) },
                    color = if (active) colors.primary else colors.surface,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, if (active) colors.primary else colors.line),
                ) {
                    Text(
                        option,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) Color.White else colors.text2,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(colors: AppColors, title: String, trailing: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.text)
        Spacer(Modifier.weight(1f))
        Text(trailing, fontSize = 11.5.sp, color = colors.text3)
    }
}

@Composable
private fun TrackCard(colors: AppColors, track: String, onPath: (String) -> Unit) {
    val count = KnowledgeV2Repository.trackPoints(track).size
    val stages = KnowledgeV2Repository.stagesOf(track).size
    val tint = when (track) {
        "B" -> Color(0xFF0D9488)
        "C" -> Color(0xFF7C3AED)
        "D" -> Color(0xFFEA580C)
        else -> colors.primary
    }
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onPath(track) },
        color = colors.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, colors.line),
        shadowElevation = 1.dp,
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(42.dp).background(tint, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) { Text(track, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(TRACK_NAMES[track].orEmpty(), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.text)
                Spacer(Modifier.height(3.dp))
                Text("${TRACK_SUBS[track].orEmpty()} · $count 个 · $stages 阶段", fontSize = 11.sp, color = colors.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.text3)
        }
    }
}

@Composable
private fun KnowledgeRow(colors: AppColors, point: KnowledgePoint, fullTextOnly: Boolean = false, onDetail: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onDetail(point.id) },
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.line),
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(point.id, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = colors.text3)
                    Spacer(Modifier.width(5.dp))
                    Text(point.name, modifier = Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.text, lineHeight = 20.sp)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.text3, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Pill(point.grade, colors.primary, colors.primarySoft)
                Pill(point.level, Color(0xFF6D28D9), Color(0xFFF5F3FF))
                if (fullTextOnly) Pill("全文", colors.success, colors.successSoft)
                if (point.status != "必学") Pill(point.status, colors.warning, colors.warningSoft)
            }
            Spacer(Modifier.height(6.dp))
            Text(notePreview(point.note), fontSize = 11.5.sp, color = colors.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun KnowledgeDetail(
    colors: AppColors,
    id: String,
    scrollState: ScrollState,
    onBack: () -> Unit,
    onChain: (String) -> Unit,
    onRich: () -> Unit,
    onPath: (String) -> Unit,
    onDetail: (String) -> Unit,
) {
    val point = KnowledgeV2Repository.get(id) ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("知识点不存在", color = colors.text3) }
        return
    }
    Column(
        Modifier.fillMaxSize().background(colors.background).statusBarsPadding().verticalScroll(scrollState)
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = colors.text2)
            }
            Column(Modifier.weight(1f).padding(top = 4.dp)) {
                Text("${point.trackName} · ${point.stageName}", fontSize = 11.sp, color = colors.text3, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(point.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.text, lineHeight = 27.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(point.grade, colors.primary, colors.primarySoft)
            Pill(point.level, Color(0xFF6D28D9), Color(0xFFF5F3FF))
            if (point.status != "必学") Pill(point.status, colors.warning, colors.warningSoft)
        }
        Spacer(Modifier.height(12.dp))
        InfoCard(colors, "公式") {
            MarkdownWebView(
                markdown = point.formula,
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp, max = 300.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        InfoCard(colors, "成立条件 / 易错点") {
            MarkdownWebView(
                markdown = point.note,
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp, max = 700.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetaBox(colors, point.grade, "年级", Modifier.weight(1f))
            MetaBox(colors, point.level, "认知层级", Modifier.weight(1f))
            MetaBox(colors, point.stage, "阶段", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { onChain(point.id) },
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("学它之前要会什么", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(8.dp))
        if (KnowledgeRichRepository.get(point.id) != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRich,
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("看精讲", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onPath(point.track) },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("看路径", fontSize = 12.5.sp, color = colors.text2) }
            }
        } else {
            OutlinedButton(
                onClick = { onPath(point.track) },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text("在渐进路径中查看", fontSize = 12.5.sp, color = colors.text2) }
        }

        ChipSection(colors, "直接前置", point.prereq, onDetail, "这是起点，没有前置知识点。")
        ChipSection(colors, "学完能学什么", point.next, onDetail, "暂无后继条目。")
        if (point.links.isNotEmpty()) ChipSection(colors, "相关", point.links, onDetail, "")

        Spacer(Modifier.height(12.dp))
        Surface(color = colors.surface2, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colors.line)) {
            Text(
                "收藏 / 加入题库：等知识点与题目的关联方案确定后再开放；本页先只做「查」和「溯」。",
                modifier = Modifier.padding(12.dp), fontSize = 11.sp, color = colors.text3, lineHeight = 17.sp,
            )
        }
    }
}

@Composable
private fun InfoCard(colors: AppColors, label: String, content: @Composable () -> Unit) {
    Surface(color = colors.surface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, colors.line), shadowElevation = 1.dp) {
        Column(Modifier.padding(14.dp)) {
            Text(label.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.text3)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun MetaBox(colors: AppColors, value: String, label: String, modifier: Modifier) {
    Surface(modifier = modifier, color = colors.surface, shape = RoundedCornerShape(13.dp), border = BorderStroke(1.dp, colors.line)) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.text)
            Spacer(Modifier.height(2.dp))
            Text(label, fontSize = 10.sp, color = colors.text3)
        }
    }
}

@Composable
private fun ChipSection(colors: AppColors, title: String, ids: List<String>, onDetail: (String) -> Unit, emptyText: String) {
    Column(Modifier.padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.text)
            Spacer(Modifier.width(6.dp))
            Text("${ids.size}", fontSize = 11.sp, color = colors.text3)
        }
        Spacer(Modifier.height(7.dp))
        if (ids.isEmpty()) {
            Text(emptyText, fontSize = 11.5.sp, color = colors.text3)
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                ids.forEach { pid ->
                    val p = KnowledgeV2Repository.get(pid)
                    if (p != null) {
                        Surface(
                            modifier = Modifier.clickable { onDetail(pid) },
                            color = colors.surface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.line),
                        ) {
                            Row(Modifier.padding(horizontal = 9.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(pid, fontSize = 9.5.sp, color = colors.text3)
                                Spacer(Modifier.width(4.dp))
                                Text(p.name, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = colors.text2, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KnowledgeChain(colors: AppColors, id: String, listState: LazyListState, onBack: () -> Unit, onDetail: (String) -> Unit) {
    val root = KnowledgeV2Repository.get(id)
    val rows = remember(id) { chainRows(id) }
    val order = remember(id) { KnowledgeV2Repository.prerequisiteChain(id) }
    var showOrder by remember(id) { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize().background(colors.background).statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        state = listState,
    ) {
        item {
            Row(verticalAlignment = Alignment.Top) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = colors.text2) }
                Column(Modifier.weight(1f).padding(top = 4.dp)) {
                    Text("前置链", fontSize = 11.sp, color = colors.text3, fontWeight = FontWeight.SemiBold)
                    Text("学它之前要会什么", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.text)
                    Text(root?.name.orEmpty(), fontSize = 12.sp, color = colors.text3, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${maxOf(0, order.size - 1)}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                Spacer(Modifier.width(7.dp))
                Text("个前置知识点，从最基础的根节点往上走", fontSize = 12.sp, color = colors.text2)
            }
        }
        item {
            OutlinedButton(onClick = { showOrder = !showOrder }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                Text(if (showOrder) "收起从头学清单" else "生成「从头开始学」清单", fontSize = 12.sp, color = colors.text2)
            }
        }
        if (showOrder) {
            item {
                Surface(color = colors.surface, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, colors.line)) {
                    Column(Modifier.padding(12.dp)) {
                        order.forEachIndexed { index, p ->
                            Row(Modifier.padding(vertical = 4.dp)) {
                                Text("${index + 1}", modifier = Modifier.width(22.dp), fontSize = 10.sp, color = colors.text3, fontWeight = FontWeight.Bold)
                                Column {
                                    Text(p.name, fontSize = 12.sp, color = colors.text2, fontWeight = FontWeight.SemiBold)
                                    Text("${p.grade} · ${p.level}", fontSize = 10.sp, color = colors.text3)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (rows.isEmpty()) {
            item { EmptyCard(colors, "没有前置", "这条链从这里开始。") }
        } else {
            items(rows.size) { index ->
                val row = rows[index]
                ChainRowView(colors, row, onDetail)
            }
        }
        item {
            Text("同一 ID 只出现一次；重复依赖会标「已在路径中」，不重复展开。前置只做学习提示，不是强制关卡。", fontSize = 11.sp, color = colors.text3, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

private data class ChainRow(val point: KnowledgePoint, val depth: Int, val seen: Boolean)

private fun chainRows(rootId: String): List<ChainRow> {
    val out = mutableListOf<ChainRow>()
    val seen = mutableSetOf(rootId)
    fun walk(id: String, depth: Int) {
        val p = KnowledgeV2Repository.get(id) ?: return
        if (!seen.add(id)) {
            out.add(ChainRow(p, depth, true))
            return
        }
        out.add(ChainRow(p, depth, false))
        p.prereq.sortedBy { KnowledgeV2Repository.get(it)?.globalOrder ?: 9999 }.forEach { walk(it, depth + 1) }
    }
    KnowledgeV2Repository.get(rootId)?.prereq
        ?.sortedBy { KnowledgeV2Repository.get(it)?.globalOrder ?: 9999 }
        ?.forEach { walk(it, 0) }
    return out
}

@Composable
private fun ChainRowView(colors: AppColors, row: ChainRow, onDetail: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = (row.depth * 12).dp).clickable { onDetail(row.point.id) },
        color = colors.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.line),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(22.dp).background(if (row.seen) colors.surface2 else colors.primarySoft, RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center,
            ) { Text(if (row.seen) "·" else "${row.depth + 1}", fontSize = 9.5.sp, fontWeight = FontWeight.Black, color = colors.primary) }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(row.point.name, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${row.point.grade} · ${row.point.level}${if (row.point.prereq.isEmpty()) " · 起点" else " · 前置 ${row.point.prereq.size}"}", fontSize = 10.sp, color = colors.text3)
            }
            if (row.seen) Text("已在路径中", fontSize = 9.5.sp, color = colors.text3)
        }
    }
}

@Composable
private fun KnowledgePath(
    colors: AppColors,
    track: String,
    listState: LazyListState,
    stageExpanded: MutableMap<String, Boolean>,
    electiveExpanded: MutableMap<String, Boolean>,
    onBack: () -> Unit,
    onTrack: (String) -> Unit,
    onDetail: (String) -> Unit,
) {
    val points = KnowledgeV2Repository.trackPoints(track)
    val stages = remember(track) { KnowledgeV2Repository.stagesOf(track) }
    LazyColumn(
        Modifier.fillMaxSize().background(colors.background).statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        state = listState,
    ) {
        item {
            Row(verticalAlignment = Alignment.Top) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = colors.text2) }
                Column(Modifier.weight(1f).padding(top = 4.dp)) {
                    Text("渐进路径", fontSize = 11.sp, color = colors.text3, fontWeight = FontWeight.SemiBold)
                    Text("主线 → 阶段 → 下一步", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.text)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("A", "B", "C", "D").forEach { t ->
                    val active = t == track
                    Surface(
                        modifier = Modifier.clickable { onTrack(t) },
                        color = if (active) colors.text else colors.surface,
                        shape = RoundedCornerShape(11.dp),
                        border = BorderStroke(1.dp, if (active) colors.text else colors.line),
                    ) {
                        Text("$t ${TRACK_NAMES[t]}", modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (active) colors.surface else colors.text2)
                    }
                }
            }
        }
        item {
            Text("${TRACK_NAMES[track]} · ${points.size} 个知识点。阶段顺序是认知递进，年级是何时学，两条轴不混用。", fontSize = 11.5.sp, color = colors.text3, lineHeight = 17.sp)
        }
        items(stages.size) { index ->
            val (stage, stageName) = stages[index]
            StageSection(
                colors = colors,
                track = track,
                stage = stage,
                stageName = stageName,
                open = stageExpanded[stage] ?: false,
                electiveOpen = electiveExpanded[stage] ?: false,
                onToggle = { stageExpanded[stage] = !(stageExpanded[stage] ?: false) },
                onToggleElective = { electiveExpanded[stage] = !(electiveExpanded[stage] ?: false) },
                onDetail = onDetail,
            )
        }
    }
}

@Composable
private fun StageSection(
    colors: AppColors,
    track: String,
    stage: String,
    stageName: String,
    open: Boolean,
    electiveOpen: Boolean,
    onToggle: () -> Unit,
    onToggleElective: () -> Unit,
    onDetail: (String) -> Unit,
) {
    val nodes = KnowledgeV2Repository.trackPoints(track).filter { it.stage == stage }.sortedBy { it.globalOrder }
    val required = nodes.filter { it.status == "必学" }
    val elective = nodes.filter { it.status != "必学" }
    Surface(color = colors.surface, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, colors.line), shadowElevation = 1.dp) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable { onToggle() }.padding(13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(color = colors.primarySoft, shape = RoundedCornerShape(8.dp)) {
                    Text(stage, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp), fontSize = 9.5.sp, fontWeight = FontWeight.Black, color = colors.primary)
                }
                Spacer(Modifier.width(9.dp))
                Text(stageName, modifier = Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.text)
                Text("${nodes.size}", fontSize = 11.sp, color = colors.text3, fontWeight = FontWeight.Bold)
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.text3, modifier = Modifier.size(18.dp))
            }
            if (open) {
                Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                    required.forEach { point -> PathNodeRow(colors, point, onDetail) }
                    if (elective.isNotEmpty()) {
                        TextButton(onClick = onToggleElective) {
                            Text(if (electiveOpen) "收起选学 / 拓展（${elective.size}）" else "选学 / 拓展（${elective.size}）", fontSize = 11.sp)
                        }
                        if (electiveOpen) elective.forEach { point -> PathNodeRow(colors, point, onDetail) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PathNodeRow(colors: AppColors, point: KnowledgePoint, onDetail: (String) -> Unit) {
    val ready = KnowledgeV2Repository.isReady(point)
    Row(
        Modifier.fillMaxWidth().clickable { onDetail(point.id) }.padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(point.id, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = colors.text3)
                Spacer(Modifier.width(5.dp))
                Text(point.name, modifier = Modifier.weight(1f), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.text, lineHeight = 18.sp)
            }
            Text("${point.grade} · ${point.level} · ${point.stage}", fontSize = 10.sp, color = colors.text3)
        }
        Surface(
            color = if (ready) colors.successSoft else colors.warningSoft,
            shape = RoundedCornerShape(99.dp),
        ) {
            Text(
                if (ready) "可学" else "差 ${point.prereq.size} 个前置",
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (ready) colors.success else colors.warning,
            )
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.text3, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun EmptyCard(colors: AppColors, title: String, subtitle: String) {
    Surface(color = colors.surface, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, colors.line)) {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.text2)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, fontSize = 11.5.sp, color = colors.text3, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun Pill(text: String, color: Color, background: Color) {
    Surface(color = background, shape = RoundedCornerShape(99.dp)) {
        Text(text, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

private fun notePreview(note: String): String =
    note.replace(Regex("\\$[^$]*\\$"), "公式")
        .replace(Regex("\\\\[a-zA-Z]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(90)
