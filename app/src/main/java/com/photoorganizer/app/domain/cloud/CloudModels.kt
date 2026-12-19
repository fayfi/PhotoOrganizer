package com.photoorganizer.app.domain.cloud

enum class CloudProviderPreset(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String
) {
    DASHSCOPE(
        id = "DASHSCOPE",
        displayName = "通义千问 VL (DashScope)",
        defaultBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        defaultModel = "qwen-vl-plus"
    ),
    ARK(
        id = "ARK",
        displayName = "豆包视觉 (火山方舟 Ark)",
        defaultBaseUrl = "https://ark.cn-beijing.volces.com/api/v3",
        defaultModel = "doubao-1-5-vision-pro-32k-250115"
    ),
    GEMINI(
        id = "GEMINI",
        displayName = "Gemini (OpenAI 兼容)",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        defaultModel = "gemini-2.0-flash"
    ),
    GLM(
        id = "GLM",
        displayName = "智谱 GLM-4V",
        defaultBaseUrl = "https://open.bigmodel.cn/api/paas/v4",
        defaultModel = "glm-4v-flash"
    ),
    CUSTOM(
        id = "CUSTOM",
        displayName = "自定义 OpenAI 兼容端点",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini"
    );

    companion object {
        fun fromId(id: String): CloudProviderPreset =
            entries.firstOrNull { it.id == id } ?: DASHSCOPE
    }
}

data class CloudConfig(
    val enabled: Boolean = false,
    val presetId: String = CloudProviderPreset.DASHSCOPE.id,
    val baseUrl: String = CloudProviderPreset.DASHSCOPE.defaultBaseUrl,
    val apiKey: String = "",
    val model: String = CloudProviderPreset.DASHSCOPE.defaultModel,
    val confidenceThreshold: Float = 0.55f
) {
    val isReady: Boolean
        get() = enabled && baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()
}

data class ContactSheetSlotResult(
    val slotNumber: Int,
    val mainCategory: String,
    val subCategory: String,
    val confidence: Float = 0.85f,
    val summary: String = ""
)
