package com.mathkatex.verify.screens

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.mathkatex.verify.data.local.KnowledgePoint
import com.mathkatex.verify.data.local.KnowledgeRichRepository
import com.mathkatex.verify.data.local.KnowledgeV2Repository
import com.mathkatex.verify.data.local.RichPoint
import com.mathkatex.verify.ui.theme.LocalAppColors

private const val KATEX_BASE = "file:///android_asset/katex"
@Composable
fun KnowledgeRichScreen(
    id: String,
    onBack: () -> Unit,
    onOpenPoint: (String) -> Unit,
    initialScrollY: Int = 0,
    onScrollY: (Int) -> Unit = {},
) {
    val colors = LocalAppColors.current
    val point = KnowledgeV2Repository.get(id)
    val rich = KnowledgeRichRepository.get(id)
    Column(Modifier.fillMaxSize().background(colors.background).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().background(colors.background).padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = colors.text2)
            }
            Column(Modifier.weight(1f)) {
                Text("知识点精讲", fontSize = 11.sp, color = colors.text3, fontWeight = FontWeight.SemiBold)
                Text(
                    point?.name ?: "精讲",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HorizontalDivider(color = colors.line)
        if (point == null || rich == null) {
            Text("暂无精讲内容", modifier = Modifier.padding(24.dp), color = colors.text3)
        } else {
            val dark = colors.background.luminance() < 0.5f
            val html = remember(point.id, rich, dark) { buildRichHtml(point, rich, dark) }
            key(point.id) {
                RichHtmlView(
                    html = html,
                    bgColor = colors.background.toArgb(),
                    onOpenPoint = onOpenPoint,
                    initialScrollY = initialScrollY,
                    onScrollY = onScrollY,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }
    }
}

@Composable
private fun RichHtmlView(
    html: String,
    bgColor: Int,
    onOpenPoint: (String) -> Unit,
    initialScrollY: Int,
    onScrollY: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(bgColor)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    builtInZoomControls = false
                    displayZoomControls = false
                    setSupportZoom(false)
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                }
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (initialScrollY > 0) view?.post { view.scrollTo(0, initialScrollY) }
                    }
                }
                setOnScrollChangeListener { _, _, y, _, _ -> onScrollY(y) }
                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun openPoint(id: String) {
                        Handler(Looper.getMainLooper()).post { onOpenPoint(id) }
                    }
                }, "MathKB")
                isHorizontalScrollBarEnabled = false
                isVerticalScrollBarEnabled = false
                overScrollMode = WebView.OVER_SCROLL_NEVER
                tag = html
                loadDataWithBaseURL(KATEX_BASE, html, "text/html", "UTF-8", null)
            }
        },
        update = { view ->
            if (view.tag != html) {
                view.tag = html
                view.loadDataWithBaseURL(KATEX_BASE, html, "text/html", "UTF-8", null)
            }
        },
        modifier = modifier,
    )
}

