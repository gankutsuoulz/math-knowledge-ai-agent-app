package com.mathkatex.verify.data.service

import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * OpenAI 兼容接口的模型清单拉取与能力判断。
 *
 * - 拉取：GET {baseUrl}/models，Bearer 认证，解析 data[].id
 * - 视觉能力：优先读接口返回的 capabilities/image 字段，没有则按模型名启发式判断
 * - 容错：Base URL 缺 scheme、返回非 JSON、data 结构异常都返回 Result.failure，不抛出到 UI
 */
object ModelCatalogService {

    data class ModelEntry(val id: String, val vision: Boolean)

    /** 名字里出现这些片段的，认为支持图片输入。 */
    private val VISION_HINTS = listOf(
        "gpt-4o", "gpt-4.1", "gpt-4-turbo", "gpt-4-vision", "gpt-5",
        "o3", "o4-mini",
        "claude-3", "claude-4", "claude-sonnet", "claude-opus",
        "gemini", "qwen-vl", "qwen2-vl", "qwen2.5-vl", "qwen3-vl",
        "mimo-v2", "llava", "pixtral", "glm-4v", "internvl", "molmo",
        "phi-4-multimodal", "yi-vl", "cogvlm", "step-1v", "-vision", "vl-"
    )

    fun isVisionModel(id: String): Boolean {
        val lower = id.lowercase()
        return VISION_HINTS.any { lower.contains(it) }
    }

    /** 规整用户填的 Base URL：补 scheme、去掉末尾斜杠；非法返回 null。 */
    private fun normalizeBaseUrl(raw: String): String? {
        var url = raw.trim().trimEnd('/')
        if (url.isEmpty()) return null
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            url = "https://$url"
        }
        return try {
            java.net.URI(url).toURL()
            url
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchModels(baseUrl: String, apiKey: String): Result<List<ModelEntry>> =
        withContext(Dispatchers.IO) {
            try {
                val normalized = normalizeBaseUrl(baseUrl)
                    ?: return@withContext Result.failure(
                        IllegalArgumentException("Base URL 格式不对，示例：https://api.xiaomimimo.com/v1")
                    )
                val url = "$normalized/models"
                // Request 构建也可能因非法 URL 抛异常，必须放进 try 里，避免闪退
                val request = Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer ${apiKey.trim()}")
                    .get()
                    .build()
                HttpClientProvider.client.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(Exception("HTTP ${resp.code}"))
                    }
                    val root = JsonParser.parseString(body)
                    val arr = when {
                        root.isJsonObject -> root.asJsonObject.getAsJsonArray("data")
                        root.isJsonArray -> root.asJsonArray
                        else -> null
                    } ?: return@withContext Result.failure(Exception("返回里没有 data 字段"))
                    val list = arr.mapNotNull { el ->
                        if (!el.isJsonObject) return@mapNotNull null
                        val obj = el.asJsonObject
                        val id = runCatching {
                            obj.get("id")?.takeIf { it.isJsonPrimitive }?.asString
                        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val vision = runCatching {
                            obj.getAsJsonObject("capabilities")?.get("vision")?.takeIf { it.isJsonPrimitive }?.asBoolean
                        }.getOrNull() ?: isVisionModel(id)
                        ModelEntry(id, vision)
                    }.sortedBy { it.id }
                    Result.success(list)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
