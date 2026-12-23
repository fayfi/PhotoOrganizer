package com.photoorganizer.app.domain.cloud

/**
 * Pure client-side validation & endpoint normalization for Vision LLM configuration.
 * Prevents common footguns (text-only models, mismatched key prefixes, double /chat/completions).
 */
object CloudConfigValidator {

    const val TEXT_ONLY_MODEL_WARNING =
        "该模型为纯文本模型，不支持图片识别，请更换支持看图的视觉模型。"

    const val KEY_PRESET_MISMATCH_WARNING =
        "当前 Key 格式与所选服务商不匹配，请核对服务商或改选「自定义」。"

    private val VISION_CAPABLE_MARKERS = listOf(
        "-vl",
        "_vl",
        "vl-",
        "vision",
        "4v",
        "4.5v",
        "glm-4v",
        "gpt-4o",
        "gpt-4.1",
        "gpt-4-turbo",
        "gemini",
        "claude-3",
        "claude-4",
        "pixtral",
        "llava",
        "internvl",
        "minicpm-v",
        "qvq",
        "omni",
        "janus"
    )

    private val KNOWN_TEXT_ONLY_EXACT_OR_PREFIXES = listOf(
        "deepseek-chat",
        "deepseek-reasoner",
        "deepseek-v3",
        "deepseek-r1",
        "deepseek-coder",
        "deepseek-v2",
        "qwen-turbo",
        "qwen-plus",
        "qwen-max",
        "qwen-long",
        "qwen2.5",
        "qwen3",
        "glm-4-flash",
        "glm-4-plus",
        "glm-4-air",
        "glm-4-long",
        "glm-3-turbo",
        "gpt-3.5",
        "o1-mini",
        "o1-preview",
        "o3-mini",
        "doubao-pro",
        "doubao-lite",
        "moonshot-v1",
        "text-davinci"
    )

    private val SECRET_TOKEN_REGEX = Regex(
        """(sk-[A-Za-z0-9_-]{8,}|AIza[A-Za-z0-9_-]{12,}|gsk_[A-Za-z0-9_-]{10,}|xai-[A-Za-z0-9_-]{10,})"""
    )

    /**
     * Normalizes a user-supplied OpenAI-compatible base URL into a `/chat/completions` endpoint:
     * - Strips leading/trailing whitespace and trailing slashes.
     * - If the URL already ends with `/chat/completions`, preserves it without duplicating.
     */
    fun normalizeEndpointUrl(baseUrl: String): String {
        val cleaned = baseUrl.trim().trimEnd('/')
        if (cleaned.isEmpty()) return ""
        return if (cleaned.endsWith("/chat/completions", ignoreCase = true)) {
            cleaned
        } else {
            "$cleaned/chat/completions"
        }
    }

    /**
     * Returns a Chinese warning string if [model] is a known text-only model that cannot accept
     * image inputs, or null if the model is vision-capable or unrecognized.
     */
    fun detectTextOnlyModel(model: String): String? {
        val normalized = model.trim().lowercase()
        if (normalized.isEmpty()) return null

        val leafName = normalized.substringAfterLast('/')
        if (VISION_CAPABLE_MARKERS.any { marker -> normalized.contains(marker) }) {
            return null
        }

        val isKnownTextOnly = leafName == "glm-4" ||
            leafName == "deepseek" ||
            KNOWN_TEXT_ONLY_EXACT_OR_PREFIXES.any { prefix ->
                leafName == prefix || leafName.startsWith("$prefix-") || leafName.startsWith("$prefix.")
            }

        return if (isKnownTextOnly) TEXT_ONLY_MODEL_WARNING else null
    }

    /**
     * Detects obvious API key prefix / selected preset mismatches before making a network call.
     */
    fun detectKeyPresetMismatch(presetId: String, apiKey: String): String? {
        val key = apiKey.trim()
        if (key.length < 6) return null

        val isCustom = presetId == CloudProviderPreset.CUSTOM.id
        if (isCustom) return null

        val isGemini = presetId == CloudProviderPreset.GEMINI.id
        val isGoogleKey = key.startsWith("AIza")
        val isAnthropicKey = key.startsWith("sk-ant-", ignoreCase = true)
        val isOpenRouterKey = key.startsWith("sk-or-", ignoreCase = true)
        val isGroqKey = key.startsWith("gsk_")
        val isXaiKey = key.startsWith("xai-", ignoreCase = true)

        return when {
            isGoogleKey && !isGemini -> KEY_PRESET_MISMATCH_WARNING
            isGemini && key.startsWith("sk-", ignoreCase = true) -> KEY_PRESET_MISMATCH_WARNING
            isAnthropicKey || isOpenRouterKey || isGroqKey || isXaiKey -> KEY_PRESET_MISMATCH_WARNING
            else -> null
        }
    }

    fun sanitizeErrorSnippet(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val redacted = SECRET_TOKEN_REGEX.replace(raw.trim(), "***")
        return redacted.replace(Regex("""\s+"""), " ").take(100).ifBlank { null }
    }
}