private fun buildRichHtml(point: KnowledgePoint, rich: RichPoint, dark: Boolean): String = buildString {
    append("<!doctype html><html class=\"").append(if (dark) "dark" else "light").append("\" lang=\"zh-CN\"><head><meta charset=\"utf-8\">")
    append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no\">")
    append("<link rel=\"stylesheet\" href=\"$KATEX_BASE/katex.min.css\">")
    append("<script src=\"$KATEX_BASE/katex.min.js\"></script>")
    append("<style>").append(RICH_CSS).append("</style></head><body><div class=\"page\">")
    append("<div class=\"crumb\">").append(html(point.trackName)).append(" · ").append(html(point.stageName)).append("</div>")
    append("<div class=\"badges\"><span class=\"badge grade\">").append(html(point.grade)).append("</span>")
    append("<span class=\"badge level\">").append(html(point.level)).append("</span>")
    append("<span class=\"badge\">").append(html(point.stage)).append("</span></div>")
    append("<div class=\"hook\">").append(html(rich.hook)).append("</div>")
    append("<div class=\"card formula\"><div class=\"label\">核心公式</div><div class=\"formula-math\">")
    append(html(point.formula)).append("</div></div>")
    if (rich.intro.isNotEmpty()) {
        append("<div class=\"card intro\">")
        rich.intro.forEach { append("<p>").append(html(it)).append("</p>") }
        append("</div>")
    }
    rich.sections.forEach { section ->
        append("<div class=\"card section\"><h2>").append(html(section.title)).append("</h2>")
        section.paras.forEach { append("<p>").append(html(it)).append("</p>") }
        if (section.formula.isNotBlank()) {
            append("<div class=\"math-block\">").append(html(section.formula)).append("</div>")
        }
        append("</div>")
    }
    if (rich.examples.isNotEmpty()) {
        append("<h3 class=\"group\">例题拆解</h3>")
        rich.examples.forEachIndexed { index, example -> appendExample(example, index + 1) }
    }
    if (rich.pitfalls.isNotEmpty()) {
        append("<div class=\"card pitfalls\"><h2>易错点</h2><ul>")
        rich.pitfalls.forEach { append("<li>").append(html(it)).append("</li>") }
        append("</ul></div>")
    }
    if (rich.connections.isNotEmpty()) {
        append("<div class=\"card connections\"><h2>相关知识点</h2><div class=\"conn-wrap\">")
        rich.connections.forEach { conn ->
            val name = KnowledgeV2Repository.get(conn.id)?.name ?: conn.id
            append("<a class=\"conn\" href=\"javascript:void(0)\" onclick=\"MathKB.openPoint('").append(conn.id).append("')\"><small class=\"conn-id\">").append(html(conn.id)).append("</small><b>").append(html(name)).append("</b><small>").append(html(conn.reason)).append("</small></a>")
        }
        append("</div></div>")
    }
    if (rich.selfCheck.isNotEmpty()) {
        append("<h3 class=\"group\">自测</h3><div class=\"selfcheck\">")
        rich.selfCheck.forEach { item ->
            append("<details><summary>").append(html(item.q)).append("</summary><div class=\"a\">答：").append(html(item.a)).append("</div></details>")
        }
        append("</div>")
    }
    append("</div><script>").append(RICH_JS).append("</script></body></html>")
}

private fun StringBuilder.appendExample(example: com.mathkatex.verify.data.local.RichExample, no: Int) {
    append("<div class=\"example\"><div class=\"ex-title\">例题 ").append(no).append("</div><div class=\"q\"><span class=\"ex-label\">例</span>").append(html(example.question)).append("</div>")
    if (example.analysis.isNotEmpty()) {
        append("<div class=\"analysis\"><div class=\"label\">思路</div>")
        example.analysis.forEach { append("<p>").append(html(it)).append("</p>") }
        append("</div>")
    }
    if (example.solution.isNotEmpty()) {
        append("<div class=\"solution\">")
        example.solution.forEachIndexed { index, step ->
            append("<div class=\"step\"><b>").append(index + 1).append(".</b> ").append(html(step)).append("</div>")
            val note = example.stepNotes.getOrNull(index)
            if (!note.isNullOrBlank()) append("<div class=\"step-note\">提示：").append(html(note)).append("</div>")
        }
        append("</div>")
    }
    if (example.answer.isNotBlank()) append("<div class=\"answer\">答案：").append(html(example.answer)).append("</div>")
    if (example.key.isNotBlank()) append("<div class=\"keyline\">关键：").append(html(example.key)).append("</div>")
    if (example.variant.isNotBlank()) append("<div class=\"variant\"><b>变式</b>").append(html(example.variant)).append("</div>")
    append("</div>")
}

private fun html(s: String): String = s
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")

