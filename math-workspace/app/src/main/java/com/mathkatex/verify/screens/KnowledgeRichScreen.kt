package com.mathkatex.verify.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mathkatex.verify.data.local.KnowledgePoint
import com.mathkatex.verify.data.local.KnowledgeRichRepository
import com.mathkatex.verify.data.local.KnowledgeV2Repository
import com.mathkatex.verify.data.local.RichExample
import com.mathkatex.verify.data.local.RichPoint
import com.mathkatex.verify.ui.theme.AppColors
import com.mathkatex.verify.ui.theme.LocalAppColors

@Composable
fun KnowledgeRichScreen(id: String, onBack: () -> Unit) {
    val colors = LocalAppColors.current
    val point = KnowledgeV2Repository.get(id)
    val rich = KnowledgeRichRepository.get(id)
    Column(Modifier.fillMaxSize().background(colors.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = colors.text2)
            }
            Column(Modifier.weight(1f)) {
                Text("知识点精讲", fontSize = 11.sp, color = colors.text3, fontWeight = FontWeight.SemiBold)
                Text(point?.name ?: "精讲", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (point == null || rich == null) {
            Text("暂无精讲内容", modifier = Modifier.padding(24.dp), color = colors.text3)
        } else {
            MarkdownWebView(
                markdown = buildRichMarkdown(point, rich),
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp),
                interactive = true,
            )
        }
    }
}

private fun buildRichMarkdown(point: KnowledgePoint, rich: RichPoint): String = buildString {
    append("> ").append(rich.hook).append("\n\n")
    append("## 核心公式\n\n").append(point.formula).append("\n\n")
    if (rich.intro.isNotEmpty()) {
        append("## 引入\n\n")
        rich.intro.forEach { append(it).append("\n\n") }
    }
    rich.sections.forEach { section ->
        append("## ").append(section.title).append("\n\n")
        section.paras.forEach { append(it).append("\n\n") }
        if (section.formula.isNotBlank()) append(section.formula).append("\n\n")
    }
    if (rich.examples.isNotEmpty()) {
        append("## 例题拆解\n\n")
        rich.examples.forEachIndexed { index, example -> appendExample(example, index + 1) }
    }
    if (rich.pitfalls.isNotEmpty()) {
        append("## 易错点\n\n")
        rich.pitfalls.forEach { append("- ").append(it).append("\n") }
        append("\n")
    }
    if (rich.connections.isNotEmpty()) {
        append("## 相关知识点\n\n")
        rich.connections.forEach { conn ->
            val name = KnowledgeV2Repository.get(conn.id)?.name ?: conn.id
            append("- **").append(name).append("**：").append(conn.reason).append("\n")
        }
        append("\n")
    }
    if (rich.selfCheck.isNotEmpty()) {
        append("## 自测\n\n")
        rich.selfCheck.forEachIndexed { index, item ->
            append("**").append(index + 1).append(".** ").append(item.q).append("\n\n")
            append("> 答：").append(item.a).append("\n\n")
        }
    }
}

private fun StringBuilder.appendExample(example: RichExample, no: Int) {
    append("### 例题 ").append(no).append("\n\n")
    append("**题目**：").append(example.question).append("\n\n")
    if (example.analysis.isNotEmpty()) {
        append("**思路**\n\n")
        example.analysis.forEach { append("- ").append(it).append("\n") }
        append("\n")
    }
    if (example.solution.isNotEmpty()) {
        append("**解答**\n\n")
        example.solution.forEachIndexed { index, step ->
            append("**").append(index + 1).append(".** ").append(step).append("\n\n")
            val note = example.stepNotes.getOrNull(index)
            if (!note.isNullOrBlank()) append("> 提示：").append(note).append("\n\n")
        }
    }
    if (example.answer.isNotBlank()) append("**答案**：").append(example.answer).append("\n\n")
    if (example.key.isNotBlank()) append("**关键**：").append(example.key).append("\n\n")
    if (example.variant.isNotBlank()) append("**变式**：").append(example.variant).append("\n\n")
}
