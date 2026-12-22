package com.photoorganizer.app.domain.cloud

import com.photoorganizer.app.domain.classifier.CategoryRule
import com.photoorganizer.app.domain.classifier.DefaultCategories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudDynamicSubTagTest {

    @Test
    fun systemPromptRequestsConciseDynamicSubTagsForPresetAndCustomAlbums() {
        val customDecor = CategoryRule(
            id = "custom_decor",
            mainCategory = "装修灵感",
            subCategory = "装修灵感",
            mainOrder = 9,
            subOrder = 1,
            keywords = listOf("软装", "瓷砖", "灯光"),
            description = "客厅软装与灯光配色参考",
            isUserCustom = true,
            isEnabled = true
        )
        val prompt = CloudContactSheetParser.buildSystemPrompt(
            DefaultCategories.GENERAL_MINIMAL_RULES + customDecor
        )

        assertTrue(prompt.contains("subTag"))
        assertTrue(prompt.contains("2~4"))
        assertTrue(prompt.contains("装修灵感"))
        assertTrue(prompt.contains("客厅软装与灯光配色参考"))
    }

    @Test
    fun parsesDynamicSubTagsForCustomAndBuiltInCategories() {
        val customDecor = CategoryRule(
            id = "custom_decor",
            mainCategory = "装修灵感",
            subCategory = "装修灵感",
            mainOrder = 9,
            subOrder = 1,
            keywords = listOf("软装", "灯光"),
            description = "家装参考",
            isUserCustom = true,
            isEnabled = true
        )
        val customTravel = CategoryRule(
            id = "custom_travel",
            mainCategory = "旅行与日常",
            subCategory = "旅行与日常",
            mainOrder = 10,
            subOrder = 1,
            keywords = listOf("抚仙湖", "云南"),
            description = "旅行照片与路线",
            isUserCustom = true,
            isEnabled = true
        )
        val rules = DefaultCategories.DEFAULT_RULES + customDecor + customTravel

        val rawResponse = """
            ```json
            {
              "results": [
                {
                  "slot": "#01",
                  "category": "装修灵感",
                  "subTag": "客厅配色",
                  "confidence": 0.93,
                  "reason": "暖色调客厅软装配色"
                },
                {
                  "slot": "#02",
                  "category": "旅行与日常",
                  "subTag": "#抚仙湖路线#",
                  "confidence": 0.90,
                  "reason": "环湖景点攻略"
                },
                {
                  "slot": "#03",
                  "category": "个人生活与宠物",
                  "subTag": "猫咪特写",
                  "confidence": 0.95,
                  "reason": "橘猫近景特写"
                }
              ]
            }
            ```
        """.trimIndent()

        val parsed = CloudContactSheetParser.parse(rawResponse, rules)
        assertEquals(3, parsed.size)

        assertEquals(1, parsed[0].slotNumber)
        assertEquals("装修灵感", parsed[0].mainCategory)
        assertEquals("客厅配色", parsed[0].subCategory)

        assertEquals(2, parsed[1].slotNumber)
        assertEquals("旅行与日常", parsed[1].mainCategory)
        assertEquals("抚仙湖路线", parsed[1].subCategory)

        assertEquals(3, parsed[2].slotNumber)
        assertEquals("个人生活与宠物", parsed[2].mainCategory)
        assertEquals("猫咪特写", parsed[2].subCategory)
    }
}