private val RICH_CSS = """
:root{--bg:#f4f7fb;--surface:#fff;--text:#0f172a;--text2:#475569;--text3:#94a3b8;--line:#e2e8f0;--primary:#2563eb;--primary2:#1d4ed8;--green:#047857;--green-bg:#ecfdf5;--amber:#b45309;--amber-bg:#fffbeb;--purple:#6d28d9;--purple-bg:#f5f3ff;--shadow:0 10px 30px rgba(15,23,42,.06)}
*{box-sizing:border-box}
html,body{margin:0;padding:0;background:var(--bg);color:var(--text);font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Microsoft YaHei",sans-serif;-webkit-font-smoothing:antialiased}
.page{max-width:820px;margin:0 auto;padding:14px 16px 26px}
.crumb{font-size:10.5px;color:var(--text3);font-weight:700;letter-spacing:.25px}
h1{margin:6px 0 7px;font-size:23px;line-height:1.32;letter-spacing:-.3px}
.badges{display:flex;flex-wrap:wrap;gap:5px;margin:0 0 11px}
.badge{font-size:10px;font-weight:800;padding:3px 8px;border-radius:99px;background:#f1f5f9;color:var(--text2);border:1px solid #e8eef7}
.badge.grade{background:#eff6ff;color:#1d4ed8;border-color:#dbeafe}.badge.level{background:var(--purple-bg);color:var(--purple);border-color:#ede9fe}
.hook{padding:13px 15px;border-radius:15px;background:linear-gradient(135deg,#2563eb,#1d4ed8);color:#fff;font-size:14.5px;line-height:1.7;font-weight:700;box-shadow:0 10px 22px rgba(37,99,235,.18)}
.card{margin-top:11px;background:var(--surface);border:1px solid var(--line);border-radius:16px;box-shadow:var(--shadow);padding:14px 15px}
.label{font-size:9.5px;letter-spacing:.8px;color:var(--text3);font-weight:900;text-transform:uppercase;margin-bottom:8px}
.formula-math,.math-block{font-size:14.5px;line-height:1.95;overflow-x:auto}
.formula-math .katex,.math-block .katex{font-size:1.02em}
.intro p,.section p{margin:0 0 9px;color:var(--text2);font-size:13px;line-height:1.9}
.intro p:last-child,.section p:last-child{margin-bottom:0}
.section h2,.pitfalls h2,.connections h2{margin:0 0 8px;font-size:15px;line-height:1.5}
.math-block{margin-top:9px;padding:10px 11px;background:#f8fbff;border:1px solid #e3eeff;border-radius:11px}
.group{margin:17px 0 8px;font-size:13.5px}
.example{background:var(--surface);border:1px solid var(--line);border-radius:15px;box-shadow:var(--shadow);padding:13px 14px;margin-bottom:9px}
.ex-title{font-size:12px;font-weight:800;color:var(--text3);margin-bottom:5px;letter-spacing:.2px}
.q{font-size:12.5px;font-weight:700;line-height:1.85}
.ex-label{display:inline-grid;place-items:center;width:18px;height:18px;border-radius:6px;background:#eef4ff;color:var(--primary);font-size:9.5px;margin-right:6px;vertical-align:1px}
.analysis{margin-top:9px;padding:10px 11px;border-radius:11px;background:#f8fbff;border:1px solid #e3eeff}
.analysis p{margin:0 0 6px;font-size:12px;line-height:1.85;color:var(--text2)}
.analysis p:last-child{margin-bottom:0}
.solution{margin-top:8px}
.step{font-size:12.5px;line-height:1.85;color:var(--text2);margin-top:5px}
.step b{color:var(--text);margin-right:3px}
.step-note{margin:4px 0 0 15px;font-size:11px;line-height:1.7;color:var(--text3)}
.answer{margin-top:8px;padding:7px 10px;border-radius:9px;background:var(--green-bg);color:var(--green);font-size:11.5px;font-weight:700}
.keyline{margin-top:7px;padding:7px 10px;border-radius:9px;background:#eef4ff;color:#1d4ed8;font-size:11.5px;font-weight:700;line-height:1.7}
.variant{margin-top:6px;padding:8px 10px;border-radius:9px;border:1px dashed #cfdae8;color:var(--text2);font-size:11.5px;line-height:1.75}
.variant b{color:var(--text3);font-weight:800;margin-right:5px}
.pitfalls{background:var(--amber-bg);border-color:#fde68a}
.pitfalls h2{color:#92400e}
.pitfalls ul{margin:0;padding-left:17px;color:#78350f;font-size:12.5px;line-height:1.9}
.pitfalls li{margin-bottom:5px}
.conn-wrap{display:flex;flex-wrap:wrap;gap:6px}
.conn{display:inline-block;padding:7px 9px;border-radius:9px;border:1px solid var(--line);background:#fbfdff;color:var(--text2);font-size:11px;line-height:1.45;max-width:100%;text-decoration:none;cursor:pointer}
.conn b{display:block;color:var(--text);font-size:11px}.conn small{display:block;color:var(--text3);font-size:9.5px;margin-top:2px}.conn .conn-id{display:block;color:var(--text3);font-size:9px;font-weight:800;letter-spacing:.2px;margin:0 0 1px}
.selfcheck details{background:var(--surface);border:1px solid var(--line);border-radius:12px;padding:10px 12px;margin-bottom:7px}
.selfcheck summary{cursor:pointer;font-size:12px;font-weight:700;color:var(--text2);line-height:1.7}
.selfcheck .a{margin-top:7px;color:var(--green);font-size:11.5px;line-height:1.75}
.katex-display{margin:8px 0;overflow-x:auto;overflow-y:hidden}
.dark{--bg:#0b1220;--surface:#121c2f;--text:#e9eff8;--text2:#adbacd;--text3:#7b8aa0;--line:#22314a;--primary:#6ea8ff;--primary2:#8bb9ff;--green:#5fd39a;--green-bg:#122c23;--amber:#f0b46a;--amber-bg:#332514;--purple:#a78bfa;--purple-bg:#241b3a;--shadow:0 10px 30px rgba(0,0,0,.25)}
.dark .badge{background:#17233a;border-color:#24324a}
.dark .badge.grade{background:#172a4a;color:#8bb9ff;border-color:#243b5e}
.dark .badge.level{background:#241b3a;color:#a78bfa;border-color:#382a5a}
.dark .math-block,.dark .analysis{background:#0f1a2b;border-color:#1e2e45}
.dark .ex-label{background:#172a4a;color:#8bb9ff}
.dark .keyline{background:#172a4a;color:#8bb9ff}
.dark .variant{border-color:#2a3b55}
.dark .pitfalls{border-color:#4a3520}
.dark .pitfalls h2{color:#f0b46a}
.dark .pitfalls ul{color:#e8c08a}
.dark .conn{background:#0f1a2b}
.dark .hook{background:linear-gradient(135deg,#2563eb,#1e40af)}
""".trimIndent()

private val RICH_JS = """
(function(){
  var D=String.fromCharCode(36);
  var re=new RegExp('\\'+D+'([^'+D+']+)\\'+D,'g');
  function render(root){
    var walker=document.createTreeWalker(root,NodeFilter.SHOW_TEXT,null,false);
    var nodes=[],n;
    while(walker.nextNode()){
      n=walker.currentNode;
      if(n.parentElement&&n.parentElement.closest('.katex'))continue;
      if(n.nodeValue&&n.nodeValue.indexOf(D)>=0)nodes.push(n);
    }
    nodes.forEach(function(node){
      var text=node.nodeValue,frag=document.createDocumentFragment(),last=0,m;
      re.lastIndex=0;
      while((m=re.exec(text))){
        if(m.index>last)frag.appendChild(document.createTextNode(text.slice(last,m.index)));
        var span=document.createElement('span');
        try{katex.render(m[1],span,{throwOnError:false,displayMode:false});}catch(e){span.textContent=m[0];}
        frag.appendChild(span);last=re.lastIndex;
      }
      if(last<text.length)frag.appendChild(document.createTextNode(text.slice(last)));
      node.parentNode.replaceChild(frag,node);
    });
  }
  render(document.body);
})();
""".trimIndent()
