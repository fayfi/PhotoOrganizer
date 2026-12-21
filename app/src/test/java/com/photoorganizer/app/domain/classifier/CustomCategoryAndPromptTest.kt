package com.photoorganizer.app.domain.classifier

import com.photoorganizer.app.domain.cloud.CloudContactSheetParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomCategoryAndPromptTest {

    @Test
    fun matchesCustomCategoryByDescriptionTokensAndInferredVisualLabels() {
        val decorRule = CategoryRule(
            id = "custom_decor",
            mainCategory = "装修灵感",
            subCategory = "装修灵感",
            mainOrder = 9,
            subOrder = 1,
            keywords = emptyList(),
            description = "软装、灯光、家具、瓷砖配色",
            isUserCustom = true,
            isEnabled = true
        )
        val rules = DefaultCategories.GENERAL_MINIMAL_RULES + decorRule

        // 1. Offline OCR match from custom description alone
        val ocrMatch = HybridClassifier.classify(
            input = ClassificationInput(
                fileName = "Camera_XHS_20250601.jpg",
                filePath = "/storage/emulated/0/Pictures/RedBook/Camera_XHS_20250601.jpg",
                ocrText = "客厅软装搭配指南 暖色调灯光与哑光瓷砖配色分享"
            ),
            rules = rules
        )
        assertEquals("装修灵感", ocrMatch.mainCategory)
        assertEquals("装修灵感", ocrMatch.subCategory)
        assertTrue(ocrMatch.confidence >= 0.70f)

        // 2. Offline ML Kit visual label match inferred from Chinese description ("家具/灯光")
        val visualMatch = HybridClassifier.classify(
            input = ClassificationInput(
                fileName = "IMG_20250601_120000.jpg",
                filePath = "/storage/emulated/0/DCIM/Camera/IMG_20250601_120000.jpg",
                imageLabels = listOf("Furniture", "Interior", "Lamp", "Room"),
                hasCameraExif = true
            ),
            rules = rules
        )
        assertEquals("装修灵感", visualMatch.mainCategory)
    }

    @Test
    fun injectsCustomCategoryDescriptionAndKeywordsIntoCloudSystemPrompt() {
        val customCoffee = CategoryRule(
            id = "custom_coffee",
            mainCategory = "咖啡探店",
            subCategory = "咖啡探店",
            mainOrder = 9,
            subOrder = 1,
            keywords = listOf("拿铁", "手冲", "拉花"),
            description = "独立咖啡馆环境、拿铁拉花与甜品打卡",
            isUserCustom = true,
            isEnabled = true
        )
        val disabledRule = CategoryRule(
            id = "disabled_cat",
            mainCategory = "已停用分类",
            subCategory = "已停用子类",
            mainOrder = 10,
            subOrder = 1,
            keywords = listOf("测试"),
            isEnabled = false
        )

        val prompt = CloudContactSheetParser.buildSystemPrompt(
            DefaultCategories.GENERAL_MINIMAL_RULES + customCoffee + disabledRule
        )

        assertTrue(prompt.contains("咖啡探店"))
        assertTrue(prompt.contains("独立咖啡馆环境、拿铁拉花与甜品打卡"))
        assertTrue(prompt.contains("拿铁"))
        assertFalse(prompt.contains("已停用分类"))
    }
}
