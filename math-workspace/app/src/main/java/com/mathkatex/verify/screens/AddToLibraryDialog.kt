package com.mathkatex.verify.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mathkatex.verify.data.local.KnowledgeRepository
import kotlinx.coroutines.launch

/**
 * 拍照结果加入例题库的确认面板：题干可改、知识点多选、题型多选、难度。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToLibraryDialog(
    initialQuestion: String,
    initialKnowledge: List<String>,
    initialModels: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (question: String, knowledge: List<String>, models: List<String>, difficulty: Int) -> Unit,
) {
    var question by remember { mutableStateOf(initialQuestion) }
    var knowledge by remember { mutableStateOf(initialKnowledge) }
    var models by remember { mutableStateOf(initialModels) }
    var difficulty by remember { mutableStateOf(2) }
    var allModels by remember { mutableStateOf<List<String>>(emptyList()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        allModels = KnowledgeRepository.modelNames()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("加入例题库") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("题干") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 180.dp),
                )
                Text("知识点（可多选）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (knowledge.isEmpty()) {
                        Text("识别结果没有知识点，可留空", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    knowledge.forEach { k ->
                        FilterChip(
                            selected = true,
                            onClick = { knowledge = knowledge - k },
                            label = { Text(k, fontSize = 11.sp) },
                        )
                    }
                }
                Text("题型（可多选）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    allModels.forEach { m ->
                        FilterChip(
                            selected = m in models,
                            onClick = { models = if (m in models) models - m else models + m },
                            label = { Text(m, fontSize = 11.sp) },
                        )
                    }
                    if (allModels.isEmpty()) {
                        Text("题型库加载中", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("难度", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to "基础", 2 to "中等", 3 to "困难").forEach { (level, label) ->
                        FilterChip(
                            selected = difficulty == level,
                            onClick = { difficulty = level },
                            label = { Text(label, fontSize = 11.sp) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(question.trim(), knowledge, models, difficulty) },
                enabled = question.isNotBlank(),
            ) { Text("入库") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
