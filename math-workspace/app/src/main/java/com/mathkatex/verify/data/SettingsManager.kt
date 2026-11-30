package com.mathkatex.verify.data

import android.content.Context
import android.content.SharedPreferences

/**
 * 设置管理（使用 SharedPreferences 持久化）
 * 支持多模型配置，每个 Provider 独立存储 API Key / 模型名 / BaseURL
 */
object SettingsManager {

    private const val PREFS_NAME = "math_app_settings"

    // 通用
    private const val KEY_PROVIDER = "provider"

    // Xiaomi Mimo 配置
    private const val KEY_XIAOMI_API_KEY = "xiaomi_api_key"
    private const val KEY_XIAOMI_MODEL = "xiaomi_model"
    private const val KEY_XIAOMI_VISION_MODEL = "xiaomi_vision_model"
    private const val KEY_XIAOMI_BASE_URL = "xiaomi_base_url"

    // DeepSeek 配置
    private const val KEY_DEEPSEEK_API_KEY = "deepseek_api_key"
    private const val KEY_DEEPSEEK_MODEL = "deepseek_model"
    private const val KEY_DEEPSEEK_BASE_URL = "deepseek_base_url"

    // 主力分析模型（拍照解析默认）
    private const val KEY_PRIMARY_API_KEY = "primary_api_key"
    private const val KEY_PRIMARY_MODEL = "primary_model"
    private const val KEY_PRIMARY_BASE_URL = "primary_base_url"

    // 复杂分析模型（长题 / 多步推理）
    private const val KEY_COMPLEX_API_KEY = "complex_api_key"
    private const val KEY_COMPLEX_MODEL = "complex_model"
    private const val KEY_COMPLEX_BASE_URL = "complex_base_url"

    // 双模型迁移标记
    private const val KEY_MIGRATED_DUAL = "migrated_dual_model"

    // 拍照解题自定义提示词
    private const val KEY_PHOTO_PROMPT = "photo_prompt"
    private const val KEY_PHOTO_PROMPT_ENABLED = "photo_prompt_enabled"

