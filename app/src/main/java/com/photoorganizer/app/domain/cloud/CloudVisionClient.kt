package com.photoorganizer.app.domain.cloud

import android.content.Context
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.domain.classifier.CategoryRule
import com.photoorganizer.app.domain.classifier.RuleClassifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class CloudBatchOutcome(
    val updatedByMediaId: Map<Long, ContactSheetSlotResult>,
    val skippedPrivateCount: Int,
    val errorMessage: String? = null
)

data class CloudClusterOutcome(
    val proposals: List<CloudClusterProposal>,
    val skippedPrivateCount: Int,
    val analyzedCount: Int,
    val errorMessage: String? = null
)

/**
 * Optional Layer-3 OpenAI-compatible Vision Chat Completions client.
 * Strictly filters out any photo flagged with isPrivateLocalOnly = true before creating a contact sheet.
 */
class CloudVisionClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Performs a real multimodal 16x16 image ping against the configured endpoint so that
     * text-only models/endpoints cannot falsely pass the connection check.
     */
    suspend fun testConnection(config: CloudConfig): CloudConnectionTestResult = withContext(Dispatchers.IO) {
        if (config.baseUrl.isBlank()) {
            return@withContext CloudConnectionTestResult(false, null, "请填写有效的 Base URL")
        }
        if (config.apiKey.isBlank()) {
            return@withContext CloudConnectionTestResult(false, null, "请先填写 API Key")
        }
        if (config.model.isBlank()) {
            return@withContext CloudConnectionTestResult(false, null, "请填写视觉模型名称")
        }
        CloudConfigValidator.detectTextOnlyModel(config.model)?.let { warning ->
            return@withContext CloudConnectionTestResult(false, null, warning)
        }

        val payload = buildVisionTestPayload(config.model)
        val endpoint = CloudConfigValidator.normalizeEndpointUrl(config.baseUrl)
        val request = runCatching {
            Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
        }.getOrElse { err ->
            return@withContext CloudContactSheetParser.parseConnectionTestResponse(
                httpCode = null,
                responseBody = null,
                exceptionMessage = "URL 格式不正确：${err.message}"
            )
        }

        runCatching {
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string()
                CloudContactSheetParser.parseConnectionTestResponse(
                    httpCode = resp.code,
                    responseBody = body
                )
            }
        }.getOrElse { err ->
            CloudContactSheetParser.parseConnectionTestResponse(
                httpCode = null,
                responseBody = null,
                exceptionMessage = err.message ?: err.javaClass.simpleName
            )
        }
    }

    suspend fun classifyBatch(
        context: Context,
        config: CloudConfig,
        photos: List<PhotoEntity>,
        activeRules: List<CategoryRule>
    ): CloudBatchOutcome = withContext(Dispatchers.IO) {
        if (!config.isConfigured) {
            return@withContext CloudBatchOutcome(emptyMap(), 0, "请先在智能识别中配置 API Key")
        }

        // Privacy Shield hard guard: never send private local-only images to cloud
        val privateCount = photos.count { it.isPrivateLocalOnly }
        val eligible = photos.filter { !it.isPrivateLocalOnly }
        if (eligible.isEmpty()) {
            return@withContext CloudBatchOutcome(emptyMap(), privateCount, null)
        }

        val systemPrompt = CloudContactSheetParser.buildSystemPrompt(activeRules)
        val combinedResults = LinkedHashMap<Long, ContactSheetSlotResult>()
        var lastError: String? = null

        // Partition non-private photos by optimal dynamic ContactSheetMode (4x4 / 2x2 / SINGLE)
        val partitioned = partitionByContactSheetMode(eligible)
        for ((mode, modePhotos) in partitioned) {
            val chunks = modePhotos.chunked(mode.maxBatchSize)
            for (chunk in chunks) {
                val slotItems = chunk.mapIndexed { idx, photo ->
                    ContactSheetBuilder.ContactSheetItem(
                        slotNumber = idx + 1,
                        mediaId = photo.mediaId,
                        filePath = photo.filePath,
                        contentUri = photo.contentUri
                    )
                }
                val descriptors = chunk.mapIndexed { idx, photo ->
                    val isScreenshot = RuleClassifier.analyze(photo.fileName, photo.filePath).isScreenshot
                    SlotPromptDescriptor(
                        slotNumber = idx + 1,
                        isScreenshot = isScreenshot,
                        rawOcrText = photo.ocrText
                    )
                }

                val sheet = ContactSheetBuilder.build(context, slotItems, mode)
                if (sheet == null) {
                    lastError = "图片准备失败，请重试"
                    continue
                }

                val userPrompt = CloudContactSheetParser.buildUserPrompt(mode, descriptors)
                executeVisionRequest(config, systemPrompt, userPrompt, sheet.jpegBase64).fold(
                    onSuccess = { content ->
                        val parsedSlots = CloudContactSheetParser.parse(content, activeRules, maxSlots = slotItems.size)
                        val slotToMedia = slotItems.associate { it.slotNumber to it.mediaId }
                        for (res in parsedSlots) {
                            val mediaId = slotToMedia[res.slotNumber] ?: continue
                            combinedResults[mediaId] = res
                        }
                    },
                    onFailure = { err ->
                        lastError = err.message ?: "云端请求失败"
                    }
                )
            }
        }

        CloudBatchOutcome(
            updatedByMediaId = combinedResults,
            skippedPrivateCount = privateCount,
            errorMessage = if (combinedResults.isEmpty()) lastError else null
        )
    }

    /**
     * Packs up to 16 non-private uncategorized/pending photos into a 4x4 contact sheet and
     * asks the vision LLM to propose 1-3 concise new Chinese categories with assignments.
     */
    suspend fun proposeNewCategories(
        context: Context,
        config: CloudConfig,
        photos: List<PhotoEntity>,
        existingMainCategories: List<String>
    ): CloudClusterOutcome = withContext(Dispatchers.IO) {
        if (!config.isConfigured) {
            return@withContext CloudClusterOutcome(emptyList(), 0, 0, "请先在智能识别中配置 API Key")
        }

        val privateCount = photos.count { it.isPrivateLocalOnly }
        val eligible = photos.filter { !it.isPrivateLocalOnly }.take(ContactSheetBuilder.MAX_BATCH_SIZE)
        if (eligible.isEmpty()) {
            return@withContext CloudClusterOutcome(emptyList(), privateCount, 0, "当前没有可参与聚类的非隐私待整理照片")
        }

        val slotItems = eligible.mapIndexed { idx, photo ->
            ContactSheetBuilder.ContactSheetItem(
                slotNumber = idx + 1,
                mediaId = photo.mediaId,
                filePath = photo.filePath,
                contentUri = photo.contentUri
            )
        }

        val sheet = ContactSheetBuilder.build(context, slotItems, ContactSheetMode.GRID_4X4)
            ?: return@withContext CloudClusterOutcome(emptyList(), privateCount, 0, "图片准备失败，请重试")

        val systemPrompt = CloudContactSheetParser.buildAutoClusterSystemPrompt(existingMainCategories)
        val descriptors = eligible.mapIndexed { idx, photo ->
            SlotPromptDescriptor(
                slotNumber = idx + 1,
                isScreenshot = RuleClassifier.analyze(photo.fileName, photo.filePath).isScreenshot,
                rawOcrText = photo.ocrText
            )
        }
        val ocrSummaryLines = descriptors.mapNotNull { d ->
            val excerpt = OcrPrivacyRedactor.redactForCloudPrompt(d.rawOcrText, maxChars = 100)
            if (excerpt.isEmpty()) null else "#%02d [%s] %s".format(d.slotNumber, if (d.isScreenshot) "截屏" else "照片", excerpt)
        }
        val userHint = buildString {
            append("这张拼图共有 ${slotItems.size} 张待整理照片（#01 到 #%02d），请为其中主题相近的照片提议 1~3 个中文新分类并列出对应编号。".format(slotItems.size))
            if (ocrSummaryLines.isNotEmpty()) {
                append("\n")
                append(ocrSummaryLines.joinToString("\n"))
            }
        }

        executeVisionRequest(config, systemPrompt, userHint, sheet.jpegBase64).fold(
            onSuccess = { content ->
                val rawProposals = CloudContactSheetParser.parseClusterProposals(content, maxSlots = slotItems.size)
                val slotToMedia = slotItems.associate { it.slotNumber to it.mediaId }
                val hydrated = rawProposals.mapNotNull { p ->
                    val ids = p.slotNumbers.mapNotNull { slotToMedia[it] }.distinct()
                    if (ids.isEmpty()) null else p.copy(mediaIds = ids)
                }
                CloudClusterOutcome(
                    proposals = hydrated,
                    skippedPrivateCount = privateCount,
                    analyzedCount = slotItems.size,
                    errorMessage = if (hydrated.isEmpty()) "AI 未发现明显的新分类聚类，可尝试继续使用现有分类" else null
                )
            },
            onFailure = { err ->
                CloudClusterOutcome(emptyList(), privateCount, slotItems.size, err.message ?: "AI 聚类请求失败")
            }
        )
    }

    private fun executeVisionRequest(
        config: CloudConfig,
        systemPrompt: String,
        userHint: String,
        jpegBase64: String
    ): Result<String> {
        val requestPayload = buildJsonObject {
            put("model", config.model.trim())
            put("temperature", 0.15)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray {
                        add(buildJsonObject {
                            put("type", "text")
                            put("text", userHint)
                        })
                        add(buildJsonObject {
                            put("type", "image_url")
                            put("image_url", buildJsonObject {
                                put("url", "data:image/jpeg;base64,$jpegBase64")
                            })
                        })
                    })
                })
            })
        }.toString()

        val endpoint = CloudConfigValidator.normalizeEndpointUrl(config.baseUrl)
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(requestPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return runCatching {
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val parsedErr = CloudContactSheetParser.parseConnectionTestResponse(resp.code, body)
                    error(parsedErr.message)
                }
                val root = json.parseToJsonElement(body).jsonObject
                root["choices"]
                    ?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("message")
                    ?.jsonObject?.get("content")
                    ?.jsonPrimitive?.contentOrNull
                    .orEmpty()
            }
        }
    }

    companion object {
        fun partitionByContactSheetMode(
            photos: List<PhotoEntity>
        ): List<Pair<ContactSheetMode, List<PhotoEntity>>> {
            val grouped = photos.groupBy { ContactSheetBuilder.selectMode(it) }
            return listOf(
                ContactSheetMode.GRID_4X4,
                ContactSheetMode.GRID_2X2,
                ContactSheetMode.SINGLE
            ).mapNotNull { mode ->
                val list = grouped[mode]
                if (list.isNullOrEmpty()) null else mode to list
            }
        }

        // Real 16x16 warm-terracotta PNG encoded as Base64 for real multimodal connectivity checks.
        const val TEST_PING_PNG_16X16_BASE64 =
            "iVBORw0KGgoAAAANSUhEUgAAABAAAAAQCAYAAAAf8/9hAAAAAXNSR0IArs4c6QAAAARnQU1BAACxjwv8YQUAAAAJcEhZcwAADsMAAA7DAcdvqGQAAAAdSURBVDhPY9iR7f2fEsyALkAqHjVg1IBRAwaLAQBbc20ffYKymgAAAABJRU5ErkJggg=="

        fun buildVisionTestPayload(model: String): String {
            return buildJsonObject {
                put("model", model.trim())
                put("max_tokens", 8)
                put("temperature", 0.0)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", buildJsonArray {
                            add(buildJsonObject {
                                put("type", "image_url")
                                put("image_url", buildJsonObject {
                                    put("url", "data:image/png;base64,$TEST_PING_PNG_16X16_BASE64")
                                })
                            })
                            add(buildJsonObject {
                                put("type", "text")
                                put("text", "回复OK")
                            })
                        })
                    })
                })
            }.toString()
        }
    }
}
