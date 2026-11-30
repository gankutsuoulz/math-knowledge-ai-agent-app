package com.mathkatex.verify.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mathkatex.verify.data.SettingsManager
import com.mathkatex.verify.data.service.ModelCatalogService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 设置页：主力 / 复杂两个 OpenAI 兼容模型 + 拍照提示词。
 *
 * - 主力模型是拍照解析默认模型，只列支持图片识别的模型；
 * - 复杂模型用于长题/多步推理，不做能力过滤；
 * - 自定义提示词开启时预填内置提示词，不改动直接保存即沿用内置。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()

    // 主力分析模型
    var pBase by remember { mutableStateOf(SettingsManager.primaryBaseUrl) }
    var pKey by remember { mutableStateOf(SettingsManager.primaryApiKey) }
    var pModel by remember { mutableStateOf(SettingsManager.primaryModel) }
    var pShowKey by remember { mutableStateOf(false) }
    var pModels by remember { mutableStateOf<List<ModelCatalogService.ModelEntry>>(emptyList()) }
    var pFiltered by remember { mutableStateOf<List<String>>(emptyList()) }
    var pStatus by remember { mutableStateOf("未拉取模型") }
    var pLoading by remember { mutableStateOf(false) }

    // 复杂分析模型
    var cBase by remember { mutableStateOf(SettingsManager.complexBaseUrl) }
    var cKey by remember { mutableStateOf(SettingsManager.complexApiKey) }
    var cModel by remember { mutableStateOf(SettingsManager.complexModel) }
    var cShowKey by remember { mutableStateOf(false) }
    var cModels by remember { mutableStateOf<List<ModelCatalogService.ModelEntry>>(emptyList()) }
    var cStatus by remember { mutableStateOf("未拉取模型") }
    var cLoading by remember { mutableStateOf(false) }

    // 提示词
    var promptEnabled by remember { mutableStateOf(SettingsManager.photoPromptEnabled) }
    var promptText by remember {
        mutableStateOf(SettingsManager.photoPrompt.ifBlank { SettingsManager.DEFAULT_PHOTO_PROMPT })
    }

    fun fetchModels(primary: Boolean) {
        val base = if (primary) pBase else cBase
        val key = if (primary) pKey else cKey
        if (base.isBlank() || key.isBlank()) {
            scope.launch { snackbarHostState.showSnackbar("请先填写 Base URL 和 API Key") }
            return
        }
        if (primary) { pLoading = true; pStatus = "拉取中…" } else { cLoading = true; cStatus = "拉取中…" }
        scope.launch {
            // 兜底：拉取链路任何异常都不能把 App 带崩，统一转成失败提示
            val result = try {
                ModelCatalogService.fetchModels(base, key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            result.onSuccess { all ->
                if (primary) {
                    val usable = all.filter { it.vision }
                    pModels = usable
                    pFiltered = all.filterNot { it.vision }.map { it.id }
                    pStatus = "已同步 ${usable.size} 个模型"
                    if (pModel !in usable.map { it.id }) pModel = usable.firstOrNull()?.id ?: pModel
                    pLoading = false
                    if (usable.isEmpty()) snackbarHostState.showSnackbar("该接口没有返回支持图片识别的模型")
                } else {
                    cModels = all
                    cStatus = "已同步 ${all.size} 个模型"
                    if (cModel !in all.map { it.id }) cModel = all.firstOrNull()?.id ?: cModel
                    cLoading = false
                    if (all.isEmpty()) snackbarHostState.showSnackbar("该接口没有返回模型")
                }
            }.onFailure { e ->
                if (primary) { pLoading = false; pStatus = "拉取失败" } else { cLoading = false; cStatus = "拉取失败" }
                snackbarHostState.showSnackbar("拉取失败：${e.message}")
            }
        }
    }

    fun saveAll() {
        SettingsManager.primaryBaseUrl = pBase.trim()
        SettingsManager.primaryApiKey = pKey.trim()
        SettingsManager.primaryModel = pModel.trim()
        SettingsManager.complexBaseUrl = cBase.trim()
        SettingsManager.complexApiKey = cKey.trim()
        SettingsManager.complexModel = cModel.trim()
        SettingsManager.photoPrompt = promptText
        SettingsManager.photoPromptEnabled = promptEnabled
        scope.launch { snackbarHostState.showSnackbar("设置已保存") }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("分析模型", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            ModelConfigCard(
                title = "主力分析模型",
                subtitle = "拍照解析默认使用，只列支持图片识别的模型",
                badge = "默认",
                primary = true,
                baseUrl = pBase, onBaseUrl = { pBase = it },
                apiKey = pKey, onApiKey = { pKey = it },
                showKey = pShowKey, onToggleKey = { pShowKey = !pShowKey },
                model = pModel, onModel = { pModel = it },
                models = pModels, status = pStatus, loading = pLoading,
                filteredIds = pFiltered,
                onFetch = { fetchModels(true) }
            )

            ModelConfigCard(
                title = "复杂分析模型",
                subtitle = "长题、多步推理时使用，不限制模型类型",
                badge = "进阶",
                primary = false,
                baseUrl = cBase, onBaseUrl = { cBase = it },
                apiKey = cKey, onApiKey = { cKey = it },
                showKey = cShowKey, onToggleKey = { cShowKey = !cShowKey },
                model = cModel, onModel = { cModel = it },
                models = cModels, status = cStatus, loading = cLoading,
                filteredIds = emptyList(),
                onFetch = { fetchModels(false) }
            )

            Text("拍照提示词", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("启用自定义提示词", fontWeight = FontWeight.SemiBold)
                            Text(
                                "关闭时使用内置提示词",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = promptEnabled,
                            onCheckedChange = {
                                promptEnabled = it
                                if (it && promptText.isBlank()) promptText = SettingsManager.DEFAULT_PHOTO_PROMPT
                            }
                        )
                    }

                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp),
                        enabled = promptEnabled,
                        minLines = 6,
                        maxLines = 12,
                        label = { Text("自定义提示词") },
                        supportingText = {
                            Text(
                                if (promptEnabled) "默认已填入内置提示词；不做修改直接保存即沿用内置"
                                else "内置提示词：${SettingsManager.DEFAULT_PHOTO_PROMPT}"
                            )
                        }
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${promptText.length} 字",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = { promptText = SettingsManager.DEFAULT_PHOTO_PROMPT }) {
                            Text("恢复内置")
                        }
                    }
                }
            }

            Button(
                onClick = { saveAll() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("保存设置", fontWeight = FontWeight.Bold)
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("说明", fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "配置只保存在本机；换接口地址后重新「拉取模型」即可同步最新清单。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelConfigCard(
    title: String,
    subtitle: String,
    badge: String,
    primary: Boolean,
    baseUrl: String,
    onBaseUrl: (String) -> Unit,
    apiKey: String,
    onApiKey: (String) -> Unit,
    showKey: Boolean,
    onToggleKey: () -> Unit,
    model: String,
    onModel: (String) -> Unit,
    models: List<ModelCatalogService.ModelEntry>,
    status: String,
    loading: Boolean,
    filteredIds: List<String>,
    onFetch: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val accent = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        border = if (primary) androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.35f)) else null
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = accent.copy(alpha = 0.12f), shape = RoundedCornerShape(10.dp)) {
                    Text(
                        if (primary) "✦" else "✧",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(color = accent.copy(alpha = 0.12f), shape = RoundedCornerShape(999.dp)) {
                    Text(
                        badge,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }

            OutlinedTextField(
                value = baseUrl,
                onValueChange = onBaseUrl,
                label = { Text("Base URL") },
                placeholder = {
                    Text(if (primary) "https://api.xiaomimimo.com/v1" else "https://api.deepseek.com")
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions.Default,
                supportingText = { Text("OpenAI 兼容接口地址，不含 /chat/completions") }
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = onApiKey,
                label = { Text("API Key") },
                placeholder = { Text("sk-...") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = onToggleKey) {
                        Icon(
                            if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onFetch,
                    enabled = !loading,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(if (loading) "拉取中" else "拉取模型")
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(onClick = onFetch, enabled = !loading, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("刷新")
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status.startsWith("已同步")) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { if (models.isNotEmpty()) expanded = it }
            ) {
                OutlinedTextField(
                    value = model,
                    onValueChange = { onModel(it) },
                    label = { Text("模型") },
                    placeholder = { Text("先拉取模型清单") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    singleLine = true,
                    readOnly = true,
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                    },
                    supportingText = {
                        val filteredText = if (primary && filteredIds.isNotEmpty()) {
                            "已过滤 ${filteredIds.size} 个不支持图片的模型"
                        } else null
                        Text(filteredText ?: if (models.isEmpty()) "填好地址与 Key 后点「拉取模型」" else "共 ${models.size} 个可选模型")
                    }
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    models.forEach { entry ->
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(entry.id)
                                    if (entry.vision) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            "视觉",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            },
                            onClick = {
                                onModel(entry.id)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}