    // 默认值
    private const val DEFAULT_XIAOMI_MODEL = "mimo-v2.6-pro-ultraspeed"
    private const val DEFAULT_XIAOMI_VISION_MODEL = "mimo-v2.6-pro-ultraspeed"
    private const val DEFAULT_XIAOMI_BASE_URL = "https://api.xiaomimimo.com/v1"
    private const val DEFAULT_DEEPSEEK_MODEL = "deepseek-chat"
    private const val DEFAULT_DEEPSEEK_BASE_URL = "https://api.deepseek.com"
    const val DEFAULT_PHOTO_PROMPT = """你是耐心的初中数学老师，只引导、不给答案。识别题目并判断卡点后，只输出一个 JSON 对象（不用代码块）：
{"verdict":"对/错/部分对/未完成","question":"题干（LaTeX）","knowledge":["知识点"],"stuck":"卡点","hints":["引导1","引导2","引导3"],"steps":["引导步骤1","步骤2"],"check":"自查方法"}
1. 不给最终答案，也不给可整段照抄的解答；
2. hints 三条：定位考点 → 关键一步怎么想（给方向不给结果）→ 易错点与检查；
3. steps≥3 步：每步写做什么、依据什么、怎么判断做对，计算留给学生；
4. check 只写自查方法；LaTeX 反斜杠转义；字段不可为空，识别不了写“无法识别题目”；表格用 Markdown。"""

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        migrateLegacyConfig()
    }

    /**
     * 老版本只有 Xiaomi/DeepSeek 单 Provider 配置；升级到双模型后设置页读的是 primary/complex，
     * 不做迁移就会显示为空。只在首次迁移时补一次，之后用户清空也尊重用户选择。
     */
    private fun migrateLegacyConfig() {
        if (prefs.getBoolean(KEY_MIGRATED_DUAL, false)) return
        val editor = prefs.edit()
        val legacyXiaomiKey = prefs.getString(KEY_XIAOMI_API_KEY, "").orEmpty()
        val legacyDeepseekKey = prefs.getString(KEY_DEEPSEEK_API_KEY, "").orEmpty()
        if (prefs.getString(KEY_PRIMARY_API_KEY, "").isNullOrBlank() && legacyXiaomiKey.isNotBlank()) {
            editor.putString(KEY_PRIMARY_API_KEY, legacyXiaomiKey)
            editor.putString(
                KEY_PRIMARY_MODEL,
                prefs.getString(KEY_XIAOMI_VISION_MODEL, DEFAULT_XIAOMI_VISION_MODEL)
                    ?: DEFAULT_XIAOMI_VISION_MODEL
            )
            editor.putString(
                KEY_PRIMARY_BASE_URL,
                prefs.getString(KEY_XIAOMI_BASE_URL, DEFAULT_XIAOMI_BASE_URL) ?: DEFAULT_XIAOMI_BASE_URL
            )
        }
        if (prefs.getString(KEY_COMPLEX_API_KEY, "").isNullOrBlank() && legacyDeepseekKey.isNotBlank()) {
            editor.putString(KEY_COMPLEX_API_KEY, legacyDeepseekKey)
            editor.putString(
                KEY_COMPLEX_MODEL,
                prefs.getString(KEY_DEEPSEEK_MODEL, DEFAULT_DEEPSEEK_MODEL) ?: DEFAULT_DEEPSEEK_MODEL
            )
            editor.putString(
                KEY_COMPLEX_BASE_URL,
                prefs.getString(KEY_DEEPSEEK_BASE_URL, DEFAULT_DEEPSEEK_BASE_URL) ?: DEFAULT_DEEPSEEK_BASE_URL
            )
        }
        editor.putBoolean(KEY_MIGRATED_DUAL, true)
        editor.apply()
    }

    // ========== Provider 切换 ==========

    var provider: String
        get() = prefs.getString(KEY_PROVIDER, "XIAOMI") ?: "XIAOMI"
        set(value) = prefs.edit().putString(KEY_PROVIDER, value).apply()

    fun getLLMProvider(): com.mathkatex.verify.data.service.LLMService.Provider {
        return when (provider) {
            "DEEPSEEK" -> com.mathkatex.verify.data.service.LLMService.Provider.DEEPSEEK
            else -> com.mathkatex.verify.data.service.LLMService.Provider.XIAOMI
        }
    }

    // ========== Xiaomi Mimo ==========

    var xiaomiApiKey: String
        get() = prefs.getString(KEY_XIAOMI_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_XIAOMI_API_KEY, value).apply()

    var xiaomiModel: String
        get() = upgradeDeprecatedModel(
            prefs.getString(KEY_XIAOMI_MODEL, DEFAULT_XIAOMI_MODEL) ?: DEFAULT_XIAOMI_MODEL
        )
        set(value) = prefs.edit().putString(KEY_XIAOMI_MODEL, value).apply()

    var xiaomiVisionModel: String
        get() = upgradeDeprecatedModel(
            prefs.getString(KEY_XIAOMI_VISION_MODEL, DEFAULT_XIAOMI_VISION_MODEL) ?: DEFAULT_XIAOMI_VISION_MODEL
        )
        set(value) = prefs.edit().putString(KEY_XIAOMI_VISION_MODEL, value).apply()

    /** mimo-v2.5 系列已于 2026-10-21 下线，读到旧配置自动升级到 v2.6-pro。 */
    private fun upgradeDeprecatedModel(name: String): String =
        if (name.startsWith("mimo-v2.5")) DEFAULT_XIAOMI_VISION_MODEL else name

    var xiaomiBaseUrl: String
        get() = prefs.getString(KEY_XIAOMI_BASE_URL, DEFAULT_XIAOMI_BASE_URL) ?: DEFAULT_XIAOMI_BASE_URL
        set(value) = prefs.edit().putString(KEY_XIAOMI_BASE_URL, value).apply()

    // ========== DeepSeek ==========

    var deepseekApiKey: String
        get() = prefs.getString(KEY_DEEPSEEK_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_DEEPSEEK_API_KEY, value).apply()

    var deepseekModel: String
        get() = prefs.getString(KEY_DEEPSEEK_MODEL, DEFAULT_DEEPSEEK_MODEL) ?: DEFAULT_DEEPSEEK_MODEL
        set(value) = prefs.edit().putString(KEY_DEEPSEEK_MODEL, value).apply()

    var deepseekBaseUrl: String
        get() = prefs.getString(KEY_DEEPSEEK_BASE_URL, DEFAULT_DEEPSEEK_BASE_URL) ?: DEFAULT_DEEPSEEK_BASE_URL
        set(value) = prefs.edit().putString(KEY_DEEPSEEK_BASE_URL, value).apply()

    // ========== 双模型：主力 / 复杂 ==========

    var primaryApiKey: String
        get() = prefs.getString(KEY_PRIMARY_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PRIMARY_API_KEY, value).apply()

    var primaryModel: String
        get() = prefs.getString(KEY_PRIMARY_MODEL, DEFAULT_XIAOMI_VISION_MODEL) ?: DEFAULT_XIAOMI_VISION_MODEL
        set(value) = prefs.edit().putString(KEY_PRIMARY_MODEL, value).apply()

    var primaryBaseUrl: String
        get() = prefs.getString(KEY_PRIMARY_BASE_URL, DEFAULT_XIAOMI_BASE_URL) ?: DEFAULT_XIAOMI_BASE_URL
        set(value) = prefs.edit().putString(KEY_PRIMARY_BASE_URL, value).apply()

    var complexApiKey: String
        get() = prefs.getString(KEY_COMPLEX_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_COMPLEX_API_KEY, value).apply()

    var complexModel: String
        get() = prefs.getString(KEY_COMPLEX_MODEL, "deepseek-chat") ?: "deepseek-chat"
        set(value) = prefs.edit().putString(KEY_COMPLEX_MODEL, value).apply()

    var complexBaseUrl: String
        get() = prefs.getString(KEY_COMPLEX_BASE_URL, DEFAULT_DEEPSEEK_BASE_URL) ?: DEFAULT_DEEPSEEK_BASE_URL
        set(value) = prefs.edit().putString(KEY_COMPLEX_BASE_URL, value).apply()

    /** 主力模型是否已配置（有 Key 就算）。 */
    fun hasPrimaryConfig(): Boolean = primaryApiKey.isNotBlank()

    // ========== 拍照解题 ==========

    var photoPrompt: String
        get() = prefs.getString(KEY_PHOTO_PROMPT, DEFAULT_PHOTO_PROMPT) ?: DEFAULT_PHOTO_PROMPT
        set(value) = prefs.edit().putString(KEY_PHOTO_PROMPT, value).apply()

    var photoPromptEnabled: Boolean
        get() = prefs.getBoolean(KEY_PHOTO_PROMPT_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_PHOTO_PROMPT_ENABLED, value).apply()

    // ========== LLMService 配置获取 ==========

    /**
     * 根据当前选中的 Provider 获取完整的配置信息
     */
    /**
     * 根据当前选中的 Provider 获取完整的配置信息（纯文本模型）
     */
    fun getActiveLLMConfig(): LLMConfig {
        // 新配置优先：复杂模型已配置则用它，否则回落到主力模型
        if (complexApiKey.isNotBlank()) {
            return LLMConfig(apiKey = complexApiKey, model = complexModel, baseUrl = complexBaseUrl)
        }
        if (primaryApiKey.isNotBlank()) {
            return LLMConfig(apiKey = primaryApiKey, model = primaryModel, baseUrl = primaryBaseUrl)
        }
        return when (provider) {
            "DEEPSEEK" -> LLMConfig(
                apiKey = deepseekApiKey,
                model = deepseekModel,
                baseUrl = deepseekBaseUrl
            )
            else -> LLMConfig(
                apiKey = xiaomiApiKey,
                model = xiaomiModel,
                baseUrl = xiaomiBaseUrl
            )
        }
    }

    /**
     * 获取视觉模型配置（用于图片分析）
     * 小米 Mimo 的视觉模型与纯文本模型不同
     */
    fun getVisionLLMConfig(): LLMConfig {
        // 拍照解析固定走主力模型
        if (primaryApiKey.isNotBlank()) {
            return LLMConfig(apiKey = primaryApiKey, model = primaryModel, baseUrl = primaryBaseUrl)
        }
        return when (provider) {
            "DEEPSEEK" -> LLMConfig(
                apiKey = deepseekApiKey,
                model = deepseekModel,
                baseUrl = deepseekBaseUrl
            )
            else -> LLMConfig(
                apiKey = xiaomiApiKey,
                model = xiaomiVisionModel,
                baseUrl = xiaomiBaseUrl
            )
        }
    }

    data class LLMConfig(
        val apiKey: String,
        val model: String,
        val baseUrl: String
    )
}
