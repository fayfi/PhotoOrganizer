package com.photoorganizer.app.domain.cloud

enum class CloudProviderPreset(
    val id: String,
    val shortName: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String
) {
    DASHSCOPE(
        id = "DASHSCOPE",
        shortName = "通义千问 VL",
        displayName = "通义千问 VL (DashScope)",
        defaultBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        defaultModel = "qwen-vl-plus"
    ),
    ARK(
        id = "ARK",
        shortName = "豆包视觉",
        displayName = "豆包视觉 (火山方舟 Ark)",
        defaultBaseUrl = "https://ark.cn-beijing.volces.com/api/v3",
        defaultModel = "doubao-1-5-vision-pro-32k-250115"
    ),
    GEMINI(
        id = "GEMINI",
        shortName = "Gemini",
        displayName = "Gemini (OpenAI 兼容)",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        defaultModel = "gemini-2.0-flash"
    ),
    GLM(
        id = "GLM",
        shortName = "智谱 GLM-4V",
        displayName = "智谱 GLM-4V",
        defaultBaseUrl = "https://open.bigmodel.cn/api/paas/v4",
        defaultModel = "glm-4v-flash"
    ),
    CUSTOM(
        id = "CUSTOM",
        shortName = "自定义",
        displayName = "自定义 (OpenAI 兼容)",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini"
    );

    companion object {
        fun fromId(id: String): CloudProviderPreset =
            entries.firstOrNull { it.id == id } ?: DASHSCOPE
    }
}

enum class CloudStrategyMode(
    val id: String,
    val title: String,
    val subtitle: String,
    val description: String
) {
    OFFLINE_ONLY(
        id = "OFFLINE_ONLY",
        title = "纯离线",
        subtitle = "0 费用",
        description = "完全在端侧完成 OCR 与视觉分类，绝不消耗云端额度"
    ),
    CONTACT_SHEET_FALLBACK(
        id = "CONTACT_SHEET_FALLBACK",
        title = "拼图兜底",
        subtitle = "省钱推荐",
        description = "仅将低置信度/未明确归类的非隐私图拼为 4×4 拼图精修"
    ),
    FULL_AI_AUTO_CLUSTER(
        id = "FULL_AI_AUTO_CLUSTER",
        title = "全量 AI",
        subtitle = "自动建类",
        description = "新扫描非隐私图自动 4×4 拼图精修，并支持 AI 聚类提议新分类"
    );

    companion object {
        fun fromId(id: String?): CloudStrategyMode =
            entries.firstOrNull { it.id == id } ?: OFFLINE_ONLY
    }
}

data class CloudConfig(
    val enabled: Boolean = false,
    val strategyMode: CloudStrategyMode = if (enabled) CloudStrategyMode.CONTACT_SHEET_FALLBACK else CloudStrategyMode.OFFLINE_ONLY,
    val presetId: String = CloudProviderPreset.DASHSCOPE.id,
    val baseUrl: String = CloudProviderPreset.DASHSCOPE.defaultBaseUrl,
    val apiKey: String = "",
    val model: String = CloudProviderPreset.DASHSCOPE.defaultModel,
    val confidenceThreshold: Float = 0.55f
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    val isReady: Boolean
        get() = strategyMode != CloudStrategyMode.OFFLINE_ONLY && isConfigured

    val activeProviderShortName: String
        get() = CloudProviderPreset.fromId(presetId).shortName
}

data class ContactSheetSlotResult(
    val slotNumber: Int,
    val mainCategory: String,
    val subCategory: String,
    val confidence: Float = 0.85f,
    val summary: String = ""
)

data class CloudClusterProposal(
    val proposalId: String,
    val categoryName: String,
    val description: String,
    val keywords: List<String>,
    val slotNumbers: List<Int>,
    val mediaIds: List<Long> = emptyList()
)

data class CloudConnectionTestResult(
    val success: Boolean,
    val httpCode: Int? = null,
    val message: String
)
