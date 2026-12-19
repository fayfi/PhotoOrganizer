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
                  "mainCategory": "游戏记录与美图",
                  "subCategory": "逆水寒_外观图鉴攻略",
                  "confidence": 0.92,
                  "reason": "古风时装外观染色攻略图"
                },
                {
                  "slot": "#02",
                  "mainCategory": "旅游美食与休闲阅读",
                  "subCategory": "美食与菜谱",
                  "confidence": 0.89,
                  "reason": "火锅与甜品探店照"
                },
                {
                  "slot": "#16",
                  "mainCategory": "插画壁纸与修图素材",
                  "subCategory": "表情包与搞笑段子",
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
        assertEquals("游戏记录与美图", parsed[0].mainCategory)
        assertEquals("逆水寒_外观图鉴攻略", parsed[0].subCategory)
        assertEquals(0.92f, parsed[0].confidence, 0.001f)

        assertEquals(2, parsed[1].slotNumber)
        assertEquals("美食与菜谱", parsed[1].subCategory)

        assertEquals(16, parsed[2].slotNumber)
        assertEquals("表情包与搞笑段子", parsed[2].subCategory)
    }

    @Test
    fun handlesRawArrayRecoversSubCategoryAndDropsInvalidOrDuplicateSlots() {
        val raw = """
            [
              {"id": 1, "main_category": "错误的父类名", "sub_category": "猫咪萌宠", "score": 0.91},
              {"id": 1, "main_category": "网文写作干货", "sub_category": "网文创作方法与教程", "score": 0.80},
              {"id": 2, "main_category": "学习笔记与AI产品干货", "sub_category": "不存在的子类", "score": 0.78},
              {"id": 3, "main_category": "完全编造的类", "sub_category": "完全编造的子类", "score": 0.99},
              {"id": 17, "main_category": "网文写作干货", "sub_category": "网文创作方法与教程", "score": 0.95}
            ]
        """.trimIndent()

        val parsed = CloudContactSheetParser.parse(raw, DefaultCategories.DEFAULT_RULES, maxSlots = 16)
        assertEquals(2, parsed.size)

        // Slot #1 recovered mainCategory from valid subCategory
        assertEquals(1, parsed[0].slotNumber)
        assertEquals("个人生活与宠物", parsed[0].mainCategory)
        assertEquals("猫咪萌宠", parsed[0].subCategory)

        // Slot #2 fell back to first subcategory of valid mainCategory
        assertEquals(2, parsed[1].slotNumber)
        assertEquals("学习笔记与AI产品干货", parsed[1].mainCategory)
        assertEquals("AI与产品学习", parsed[1].subCategory)
    }

    @Test
    fun returnsEmptyListOnMalformedContent() {
        assertTrue(CloudContactSheetParser.parse("", DefaultCategories.DEFAULT_RULES).isEmpty())
        assertTrue(CloudContactSheetParser.parse("not json at all", DefaultCategories.DEFAULT_RULES).isEmpty())
        assertTrue(CloudContactSheetParser.parse("{\"results\": \"bad\"}", DefaultCategories.DEFAULT_RULES).isEmpty())
    }
}
