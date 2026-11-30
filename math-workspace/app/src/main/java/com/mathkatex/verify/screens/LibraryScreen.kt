package com.mathkatex.verify.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mathkatex.verify.data.local.ExampleEntity
import com.mathkatex.verify.data.local.ExampleRepository
import com.mathkatex.verify.data.service.VariantJobManager
import kotlinx.coroutines.launch

/** 列表里用纯文本预览，去掉 LaTeX 定界符和命令，避免露出反斜杠。 */
private fun plainPreview(raw: String): String = raw
    .replace("\\\\", "；")
    .replace("\\begin{cases}", " ").replace("\\end{cases}", " ")
    .replace("begin{cases}", " ").replace("end{cases}", " ")
    .replace("\\(", "").replace("\\)", "")
    .replace("\\[", "").replace("\\]", "")
    .replace("$", "")
    .replace(Regex("\\\\[a-zA-Z]+"), " ")
    .replace("\\", " ")
    .replace(Regex("\\s+"), " ")
    .trim()

private data class LibItem(
    val example: ExampleEntity,
    val knowledge: List<String>,
    val models: List<String>,
)

/** 例题库：按来源 / 题型筛选，支持对任意例题「再来一道」。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<LibItem>>(emptyList()) }
    var source by remember { mutableStateOf("all") }
    var modelFilter by remember { mutableStateOf<String?>(null) }
    var modelNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var detail by remember { mutableStateOf<ExampleEntity?>(null) }
    var variantTarget by remember { mutableStateOf<ExampleEntity?>(null) }
    val doneTick by VariantJobManager.doneTick.collectAsState()

    suspend fun load() {
        val all = ExampleRepository.getAll()
        val mapped = all.map { e ->
            LibItem(
                example = e,
                knowledge = ExampleRepository.knowledgeRefs(e.id).map { it.knowledgeId },
                models = ExampleRepository.modelRefs(e.id).map { it.modelName },
            )
        }
        items = mapped
        modelNames = ExampleRepository.modelNames()
    }

    LaunchedEffect(Unit) { load() }
    LaunchedEffect(doneTick) { if (doneTick > 0) load() }

    val shown = items.filter { item ->
        (source == "all" || item.example.source == source) &&
            (modelFilter == null || modelFilter in item.models)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("例题库", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("all" to "全部", "local" to "内置", "photo" to "拍照", "variant" to "举一反三").forEach { (key, label) ->
                    FilterChip(
                        selected = source == key,
                        onClick = { source = key },
                        label = { Text(label, fontSize = 12.sp) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = modelFilter == null,
                    onClick = { modelFilter = null },
                    label = { Text("全部题型", fontSize = 12.sp) },
                )
                modelNames.forEach { name ->
                    FilterChip(
                        selected = modelFilter == name,
                        onClick = { modelFilter = if (modelFilter == name) null else name },
                        label = { Text(name, fontSize = 12.sp) },
                    )
                }
            }

            if (shown.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("这个筛选下还没有例题", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(shown, key = { it.example.id }) { item ->
                        ExampleCard(
                            item = item,
                            onOpen = { detail = item.example },
                            onVariant = { variantTarget = item.example },
                        )
                    }
                }
            }
        }
    }

    detail?.let { e ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(e.knowledgeTitle.ifBlank { "例题" }, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(plainPreview(e.question), fontSize = 13.sp)
                    if (e.answer.isNotBlank()) Text("答案：${e.answer}", fontSize = 12.sp)
                    if (e.solution.isNotBlank()) Text("解析：${e.solution}", fontSize = 12.sp, maxLines = 8, overflow = TextOverflow.Ellipsis)
                }
            },
            confirmButton = {
                TextButton(onClick = { variantTarget = e; detail = null }) { Text("再来一道") }
            },
            dismissButton = { TextButton(onClick = { detail = null }) { Text("关闭") } },
        )
    }

    variantTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { variantTarget = null },
            title = { Text("举一反三") },
            text = {
                Text(
                    "将用两个模型生成并审查 1 道变式题，预计 1-3 分钟。\n可以离开这个页面，完成后会自动加入例题库并通知你。",
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    VariantJobManager.launch(context, target)
                    variantTarget = null
                    android.widget.Toast.makeText(context, "已开始生成，可离开页面", android.widget.Toast.LENGTH_SHORT).show()
                }) { Text("开始生成") }
            },
            dismissButton = { TextButton(onClick = { variantTarget = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun ExampleCard(item: LibItem, onOpen: () -> Unit, onVariant: () -> Unit) {
    val e = item.example
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        onClick = onOpen,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (e.source) {
                        "variant" -> "举一反三"
                        "photo" -> "拍照"
                        else -> "内置"
                    },
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text("难度 ${e.difficulty}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                plainPreview(e.question),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
            )
            if (item.models.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.models.take(3).forEach {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(it, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    e.knowledgeTitle.ifBlank { "未标注知识点" },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onVariant, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("再来一道", fontSize = 11.sp)
                }
            }
        }
    }
}
