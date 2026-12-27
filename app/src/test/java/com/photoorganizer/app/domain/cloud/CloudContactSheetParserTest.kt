package com.photoorganizer.app.domain.cloud

import com.photoorganizer.app.domain.classifier.DefaultCategories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudContactSheetParserTest {

    @Test
    fun parsesMarkdownFencedJsonWrapperWithSlotLabels() {
        val raw = """
            好的，这是 4x4 拼图的分类结果：
            ```json
            {
              "results": [
                {
                  "slot": "#01",
                  "mainCategory": "聊天与截图",
                  "subTag": "游戏截图",
                  "confidence": 0.92,
                  "reason": "古风游戏外观界面截图"
                },
                {
                  "slot": "#02",
                  "mainCategory": "风景与美食",
                  "subTag": "美食探店",
                  "confidence": 0.89,
                  "reason": "火锅与甜品探店照"
                },
                {
                  "slot": "#16",
                  "mainCategory": "壁纸与素材",
                  "subTag": "表情包",
                  "confidence": 0.84,
                  "reason": "熊猫头搞笑配字"
                }
              ]
            }
            ```
        """.trimIndent()

        val parsed = CloudContactSheetParser.parse(raw, DefaultCategories.DEFAULT_RULES)
        assertEquals(3, parsed.size)
        assertEquals(1, parsed[0].slotNumber)
        assertEquals("聊天与截图", parsed[0].mainCategory)
        assertEquals("游戏截图", parsed[0].subCategory)
        assertEquals(0.92f, parsed[0].confidence, 0.001f)

        assertEquals(2, parsed[1].slotNumber)
        assertEquals("风景与美食", parsed[1].mainCategory)
        assertEquals("美食探店", parsed[1].subCategory)

        assertEquals(16, parsed[2].slotNumber)
        assertEquals("壁纸与素材", parsed[2].mainCategory)
        assertEquals("表情包", parsed[2].subCategory)
    }

    @Test
    fun handlesRawArrayRecoversSubCategoryAndDropsInvalidOrDuplicateSlots() {
        val raw = """
            [
              {"id": 1, "main_category": "错误的父类名", "sub_category": "人像与日常", "score": 0.91},
              {"id": 1, "main_category": "笔记与资料", "sub_category": "笔记与资料", "score": 0.80},
              {"id": 2, "main_category": "笔记与资料", "sub_category": "不存在的子类", "score": 0.78},
              {"id": 3, "main_category": "完全编造的类", "sub_category": "完全编造的子类", "score": 0.99},
              {"id": 17, "main_category": "笔记与资料", "sub_category": "笔记与资料", "score": 0.95}
            ]
        """.trimIndent()

        val parsed = CloudContactSheetParser.parse(raw, DefaultCategories.DEFAULT_RULES, maxSlots = 16)
        assertEquals(2, parsed.size)

        // Slot #1 recovered mainCategory from valid subCategory
        assertEquals(1, parsed[0].slotNumber)
        assertEquals("人像与日常", parsed[0].mainCategory)
        assertEquals("人像与日常", parsed[0].subCategory)

        // Slot #2 fell back to default subcategory of valid mainCategory
        assertEquals(2, parsed[1].slotNumber)
        assertEquals("笔记与资料", parsed[1].mainCategory)
        assertEquals("笔记与资料", parsed[1].subCategory)
    }

    @Test
    fun returnsEmptyListOnMalformedContent() {
        assertTrue(CloudContactSheetParser.parse("", DefaultCategories.DEFAULT_RULES).isEmpty())
        assertTrue(CloudContactSheetParser.parse("not json at all", DefaultCategories.DEFAULT_RULES).isEmpty())
        assertTrue(CloudContactSheetParser.parse("{\"results\": \"bad\"}", DefaultCategories.DEFAULT_RULES).isEmpty())
    }
}
