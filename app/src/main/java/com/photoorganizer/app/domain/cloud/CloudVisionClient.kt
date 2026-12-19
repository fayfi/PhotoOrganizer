package com.photoorganizer.app.domain.cloud

import android.content.Context
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.domain.classifier.CategoryRule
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

    suspend fun classifyBatch(
        context: Context,
        config: CloudConfig,
        photos: List<PhotoEntity>,
        activeRules: List<CategoryRule>
    ): CloudBatchOutcome = withContext(Dispatchers.IO) {
        if (!config.isReady) {
            return@withContext CloudBatchOutcome(emptyMap(), 0, "请先在设置中启用云端兜底并填写 API Key")
        }

        // Privacy Shield hard guard: never send private local-only images to cloud
        val privateCount = photos.count { it.isPrivateLocalOnly }
        val eligible = photos.filter { !it.isPrivateLocalOnly }.take(ContactSheetBuilder.MAX_BATCH_SIZE)
        if (eligible.isEmpty()) {
            return@withContext CloudBatchOutcome(emptyMap(), privateCount, null)
        }

        val slotItems = eligible.mapIndexed { idx, photo ->
            ContactSheetBuilder.ContactSheetItem(
                slotNumber = idx + 1,
                mediaId = photo.mediaId,
                filePath = photo.filePath,
                contentUri = photo.contentUri
            )
        }

        val sheet = ContactSheetBuilder.build(context, slotItems)
            ?: return@withContext CloudBatchOutcome(emptyMap(), privateCount, "生成 4x4 拼图失败")

        val systemPrompt = CloudContactSheetParser.buildSystemPrompt(activeRules)
        val userHint = buildString {
            append("这张 4x4 拼图包含 ${slotItems.size} 张图片（#01 到 #%02d）。".format(slotItems.size))
            append("请结合画面内容和文字，严格按 JSON 返回每个编号的分类结果。")
        }

        val requestPayload = buildJsonObject {
            put("model", config.model)
            put("temperature", 0.1)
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
                                put("url", "data:image/jpeg;base64,${sheet.jpegBase64}")
                            })
                        })
                    })
                })
            })
        }.toString()

        val endpoint = config.baseUrl.trimEnd('/') + "/chat/completions"
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(requestPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val responseResult = runCatching {
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("云端接口返回 HTTP ${resp.code}: ${body.take(200)}")
                }
                val root = json.parseToJsonElement(body).jsonObject
                val content = root["choices"]
                    ?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("message")
                    ?.jsonObject?.get("content")
                    ?.jsonPrimitive?.contentOrNull
                    .orEmpty()
                CloudContactSheetParser.parse(content, activeRules, maxSlots = slotItems.size)
            }
        }

        responseResult.fold(
            onSuccess = { parsedSlots ->
                val slotToMedia = slotItems.associate { it.slotNumber to it.mediaId }
                val mapped = parsedSlots.mapNotNull { res ->
                    val mediaId = slotToMedia[res.slotNumber] ?: return@mapNotNull null
                    mediaId to res
                }.toMap()
                CloudBatchOutcome(mapped, privateCount, null)
            },
            onFailure = { err ->
                CloudBatchOutcome(emptyMap(), privateCount, err.message ?: "云端请求失败")
            }
        )
    }
}
