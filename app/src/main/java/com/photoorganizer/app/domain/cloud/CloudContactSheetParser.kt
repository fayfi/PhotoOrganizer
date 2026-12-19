package com.photoorganizer.app.domain.cloud

import com.photoorganizer.app.domain.classifier.CategoryRule
import com.photoorganizer.app.domain.classifier.DefaultCategories
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * Parses structured JSON output from an OpenAI-compatible vision model for a 4x4 contact sheet
 * labeled #01..#16. Tolerates markdown code fences, wrapper objects (e.g. {"results": [...]})
 * or raw JSON arrays, and validates categories against the active rule taxonomy.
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

        val validByPair = activeRules.associateBy { it.mainCategory to it.subCategory }
        val validBySub = activeRules.associateBy { it.subCategory }
        val defaultSubByMain = activeRules.groupBy { it.mainCategory }.mapValues { it.value.first() }

        val results = mutableListOf<ContactSheetSlotResult>()
        val seenSlots = mutableSetOf<Int>()

        for (element in itemsArray) {
            val obj = element as? JsonObject ?: continue
            val slot = parseSlotNumber(obj) ?: continue
            if (slot !in 1..maxSlots || !seenSlots.add(slot)) continue

            val rawMain = obj.stringField("mainCategory", "main_category", "category", "main")?.trim().orEmpty()
            val rawSub = obj.stringField("subCategory", "sub_category", "subcategory", "sub")?.trim().orEmpty()
            val conf = obj.floatField("confidence", "score")?.coerceIn(0.1f, 0.99f) ?: 0.86f
            val summary = obj.stringField("reason", "summary", "note")?.trim().orEmpty()

            // Validate against active taxonomy
            val matchedRule = validByPair[rawMain to rawSub]
                ?: validBySub[rawSub]
                ?: defaultSubByMain[rawMain]
                ?: continue

            results.add(
                ContactSheetSlotResult(
                    slotNumber = slot,
                    mainCategory = matchedRule.mainCategory,
                    subCategory = matchedRule.subCategory,
                    confidence = conf,
                    summary = summary
                )
            )
        }

        return results.sortedBy { it.slotNumber }
    }

    fun buildSystemPrompt(activeRules: List<CategoryRule>): String {
        val grouped = activeRules.groupBy { it.mainCategory }
        val taxonomyLines = buildString {
            grouped.entries.forEachIndexed { idx, (main, subs) ->
                append("${idx + 1}. $main: ")
                appendLine(subs.joinToString(" / ") { it.subCategory })
            }
        }
        return """
你是一个专业的中文相册分类助手。用户会发给你一张 4x4 拼图（最多 16 张缩略图），每张图的左上角标有编号 #01 到 #16。
请严格从以下分类体系中为每个可见编号选择最合适的一级大类(mainCategory)和二级子类(subCategory)：
$taxonomyLines
仅输出标准 JSON，不要添加额外解释，格式如下：
{"results":[{"slot":"#01","mainCategory":"一级大类","subCategory":"二级子类","confidence":0.88,"reason":"简短理由"}]}
        """.trimIndent()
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
