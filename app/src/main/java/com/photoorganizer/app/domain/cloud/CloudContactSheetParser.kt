package com.photoorganizer.app.domain.cloud

import com.photoorganizer.app.domain.classifier.CategoryRule
import com.photoorganizer.app.domain.classifier.CategoryTaxonomyHelper
import com.photoorganizer.app.domain.classifier.DefaultCategories
import com.photoorganizer.app.domain.classifier.DynamicSubTagAggregator
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull

data class SlotPromptDescriptor(
    val slotNumber: Int,
    val isScreenshot: Boolean,
    val rawOcrText: String = ""
)

/**
 * Parses structured JSON output from OpenAI-compatible vision models for:
 * 1) Dynamic contact sheet (4x4 / 2x2 / single) classification (#01..#16)
 * 2) AI auto-clustering new category proposals (1-3 concise Chinese categories)
 * 3) Connectivity / auth test responses
 */
object CloudContactSheetParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val CODE_FENCE_REGEX = Regex("""```(?:json)?\s*([\s\S]*?)\s*```""", RegexOption.IGNORE_CASE)

    fun parse(
        rawContent: String,
        activeRules: List<CategoryRule> = DefaultCategories.DEFAULT_RULES,
        maxSlots: Int = 16
    ): List<ContactSheetSlotResult> {
        if (rawContent.isBlank()) return emptyList()

        val jsonCandidate = extractJsonPayload(rawContent) ?: return emptyList()
        val rootElement = runCatching { json.parseToJsonElement(jsonCandidate) }.getOrNull()
            ?: return emptyList()

        val itemsArray: JsonArray = when (rootElement) {
            is JsonArray -> rootElement
            is JsonObject -> {
                val nested = rootElement["results"]
                    ?: rootElement["items"]
                    ?: rootElement["classifications"]
                    ?: rootElement["photos"]
                nested as? JsonArray ?: return emptyList()
            }
            else -> return emptyList()
        }

        val enabledRules = CategoryTaxonomyHelper.filterActiveRules(activeRules)
            .filter { it.mainCategory.trim() !in setOf("未分类", "其他") }
        val validByPair = enabledRules.associateBy { it.mainCategory to it.subCategory }
        val validBySub = enabledRules.associateBy { it.subCategory }
        val defaultSubByMain = enabledRules.groupBy { it.mainCategory }.mapValues { it.value.first() }

        val results = mutableListOf<ContactSheetSlotResult>()
        val seenSlots = mutableSetOf<Int>()

        for (element in itemsArray) {
            val obj = element as? JsonObject ?: continue
            val slot = parseSlotNumber(obj) ?: continue
            if (slot !in 1..maxSlots || !seenSlots.add(slot)) continue

            val rawMain = obj.stringField("category", "mainCategory", "main_category", "main")?.trim().orEmpty()
            val rawDynamicSubTag = DynamicSubTagAggregator.sanitizeSubTag(
                obj.stringField("subTag", "sub_tag", "tag")
            )
            val rawLegacySub = obj.stringField("subCategory", "sub_category", "subcategory", "sub")?.trim().orEmpty()
            val conf = obj.floatField("confidence", "score")?.coerceIn(0.1f, 0.99f) ?: 0.86f
            val summary = obj.stringField("reason", "summary", "note")?.trim().orEmpty()

            val matchedRule = validByPair[rawMain to rawLegacySub]
                ?: validBySub[rawLegacySub]
                ?: defaultSubByMain[rawMain]
                ?: continue

            val finalSub = if (rawDynamicSubTag.isNotEmpty()) {
                rawDynamicSubTag
            } else {
                matchedRule.subCategory
            }

            results.add(
                ContactSheetSlotResult(
                    slotNumber = slot,
                    mainCategory = matchedRule.mainCategory,
                    subCategory = finalSub,
                    confidence = conf,
                    summary = summary
                )
            )
        }

        return results.sortedBy { it.slotNumber }
    }

    /**
     * Builds the system prompt for 4x4 contact-sheet classification, dynamically injecting
     * user-defined descriptions and keywords so custom categories work seamlessly with cloud AI,
     * and instructing the LLM to generate a concise 2-4 Chinese character dynamic subTag for EVERY photo.
     */
    fun buildSystemPrompt(activeRules: List<CategoryRule>): String {
        val enabledRules = CategoryTaxonomyHelper.filterActiveRules(activeRules)
        val grouped = enabledRules.groupBy { it.mainCategory }
        val taxonomyLines = buildString {
            grouped.entries.forEachIndexed { idx, (main, rulesInMain) ->
                val descriptions = rulesInMain.mapNotNull { it.description.trim().takeIf { d -> d.isNotEmpty() } }.distinct()
                val keywords = rulesInMain.flatMap { it.keywords }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                val extras = buildList {
                    if (descriptions.isNotEmpty()) add("说明:${descriptions.take(3).joinToString("；")}")
                    if (rulesInMain.any { it.isUserCustom } && keywords.isNotEmpty()) {
                        add("关键词:${keywords.take(8).joinToString("、")}")
                    }
                }
                if (extras.isEmpty()) {
                    appendLine("${idx + 1}. $main")
                } else {
                    appendLine("${idx + 1}. $main（${extras.joinToString("；")}）")
                }
            }
        }
        return """
你是一个专业的中文相册分类助手。用户会发给你一张包含 1~16 张图片的网格拼图或单张完整图片，每张图的左上角标有编号 #01 起（如 #01、#02）。
请严格从以下一级相册分类中为每个可见编号选择最合适的一级分类(category)，优先参考用户自定义的说明和关键词；若用户附带了本地文字摘要，请结合画面与文字综合判断，不要编造列表以外的分类名：
$taxonomyLines
同时，请结合每张图的实际画面内容或文字，为其生成一个简洁自然的 2~4 个中文字动态子标签(subTag)，无论该图属于预设相册还是用户自定义相册（如「猫咪特写」「抚仙湖路线」「客厅配色」「角色美图」「咖啡拉花」「订单凭证」）。不要照搬一级分类全名。
仅输出标准 JSON，不要添加额外解释，格式如下：
{"results":[{"slot":"#01","category":"一级相册名称","subTag":"猫咪特写","confidence":0.88,"reason":"简短中文理由"}]}
        """.trimIndent()
    }

    /**
     * Builds the user prompt for a dynamic contact sheet or single image,
     * attaching per-slot redacted OCR excerpts (up to 140 chars) and clean type cues
     * ("截屏" or "照片", never file paths or package names).
     */
    fun buildUserPrompt(
        mode: ContactSheetMode,
        descriptors: List<SlotPromptDescriptor>
    ): String {
        val count = descriptors.size
        val header = when (mode) {
            ContactSheetMode.SINGLE ->
                "这是一张完整图片（编号 #01）。请结合画面内容与下方脱敏文字摘要，严格按 JSON 返回分类结果。"
            ContactSheetMode.GRID_2X2 ->
                "这张 2×2 拼图包含 $count 张图片（#01 到 #%02d）。请结合画面内容与下方脱敏文字摘要，严格按 JSON 返回每个编号的分类结果。".format(count)
            ContactSheetMode.GRID_4X4 ->
                "这张 4×4 拼图包含 $count 张图片（#01 到 #%02d）。请结合画面内容与下方脱敏文字摘要，严格按 JSON 返回每个编号的分类结果。".format(count)
        }
        val lines = descriptors.map { item ->
            val slotTag = "#%02d".format(item.slotNumber)
            val typeCue = if (item.isScreenshot) "截屏" else "照片"
            val redactedOcr = OcrPrivacyRedactor.redactForCloudPrompt(item.rawOcrText, maxChars = 140)
            if (redactedOcr.isNotEmpty()) {
                "$slotTag [$typeCue] 文字摘要：$redactedOcr"
            } else {
                "$slotTag [$typeCue]"
            }
        }
        return if (lines.isEmpty()) header else "$header\n${lines.joinToString("\n")}"
    }

    /**
     * Builds the prompt asking the vision LLM to discover 1-3 new concise Chinese categories
     * from a 4x4 contact sheet of uncategorized/pending photos.
     */
    fun buildAutoClusterSystemPrompt(existingMainCategories: List<String>): String {
        val existingList = existingMainCategories.distinct().joinToString("、").ifBlank { "暂无" }
        return """
你是一个专业的中文相册整理顾问。用户会发送一张 4x4 拼图（最多 16 张待整理照片，编号 #01 到 #16）。
请观察这些照片的共同主题，提议 1 到 3 个简洁、自然的中文新相册分类名称（2~8个字，例如「咖啡探店」「装修灵感」「手账手绘」），不要照搬已有分类（已有：$existingList）。
每个提议分类必须给出：一句简洁描述(description)、3~6个中文关键词(keywords)、以及应归入该分类的编号列表(slots)。
仅输出标准 JSON，不要包含额外文字，格式如下：
{"proposals":[{"name":"咖啡探店","description":"咖啡拉花、甜品与店铺氛围照","keywords":["咖啡","拿铁","甜品","探店"],"slots":["#01","#04","#07"]}]}
        """.trimIndent()
    }

    /**
     * Parses AI auto-cluster new-category proposals from LLM response text.
     */
    fun parseClusterProposals(
        rawContent: String,
        maxSlots: Int = 16
    ): List<CloudClusterProposal> {
        if (rawContent.isBlank()) return emptyList()

        val jsonCandidate = extractJsonPayload(rawContent) ?: return emptyList()
        val rootElement = runCatching { json.parseToJsonElement(jsonCandidate) }.getOrNull()
            ?: return emptyList()

        val proposalsArray: JsonArray = when (rootElement) {
            is JsonArray -> rootElement
            is JsonObject -> {
                val nested = rootElement["proposals"]
                    ?: rootElement["categories"]
                    ?: rootElement["clusters"]
                    ?: rootElement["results"]
                nested as? JsonArray ?: return emptyList()
            }
            else -> return emptyList()
        }

        val parsed = mutableListOf<CloudClusterProposal>()
        val seenNames = mutableSetOf<String>()

        for ((index, element) in proposalsArray.withIndex()) {
            val obj = element as? JsonObject ?: continue
            val name = obj.stringField("name", "categoryName", "category", "title")?.trim().orEmpty()
            if (name.isEmpty() || !seenNames.add(name.lowercase())) continue

            val description = obj.stringField("description", "desc", "summary", "reason")?.trim().orEmpty()
            val keywords = parseStringList(obj["keywords"] ?: obj["tags"])
            val slots = parseSlotList(obj["slots"] ?: obj["items"] ?: obj["photoIds"], maxSlots)
            if (slots.isEmpty()) continue

            parsed.add(
                CloudClusterProposal(
                    proposalId = "proposal_${index + 1}_${name.hashCode()}",
                    categoryName = name,
                    description = description.ifBlank { keywords.take(4).joinToString("、") },
                    keywords = keywords.ifEmpty { listOf(name) },
                    slotNumbers = slots
                )
            )
            if (parsed.size >= 3) break
        }

        return parsed
    }

    private val IMAGE_UNSUPPORTED_ERROR_CUES = listOf(
        "image_url",
        "does not support image",
        "not support image",
        "unsupported image",
        "image input",
        "multimodal",
        "vision",
        "unknown variant",
        "expected a string",
        "content must be a string",
        "invalid content type",
        "invalid_content_type",
        "multi-modal"
    )

    private val QUOTA_BALANCE_ERROR_CUES = listOf(
        "insufficient_balance",
        "insufficient_quota",
        "insufficient balance",
        "insufficient quota",
        "quota exceeded",
        "rate_limit",
        "rate limit",
        "arrearage"
    )

    /**
     * Pure testable parser for cloud API connectivity check responses.
     */
    fun parseConnectionTestResponse(
        httpCode: Int?,
        responseBody: String?,
        exceptionMessage: String? = null
    ): CloudConnectionTestResult {
        if (exceptionMessage != null) {
            val cleanErr = CloudConfigValidator.sanitizeErrorSnippet(exceptionMessage).orEmpty()
            return CloudConnectionTestResult(
                success = false,
                httpCode = null,
                message = "网络连接失败：${cleanErr.ifBlank { "请检查网络或 Base URL" }}"
            )
        }

        val code = httpCode ?: return CloudConnectionTestResult(
            success = false,
            httpCode = null,
            message = "未收到服务端响应，请检查网络连接"
        )

        val apiErrMsg = CloudConfigValidator.sanitizeErrorSnippet(extractApiErrorMessage(responseBody))
        val lowerCombined = "${responseBody.orEmpty()} ${apiErrMsg.orEmpty()}".lowercase()

        if (code == 400 && IMAGE_UNSUPPORTED_ERROR_CUES.any { lowerCombined.contains(it) }) {
            return CloudConnectionTestResult(
                success = false,
                httpCode = code,
                message = buildString {
                    append("该模型不支持图片识别（可能为纯文本模型），请更换支持看图的视觉模型")
                    if (!apiErrMsg.isNullOrBlank()) append("（$apiErrMsg）")
                }
            )
        }

        if (code == 429 || code == 402 || QUOTA_BALANCE_ERROR_CUES.any { lowerCombined.contains(it) }) {
            return CloudConnectionTestResult(
                success = false,
                httpCode = code,
                message = buildString {
                    append("请求被限流或账户余额/额度不足（HTTP $code）")
                    if (!apiErrMsg.isNullOrBlank()) append("（$apiErrMsg）")
                }
            )
        }

        return when (code) {
            in 200..299 -> CloudConnectionTestResult(
                success = true,
                httpCode = code,
                message = "连接成功，视觉模型可正常看图"
            )
            401, 403 -> CloudConnectionTestResult(
                success = false,
                httpCode = code,
                message = buildString {
                    append("认证失败（HTTP $code）：API Key 无效，或与当前所选服务商不匹配")
                    if (!apiErrMsg.isNullOrBlank()) append("（$apiErrMsg）")
                }
            )
            404 -> CloudConnectionTestResult(
                success = false,
                httpCode = code,
                message = buildString {
                    append("接口地址或模型名不存在（HTTP 404），请核对 Base URL 与模型名称")
                    if (!apiErrMsg.isNullOrBlank()) append("（$apiErrMsg）")
                }
            )
            in 500..599 -> CloudConnectionTestResult(
                success = false,
                httpCode = code,
                message = "云端服务暂时异常（HTTP $code），请稍后重试"
            )
            else -> CloudConnectionTestResult(
                success = false,
                httpCode = code,
                message = buildString {
                    append("连接异常（HTTP $code）")
                    if (!apiErrMsg.isNullOrBlank()) append("：$apiErrMsg")
                }
            )
        }
    }

    private fun extractApiErrorMessage(responseBody: String?): String? {
        if (responseBody.isNullOrBlank()) return null
        val elem = runCatching { json.parseToJsonElement(responseBody) }.getOrNull() as? JsonObject
            ?: return responseBody.trim().take(80)
        val errObj = elem["error"] as? JsonObject
        val msg = errObj?.stringField("message", "code")
            ?: elem.stringField("message", "detail", "error")
        return msg?.trim()?.take(100)
    }

    private fun parseStringList(elem: kotlinx.serialization.json.JsonElement?): List<String> {
        return when (elem) {
            is JsonArray -> elem.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            is JsonPrimitive -> elem.contentOrNull.orEmpty()
                .split(",", "，", "、", " ")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            else -> emptyList()
        }
    }

    private fun parseSlotList(elem: kotlinx.serialization.json.JsonElement?, maxSlots: Int): List<Int> {
        val array = elem as? JsonArray ?: return emptyList()
        val slots = LinkedHashSet<Int>()
        for (item in array) {
            val prim = item as? JsonPrimitive ?: continue
            val num = prim.intOrNull ?: Regex("""\d+""").find(prim.contentOrNull.orEmpty())?.value?.toIntOrNull()
            if (num != null && num in 1..maxSlots) {
                slots.add(num)
            }
        }
        return slots.sorted()
    }

    private fun extractJsonPayload(raw: String): String? {
        val fenced = CODE_FENCE_REGEX.find(raw)?.groupValues?.getOrNull(1)?.trim()
        val text = fenced ?: raw.trim()

        val firstObj = text.indexOf('{')
        val firstArr = text.indexOf('[')
        val start = when {
            firstObj == -1 && firstArr == -1 -> return null
            firstObj == -1 -> firstArr
            firstArr == -1 -> firstObj
            else -> minOf(firstObj, firstArr)
        }
        val openChar = text[start]
        val closeChar = if (openChar == '{') '}' else ']'
        val end = text.lastIndexOf(closeChar)
        if (end <= start) return null
        return text.substring(start, end + 1)
    }

    private fun parseSlotNumber(obj: JsonObject): Int? {
        val rawElem = obj["slot"] ?: obj["id"] ?: obj["index"] ?: obj["tile"] ?: return null
        val primitive = rawElem as? JsonPrimitive ?: return null
        primitive.intOrNull?.let { return it }
        val str = primitive.contentOrNull?.trim().orEmpty()
        val digits = Regex("""\d+""").find(str)?.value ?: return null
        return digits.toIntOrNull()
    }

    private fun JsonObject.stringField(vararg names: String): String? {
        for (name in names) {
            val v = (this[name] as? JsonPrimitive)?.contentOrNull
            if (!v.isNullOrBlank()) return v
        }
        return null
    }

    private fun JsonObject.floatField(vararg names: String): Float? {
        for (name in names) {
            val v = (this[name] as? JsonPrimitive)?.floatOrNull
            if (v != null) return v
        }
        return null
    }
}
