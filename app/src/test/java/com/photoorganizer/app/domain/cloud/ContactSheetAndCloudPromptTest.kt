package com.photoorganizer.app.domain.cloud

import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.domain.classifier.CategoryRule
import com.photoorganizer.app.domain.classifier.DefaultCategories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactSheetAndCloudPromptTest {

    private fun photo(
        id: Long,
        fileName: String,
        filePath: String,
        width: Int,
        height: Int,
        ocrText: String = ""
    ) = PhotoEntity(
        mediaId = id,
        filePath = filePath,
        contentUri = "content://media/external/images/media/$id",
        fileName = fileName,
        folderPath = "DCIM/Screenshots",
        fileSize = 300_000L,
        width = width,
        height = height,
        dateAddedSec = id,
        dateModifiedSec = id,
        dateTakenMs = id * 1000L,
        mimeType = "image/jpeg",
        mainCategory = "未分类",
        subCategory = "",
        confidence = 0.35f,
        classificationSource = "LOCAL_AI",
        classificationReason = "",
        ocrText = ocrText
    )

    @Test
    fun selectsDynamicContactSheetModesAccurately() {
        // Normal camera photo, low OCR, 4:3 -> GRID_4X4
        assertEquals(
            ContactSheetMode.GRID_4X4,
            ContactSheetBuilder.selectMode(isScreenshot = false, ocrTextLength = 5, width = 3000, height = 4000)
        )

        // Screenshot -> GRID_2X2 (even with short OCR)
        assertEquals(
            ContactSheetMode.GRID_2X2,
            ContactSheetBuilder.selectMode(isScreenshot = true, ocrTextLength = 10, width = 1080, height = 2400)
        )

        // Text-dense non-screenshot (ocr >= 20) -> GRID_2X2
        assertEquals(
            ContactSheetMode.GRID_2X2,
            ContactSheetBuilder.selectMode(isScreenshot = false, ocrTextLength = 35, width = 1200, height = 1600)
        )

        // Tall photo (1.8 <= ratio <= 2.5) -> GRID_2X2
        assertEquals(
            ContactSheetMode.GRID_2X2,
            ContactSheetBuilder.selectMode(isScreenshot = false, ocrTextLength = 0, width = 1080, height = 2160)
        )

        // Ultra-long scrolling screenshot (ratio > 2.5) -> SINGLE
        assertEquals(
            ContactSheetMode.SINGLE,
            ContactSheetBuilder.selectMode(isScreenshot = true, ocrTextLength = 400, width = 1080, height = 3600)
        )
    }

    @Test
    fun aspectFitPreservesFullHeightOfTallScreenshotWithoutCropping() {
        // Tall 1080x2400 screenshot inside 720x720 tile (GRID_2X2)
        val fit = ContactSheetBuilder.computeAspectFitRect(
            srcWidth = 1080,
            srcHeight = 2400,
            dstLeft = 0f,
            dstTop = 0f,
            dstWidth = 720f,
            dstHeight = 720f
        )
        // Entire vertical span fits from top=0 to bottom=720 (0% top/bottom crop)
        assertEquals(0f, fit.top, 0.01f)
        assertEquals(720f, fit.bottom, 0.01f)
        // Aspect ratio preserved: width = 720 * (1080/2400) = 324, centered horizontally
        assertEquals(324f, fit.width, 0.1f)
        assertEquals(198f, fit.left, 0.1f)
        assertEquals(522f, fit.right, 0.1f)
    }

    @Test
    fun userPromptInjectsRedactedOcrAndCleanTypeCuesWithoutPathsOrPii() {
        val prompt = CloudContactSheetParser.buildUserPrompt(
            mode = ContactSheetMode.GRID_2X2,
            descriptors = listOf(
                SlotPromptDescriptor(
                    slotNumber = 1,
                    isScreenshot = true,
                    rawOcrText = "招商银行转账 实付 ¥1,520.00 卡号 6225 8801 2345 6789 手机号 13812345678 验证码 998877"
                ),
                SlotPromptDescriptor(
                    slotNumber = 2,
                    isScreenshot = false,
                    rawOcrText = ""
                )
            )
        )

        assertTrue(prompt.contains("#01 [截屏] 文字摘要："))
        assertTrue(prompt.contains("#02 [照片]"))
        assertTrue(prompt.contains(OcrPrivacyRedactor.TOKEN_AMOUNT))
        assertTrue(prompt.contains(OcrPrivacyRedactor.TOKEN_BANK_CARD))
        assertTrue(prompt.contains(OcrPrivacyRedactor.TOKEN_PHONE))
        assertTrue(prompt.contains(OcrPrivacyRedactor.TOKEN_OTP))
        assertFalse(prompt.contains("1,520.00"))
        assertFalse(prompt.contains("6225"))
        assertFalse(prompt.contains("13812345678"))
        assertFalse(prompt.contains("998877"))
        assertFalse(prompt.contains("/storage/"))
        assertFalse(prompt.contains("com."))
    }

    @Test
    fun partitionsMixedPhotosByContactSheetModeAndRejectsHallucinatedCategories() {
        val normalPhoto = photo(1, "IMG_001.jpg", "/storage/emulated/0/DCIM/Camera/IMG_001.jpg", 3000, 4000, "")
        val screenshot = photo(2, "Screenshot_2025-04-01-12-00-00_com.tencent.mm.png", "/storage/emulated/0/DCIM/Screenshots/Screenshot_2025-04-01-12-00-00_com.tencent.mm.png", 1080, 2340, "聊天记录")
        val longScroll = photo(3, "Screenshot_2025-04-01-12-05-00_com.xingin.xhs.png", "/storage/emulated/0/DCIM/Screenshots/Screenshot_2025-04-01-12-05-00_com.xingin.xhs.png", 1080, 4200, "长图攻略")

        val partitioned = CloudVisionClient.partitionByContactSheetMode(listOf(longScroll, normalPhoto, screenshot))
            .toMap()
        assertEquals(listOf(1L), partitioned[ContactSheetMode.GRID_4X4]?.map { it.mediaId })
        assertEquals(listOf(2L), partitioned[ContactSheetMode.GRID_2X2]?.map { it.mediaId })
        assertEquals(listOf(3L), partitioned[ContactSheetMode.SINGLE]?.map { it.mediaId })

        val disabledRule = CategoryRule(
            id = "disabled_test",
            mainCategory = "已停用相册",
            subCategory = "已停用相册",
            mainOrder = 99,
            subOrder = 1,
            keywords = emptyList(),
            isEnabled = false
        )
        val raw = """
            {"results":[
              {"slot":"#01","category":"编造的幻觉分类","subTag":"测试","confidence":0.99},
              {"slot":"#02","category":"未分类","subTag":"其他","confidence":0.95},
              {"slot":"#03","category":"已停用相册","subTag":"测试","confidence":0.95},
              {"slot":"#04","category":"游戏记录与美图","subTag":"角色美图","confidence":0.91}
            ]}
        """.trimIndent()
        val parsed = CloudContactSheetParser.parse(raw, DefaultCategories.DEFAULT_RULES + disabledRule, maxSlots = 4)
        assertEquals(1, parsed.size)
        assertEquals(4, parsed.first().slotNumber)
        assertEquals("游戏记录与美图", parsed.first().mainCategory)
    }
}
