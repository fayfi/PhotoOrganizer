package com.photoorganizer.app.domain.classifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicSubTagTest {

    @Test
    fun aggregatesNonBlankSubTagsSortedByCountDescending() {
        val rawTags = listOf(
            "猫咪特写",
            "",
            "   ",
            "实拍",
            "猫咪特写",
            "猫咪特写",
            "截屏",
            "实拍"
        )

        val aggregated = DynamicSubTagAggregator.aggregateTags(rawTags)

        assertEquals(
            listOf(
                SubTagCount("猫咪特写", 3),
                SubTagCount("实拍", 2),
                SubTagCount("截屏", 1)
            ),
            aggregated
        )
        assertTrue(DynamicSubTagAggregator.shouldShowChipBar("个人生活与宠物", aggregated))
    }

    @Test
    fun autoHidesChipBarWhenZeroOrSingleGenericTag() {
        val empty = DynamicSubTagAggregator.aggregateTags(listOf("", "   "))
        assertTrue(empty.isEmpty())
        assertFalse(DynamicSubTagAggregator.shouldShowChipBar("装修灵感", empty))

        val onlyGeneric = DynamicSubTagAggregator.aggregateTags(listOf("未分类", "未分类"))
        assertEquals(1, onlyGeneric.size)
        assertFalse(DynamicSubTagAggregator.shouldShowChipBar("装修灵感", onlyGeneric))

        val onlySameAsMain = DynamicSubTagAggregator.aggregateTags(listOf("装修灵感", "装修灵感"))
        assertFalse(DynamicSubTagAggregator.shouldShowChipBar("装修灵感", onlySameAsMain))

        val singleMeaningful = DynamicSubTagAggregator.aggregateTags(listOf("客厅配色", "客厅配色"))
        assertTrue(DynamicSubTagAggregator.shouldShowChipBar("装修灵感", singleMeaningful))
    }

    @Test
    fun derivesOfflineChineseSubTagsFromOnDeviceSignals() {
        val catResult = HybridClassifier.classify(
            ClassificationInput(
                fileName = "IMG_20250601_090000.jpg",
                filePath = "/storage/emulated/0/DCIM/Camera/IMG_20250601_090000.jpg",
                imageLabels = listOf("Cat", "Whiskers"),
                hasCameraExif = true
            )
        )
        assertEquals("猫咪", catResult.dynamicSubTag)

        val receiptResult = HybridClassifier.classify(
            ClassificationInput(
                fileName = "Screenshot_2025-06-01-12-00-00_com.tencent.mm.jpg",
                filePath = "/storage/emulated/0/DCIM/Screenshots/Screenshot_2025-06-01-12-00-00_com.tencent.mm.jpg",
                ocrText = "支付成功 交易单号 420000219820250601 电子发票"
            )
        )
        assertEquals("订单凭证", receiptResult.dynamicSubTag)

        val screenshotResult = HybridClassifier.classify(
            ClassificationInput(
                fileName = "Screenshot_2025-06-01-15-00-00_com.android.browser.png",
                filePath = "/storage/emulated/0/DCIM/Screenshots/Screenshot_2025-06-01-15-00-00_com.android.browser.png"
            )
        )
        assertEquals("截屏", screenshotResult.dynamicSubTag)

        val cameraResult = HybridClassifier.classify(
            ClassificationInput(
                fileName = "IMG_20250601_180000.jpg",
                filePath = "/storage/emulated/0/DCIM/Camera/IMG_20250601_180000.jpg",
                hasCameraExif = true
            )
        )
        assertEquals("实拍", cameraResult.dynamicSubTag)
    }
}
