package com.photoorganizer.app.domain.classifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridClassifierTest {

    @Test
    fun routesGameAndRecruitmentScreenshotsToGenericDefaultOrOptionalScenePacks() {
        val gameInput = ClassificationInput(
            fileName = "Screenshot_2025-04-12-20-10-00-111_com.netease.nshm.jpg",
            filePath = "/storage/emulated/0/DCIM/Screenshots/Screenshot_2025-04-12-20-10-00-111_com.netease.nshm.jpg",
            ocrText = "装扮站 绝美捏脸数据 染发 发型对比 导入捏脸码"
        )
        // With generic 6-category defaults -> falls back cleanly to 聊天与截图
        val genericGame = HybridClassifier.classify(gameInput, DefaultCategories.DEFAULT_RULES)
        assertEquals("聊天与截图", genericGame.mainCategory)
        assertTrue(genericGame.confidence >= 0.85f)
        assertFalse(genericGame.isPrivateLocalOnly)

        // When optional GAMING_ACG scene pack is enabled -> routes to 游戏记录
        val packGame = HybridClassifier.classify(gameInput, CategoryPresetPack.GAMING_ACG.rules())
        assertEquals("游戏记录", packGame.mainCategory)
        assertTrue(packGame.confidence >= 0.85f)
    }

    @Test
    fun classifiesPetsAndFoodUsingMlKitVisualLabelsUnderGenericTaxonomy() {
        val petResult = HybridClassifier.classify(
            ClassificationInput(
                fileName = "IMG_20250502_090000.jpg",
                filePath = "/storage/emulated/0/DCIM/Camera/IMG_20250502_090000.jpg",
                imageLabels = listOf("Cat", "Kitten", "Whiskers", "Pet"),
                hasCameraExif = true
            )
        )
        assertEquals("人像与日常", petResult.mainCategory)
        assertFalse(petResult.isPrivateLocalOnly)

        val foodResult = HybridClassifier.classify(
            ClassificationInput(
                fileName = "IMG_20250502_123000.jpg",
                filePath = "/storage/emulated/0/DCIM/Camera/IMG_20250502_123000.jpg",
                imageLabels = listOf("Food", "Coffee", "Dessert", "Cake"),
                hasCameraExif = true
            )
        )
        assertEquals("风景与美食", foodResult.mainCategory)
    }

    @Test
    fun privacyShieldFlagsSensitiveIdReceiptsAndResumeImages() {
        val idCardResult = HybridClassifier.classify(
            ClassificationInput(
                fileName = "IMG_20250101_0001.jpg",
                filePath = "/storage/emulated/0/DCIM/Camera/IMG_20250101_0001.jpg",
                ocrText = "中华人民共和国居民身份证 公民身份号码 11010119980512123X 签发机关"
            ),
            privacyShieldEnabled = true
        )
        assertEquals("票据与证件", idCardResult.mainCategory)
        assertTrue(idCardResult.isPrivateLocalOnly)
        assertTrue(!idCardResult.privacyReason.isNullOrBlank())

        val resumeResult = HybridClassifier.classify(
            ClassificationInput(
                fileName = "my_cv.png",
                filePath = "/storage/emulated/0/Pictures/my_cv.png",
                ocrText = "个人简历 教育背景 工作经历 项目经验 产品经理"
            ),
            privacyShieldEnabled = true
        )
        assertEquals("笔记与资料", resumeResult.mainCategory)
        assertTrue(resumeResult.isPrivateLocalOnly)

        val shieldOffResult = HybridClassifier.classify(
            ClassificationInput(
                fileName = "my_cv.png",
                filePath = "/storage/emulated/0/Pictures/my_cv.png",
                ocrText = "个人简历 教育背景 工作经历"
            ),
            privacyShieldEnabled = false
        )
        assertFalse(shieldOffResult.isPrivateLocalOnly)
    }

    @Test
    fun respectsUserCustomCategoryKeywords() {
        val customRule = CategoryRule(
            id = "custom_fuxian",
            mainCategory = "风景与美食",
            subCategory = "云南自驾专属",
            mainOrder = 2,
            subOrder = 99,
            keywords = listOf("抚仙湖环湖", "玉溪民宿", "澄江铜锅鱼"),
            isUserCustom = true
        )
        val rules = DefaultCategories.DEFAULT_RULES + customRule

        val res = HybridClassifier.classify(
            input = ClassificationInput(
                fileName = "Camera_XHS_999.jpg",
                filePath = "/storage/emulated/0/Pictures/Camera_XHS_999.jpg",
                ocrText = "周末去抚仙湖环湖，订了玉溪民宿，晚上吃澄江铜锅鱼！"
            ),
            rules = rules
        )
        assertEquals("风景与美食", res.mainCategory)
        assertEquals("云南自驾专属", res.subCategory)
        assertTrue(res.confidence >= 0.85f)
    }

    @Test
    fun cjkTokenizerBuildsBigramsForChineseSubstringSearch() {
        val tokens = CjkTokenizer.buildSearchTokens("云南抚仙湖3日旅游攻略 面经总结 AI PRD")
        assertTrue(tokens.contains("抚仙"))
        assertTrue(tokens.contains("仙湖"))
        assertTrue(tokens.contains("面经"))
        assertTrue(tokens.contains("ai"))
        assertTrue(tokens.contains("prd"))

        val ftsQuery = CjkTokenizer.buildFtsQuery("抚仙湖")
        assertEquals("抚仙 AND 仙湖", ftsQuery)
    }

    @Test
    fun mlKitRealLabelConfidenceWeightsHighConfidenceHigherThanWeakConfidence() {
        val highConfResult = HybridClassifier.classify(
            ClassificationInput(
                fileName = "IMG_20250610_100001.jpg",
                filePath = "/storage/emulated/0/DCIM/Camera/IMG_20250610_100001.jpg",
                labeledTags = listOf(
                    LabeledTag("Cat", 0.94f),
                    LabeledTag("Kitten", 0.90f)
                )
            )
        )
        val weakConfResult = HybridClassifier.classify(
            ClassificationInput(
                fileName = "IMG_20250610_100002.jpg",
                filePath = "/storage/emulated/0/DCIM/Camera/IMG_20250610_100002.jpg",
                labeledTags = listOf(
                    LabeledTag("Cat", 0.56f),
                    LabeledTag("Kitten", 0.56f)
                )
            )
        )

        assertEquals("人像与日常", highConfResult.mainCategory)
        assertTrue(
            "Expected high-confidence labels (${highConfResult.confidence}) > weak-confidence labels (${weakConfResult.confidence})",
            highConfResult.confidence > weakConfResult.confidence + 0.08f
        )
    }

    @Test
    fun dedicatedAppPackageAndCompetingCategoryMarginCalibrateConfidence() {
        // With optional CAREER_STUDY pack enabled, BOSS直聘 AI PM JD stays in 求职招聘
        val bossAiJd = HybridClassifier.classify(
            ClassificationInput(
                fileName = "Screenshot_2026-04-03-21-28-53-699_com.hpbr.bosszhipin.jpg",
                filePath = "/storage/emulated/0/DCIM/Screenshots/Screenshot_2026-04-03-21-28-53-699_com.hpbr.bosszhipin.jpg",
                ocrText = "AI产品经理 LLM Prompt 提示词 算法 岗位职责 HR 双休"
            ),
            rules = CategoryPresetPack.CAREER_STUDY.rules()
        )
        assertEquals("求职招聘", bossAiJd.mainCategory)
        assertTrue(bossAiJd.confidence >= 0.70f)

        // With generic 6-category defaults, BOSS直聘 screenshot routes cleanly to 聊天与截图
        val genericBoss = HybridClassifier.classify(
            ClassificationInput(
                fileName = "Screenshot_2026-04-03-21-28-53-699_com.hpbr.bosszhipin.jpg",
                filePath = "/storage/emulated/0/DCIM/Screenshots/Screenshot_2026-04-03-21-28-53-699_com.hpbr.bosszhipin.jpg",
                ocrText = "职位详情 招聘 薪资 双休 五险一金 HR"
            ),
            rules = DefaultCategories.DEFAULT_RULES
        )
        assertEquals("聊天与截图", genericBoss.mainCategory)

        // Ambiguous cross-topic Xiaohongshu note (hits both AI & Learning and Career without dedicated package)
        val ambiguousNote = HybridClassifier.classify(
            ClassificationInput(
                fileName = "Screenshot_2026-06-01-11-55-48-210_com.xingin.xhs.jpg",
                filePath = "/storage/emulated/0/DCIM/Screenshots/Screenshot_2026-06-01-11-55-48-210_com.xingin.xhs.jpg",
                ocrText = "AI Agent 产品经理 简历 面经 项目经验"
            ),
            rules = CategoryPresetPack.CAREER_STUDY.rules()
        )
        assertTrue(
            "Expected competing-category margin penalty to keep confidence <= 0.76, got ${ambiguousNote.confidence}",
            ambiguousNote.confidence <= 0.76f
        )
    }
}
