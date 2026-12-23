package com.photoorganizer.app.domain.cloud

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudConfigValidationAndVisionPingTest {

    @Test
    fun normalizesEndpointUrlWithoutDuplicatingChatCompletions() {
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            CloudConfigValidator.normalizeEndpointUrl("https://api.example.com/v1")
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            CloudConfigValidator.normalizeEndpointUrl("  https://api.example.com/v1///  ")
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            CloudConfigValidator.normalizeEndpointUrl("https://api.example.com/v1/chat/completions")
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            CloudConfigValidator.normalizeEndpointUrl("https://api.example.com/v1/chat/completions/")
        )
        assertEquals("", CloudConfigValidator.normalizeEndpointUrl("   "))
    }

    @Test
    fun visionTestConnectionPayloadIncludesRealBase64ImageUrlPart() {
        val rawPayload = CloudVisionClient.buildVisionTestPayload("qwen-vl-plus")
        val root = Json.parseToJsonElement(rawPayload).jsonObject

        assertEquals("qwen-vl-plus", root["model"]?.jsonPrimitive?.content)
        val firstMessage = root["messages"]!!.jsonArray.first().jsonObject
        val contentParts = firstMessage["content"]!!.jsonArray
        assertTrue(contentParts.size >= 2)

        val imagePart = contentParts.firstOrNull {
            it.jsonObject["type"]?.jsonPrimitive?.content == "image_url"
        }?.jsonObject
        assertNotNull(imagePart)
        val imageUrl = imagePart!!["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content
        assertTrue(imageUrl.startsWith("data:image/png;base64,"))
        assertTrue(imageUrl.length > 80)

        val textPart = contentParts.firstOrNull {
            it.jsonObject["type"]?.jsonPrimitive?.content == "text"
        }?.jsonObject
        assertNotNull(textPart)
        assertEquals("回复OK", textPart!!["text"]?.jsonPrimitive?.content)
    }

    @Test
    fun detectsTextOnlyModelsAndAllowsVisionModels() {
        val blockedModels = listOf(
            "deepseek-chat",
            "deepseek-reasoner",
            "deepseek-v3",
            "deepseek-r1",
            "deepseek/deepseek-chat",
            "qwen-turbo",
            "qwen-plus",
            "qwen-max",
            "glm-4-flash",
            "glm-4-plus",
            "gpt-3.5-turbo",
            "o1-mini"
        )
        for (model in blockedModels) {
            val warning = CloudConfigValidator.detectTextOnlyModel(model)
            assertNotNull("Expected text-only warning for $model", warning)
            assertTrue(warning!!.contains("纯文本模型"))
        }

        val allowedModels = listOf(
            "qwen-vl-plus",
            "qwen2.5-vl-72b-instruct",
            "gpt-4o-mini",
            "gpt-4o",
            "glm-4v-flash",
            "doubao-1-5-vision-pro-32k-250115",
            "gemini-2.0-flash"
        )
        for (model in allowedModels) {
            assertNull("Expected vision model to be allowed: $model", CloudConfigValidator.detectTextOnlyModel(model))
        }
    }

    @Test
    fun detectsKeyPrefixAndPresetMismatchesAndClearsCustomPresetDefaults() {
        // Mismatches
        assertNotNull(
            CloudConfigValidator.detectKeyPresetMismatch(
                CloudProviderPreset.DASHSCOPE.id,
                "AIzaSyDummyGeminiKey123456"
            )
        )
        assertNotNull(
            CloudConfigValidator.detectKeyPresetMismatch(
                CloudProviderPreset.ARK.id,
                "sk-ant-api03-dummykey12345"
            )
        )
        assertNotNull(
            CloudConfigValidator.detectKeyPresetMismatch(
                CloudProviderPreset.GLM.id,
                "sk-or-v1-dummyopenrouterkey"
            )
        )
        assertNotNull(
            CloudConfigValidator.detectKeyPresetMismatch(
                CloudProviderPreset.GEMINI.id,
                "sk-1234567890abcdef"
            )
        )

        // Valid pairings
        assertNull(
            CloudConfigValidator.detectKeyPresetMismatch(
                CloudProviderPreset.GEMINI.id,
                "AIzaSyDummyGeminiKey123456"
            )
        )
        assertNull(
            CloudConfigValidator.detectKeyPresetMismatch(
                CloudProviderPreset.CUSTOM.id,
                "sk-or-v1-dummyopenrouterkey"
            )
        )
        assertNull(
            CloudConfigValidator.detectKeyPresetMismatch(
                CloudProviderPreset.DASHSCOPE.id,
                "sk-1234567890abcdef"
            )
        )

        // Custom preset must NOT prefill OpenAI defaults
        assertEquals("", CloudProviderPreset.CUSTOM.defaultBaseUrl)
        assertEquals("", CloudProviderPreset.CUSTOM.defaultModel)
    }

    @Test
    fun mapsHttpErrorsIncluding400ImageUnsupportedAndRedactsKeys() {
        val imageUnsupported = CloudContactSheetParser.parseConnectionTestResponse(
            httpCode = 400,
            responseBody = """{"error":{"message":"Failed to deserialize the JSON body: unknown variant `image_url`, expected `text`"}}"""
        )
        assertFalse(imageUnsupported.success)
        assertEquals(400, imageUnsupported.httpCode)
        assertTrue(imageUnsupported.message.contains("不支持图片识别"))

        val auth401 = CloudContactSheetParser.parseConnectionTestResponse(
            httpCode = 401,
            responseBody = """{"error":{"message":"Invalid API key sk-secret1234567890"}}"""
        )
        assertFalse(auth401.success)
        assertTrue(auth401.message.contains("认证失败"))
        assertTrue(auth401.message.contains("服务商不匹配"))
        assertFalse(auth401.message.contains("sk-secret1234567890"))

        val auth403 = CloudContactSheetParser.parseConnectionTestResponse(
            httpCode = 403,
            responseBody = """{"error":{"message":"Forbidden"}}"""
        )
        assertFalse(auth403.success)
        assertTrue(auth403.message.contains("认证失败"))

        val notFound404 = CloudContactSheetParser.parseConnectionTestResponse(
            httpCode = 404,
            responseBody = """{"error":{"message":"Model not found"}}"""
        )
        assertFalse(notFound404.success)
        assertTrue(notFound404.message.contains("接口地址或模型名不存在"))
        assertTrue(notFound404.message.contains("404"))

        val rateLimited429 = CloudContactSheetParser.parseConnectionTestResponse(
            httpCode = 429,
            responseBody = """{"error":{"message":"Rate limit reached"}}"""
        )
        assertFalse(rateLimited429.success)
        assertTrue(rateLimited429.message.contains("限流") || rateLimited429.message.contains("余额"))

        val ok200 = CloudContactSheetParser.parseConnectionTestResponse(
            httpCode = 200,
            responseBody = """{"choices":[{"message":{"content":"OK"}}]}"""
        )
        assertTrue(ok200.success)
        assertEquals(200, ok200.httpCode)
    }
}
