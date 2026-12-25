package com.photoorganizer.app.domain.triage

import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.data.db.ReviewStatus
import com.photoorganizer.app.domain.classifier.ClassificationSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TriageEngineTest {

    private fun samplePhoto(
        id: Long,
        main: String = "个人生活与宠物",
        sub: String = "猫咪萌宠",
        confidence: Float = 0.80f,
        source: String = ClassificationSource.LOCAL_AI.code,
        reviewStatus: String = ReviewStatus.PENDING,
        dateTakenMs: Long = 1000L * id
    ) = PhotoEntity(
        mediaId = id,
        filePath = "/storage/emulated/0/DCIM/Camera/img_$id.jpg",
        contentUri = "content://media/external/images/media/$id",
        fileName = "img_$id.jpg",
        folderPath = "DCIM/Camera",
        fileSize = 512_000L,
        width = 1080,
        height = 1440,
        dateAddedSec = id,
        dateModifiedSec = id,
        dateTakenMs = dateTakenMs,
        mimeType = "image/jpeg",
        mainCategory = main,
        subCategory = sub,
        confidence = confidence,
        classificationSource = source,
        classificationReason = "视觉识别:cat/kitten",
        reviewStatus = reviewStatus
    )

    @Test
    fun pendingQueuePrioritizesLowConfidenceAndExcludesConfirmed() {
        val photos = listOf(
            samplePhoto(id = 1, confidence = 0.90f, reviewStatus = ReviewStatus.PENDING, dateTakenMs = 3000L),
            samplePhoto(id = 2, confidence = 0.35f, reviewStatus = ReviewStatus.PENDING, dateTakenMs = 1000L),
            samplePhoto(id = 3, confidence = 0.40f, reviewStatus = ReviewStatus.CONFIRMED, dateTakenMs = 5000L),
            samplePhoto(id = 4, confidence = 0.42f, reviewStatus = ReviewStatus.PENDING, dateTakenMs = 2000L),
            samplePhoto(id = 5, confidence = 0.92f, reviewStatus = ReviewStatus.AUTO_CONFIRMED, dateTakenMs = 6000L)
        )

        val queue = TriageEngine.pendingQueue(photos)
        assertEquals(listOf(2L, 4L, 1L), queue.map { it.mediaId })
    }

    @Test
    fun confirmSingleRecommendedBulkAcceptAndReassignWorkCorrectly() {
        val initial = listOf(
            samplePhoto(id = 10, confidence = 0.72f, reviewStatus = ReviewStatus.PENDING),
            samplePhoto(id = 11, confidence = 0.70f, reviewStatus = ReviewStatus.PENDING),
            samplePhoto(id = 12, confidence = 0.65f, reviewStatus = ReviewStatus.PENDING),
            samplePhoto(id = 13, confidence = 0.45f, reviewStatus = ReviewStatus.PENDING),
            samplePhoto(id = 14, main = "未分类", confidence = 0.80f, reviewStatus = ReviewStatus.PENDING),
            samplePhoto(id = 15, main = "其他", confidence = 0.78f, reviewStatus = ReviewStatus.PENDING)
        )

        val afterSingle = TriageEngine.confirmSingle(initial, 10L)
        assertEquals(ReviewStatus.CONFIRMED, afterSingle.first { it.mediaId == 10L }.reviewStatus)
        assertEquals(5, TriageEngine.pendingQueue(afterSingle).size)

        val afterReassign = TriageEngine.reassignCategory(afterSingle, 11L, "装修灵感", "装修灵感")
        val reassigned = afterReassign.first { it.mediaId == 11L }
        assertEquals("装修灵感", reassigned.mainCategory)
        assertEquals(ReviewStatus.CONFIRMED, reassigned.reviewStatus)
        assertEquals(ClassificationSource.MANUAL.code, reassigned.classificationSource)
        assertEquals(1.0f, reassigned.confidence, 0.001f)

        // Only id=12 meets confidence >= 0.60 AND non-uncategorized guardrail
        val recommended = TriageEngine.recommendedPendingPhotos(afterReassign)
        assertEquals(listOf(12L), recommended.map { it.mediaId })

        val afterBatch = TriageEngine.confirmRecommendedPending(afterReassign)
        assertEquals(ReviewStatus.CONFIRMED, afterBatch.first { it.mediaId == 12L }.reviewStatus)
        // Low-confidence (13) and 未分类/其他 (14, 15) MUST stay PENDING
        assertEquals(ReviewStatus.PENDING, afterBatch.first { it.mediaId == 13L }.reviewStatus)
        assertEquals(ReviewStatus.PENDING, afterBatch.first { it.mediaId == 14L }.reviewStatus)
        assertEquals(ReviewStatus.PENDING, afterBatch.first { it.mediaId == 15L }.reviewStatus)
    }

    @Test
    fun confidenceRouterHandlesColdStartAutoConfirmCloudPromotionAndBatchRevert() {
        assertTrue(ConfidenceRouter.isColdStartScan(hasCompletedInitialScan = false, newPhotoCount = 5))
        assertTrue(ConfidenceRouter.isColdStartScan(hasCompletedInitialScan = true, newPhotoCount = 55))
        assertTrue(!ConfidenceRouter.isColdStartScan(hasCompletedInitialScan = true, newPhotoCount = 12))

        val enabled = setOf("游戏记录与美图", "个人生活与宠物")
        val highDecision = ConfidenceRouter.routeOnScan(
            mainCategory = "游戏记录与美图",
            confidence = 0.94f,
            isManual = false,
            existingReviewStatus = null,
            existingAutoBatchId = null,
            forceReanalyze = false,
            scanBatchId = "auto_20261225_120000",
            enabledMainCategories = enabled,
            autoConfirmThreshold = 0.85f
        )
        assertEquals(ReviewStatus.AUTO_CONFIRMED, highDecision.reviewStatus)
        assertEquals("auto_20261225_120000", highDecision.autoConfirmedBatchId)

        // Uncategorized must never auto-confirm regardless of confidence
        val uncatDecision = ConfidenceRouter.routeOnScan(
            mainCategory = "未分类",
            confidence = 0.96f,
            isManual = false,
            existingReviewStatus = null,
            existingAutoBatchId = null,
            forceReanalyze = false,
            scanBatchId = "auto_20261225_120000",
            enabledMainCategories = enabled,
            autoConfirmThreshold = 0.85f
        )
        assertEquals(ReviewStatus.PENDING, uncatDecision.reviewStatus)

        // Cloud vision promotes only when enabled category + confidence >= threshold
        val cloudInvalid = ConfidenceRouter.routeAfterCloudRefinement(
            mainCategory = "编造分类",
            confidence = 0.95f,
            currentReviewStatus = ReviewStatus.PENDING,
            isManual = false,
            scanBatchId = "auto_20261225_120000",
            enabledMainCategories = enabled,
            autoConfirmThreshold = 0.85f
        )
        assertEquals(ReviewStatus.PENDING, cloudInvalid.reviewStatus)

        val cloudValid = ConfidenceRouter.routeAfterCloudRefinement(
            mainCategory = "个人生活与宠物",
            confidence = 0.93f,
            currentReviewStatus = ReviewStatus.PENDING,
            isManual = false,
            scanBatchId = "auto_20261225_120000",
            enabledMainCategories = enabled,
            autoConfirmThreshold = 0.85f
        )
        assertEquals(ReviewStatus.AUTO_CONFIRMED, cloudValid.reviewStatus)

        // Batch inspection and revert back to PENDING
        val batchPhotos = listOf(
            samplePhoto(id = 20, confidence = 0.94f, reviewStatus = ReviewStatus.AUTO_CONFIRMED)
                .copy(autoConfirmedBatchId = "auto_20261225_120000"),
            samplePhoto(id = 21, confidence = 0.95f, reviewStatus = ReviewStatus.AUTO_CONFIRMED)
                .copy(autoConfirmedBatchId = "auto_20261225_120000"),
            samplePhoto(id = 22, confidence = 0.96f, reviewStatus = ReviewStatus.CONFIRMED)
        )
        val latest = TriageEngine.latestAutoConfirmedBatch(batchPhotos)
        assertEquals("auto_20261225_120000", latest?.batchId)
        assertEquals(2, latest?.photos?.size)
        assertEquals(null, TriageEngine.latestAutoConfirmedBatch(batchPhotos, dismissedBatchId = "auto_20261225_120000"))

        val reverted = TriageEngine.revertAutoConfirmedBatch(batchPhotos, "auto_20261225_120000")
        assertEquals(ReviewStatus.PENDING, reverted.first { it.mediaId == 20L }.reviewStatus)
        assertEquals(null, reverted.first { it.mediaId == 20L }.autoConfirmedBatchId)
        assertEquals(ReviewStatus.PENDING, reverted.first { it.mediaId == 21L }.reviewStatus)
        assertEquals(ReviewStatus.CONFIRMED, reverted.first { it.mediaId == 22L }.reviewStatus)
    }

    @Test
    fun formatsEditorialSourceBadgesAndReasons() {
        assertEquals("本地识别", TriageEngine.sourceBadgeLabel(ClassificationSource.LOCAL_AI.code))
        assertEquals("来源识别", TriageEngine.sourceBadgeLabel(ClassificationSource.RULE.code))
        assertEquals("云端识别", TriageEngine.sourceBadgeLabel(ClassificationSource.CLOUD_SHEET.code))
        assertEquals("手动归类", TriageEngine.sourceBadgeLabel(ClassificationSource.MANUAL.code))

        val catPhoto = samplePhoto(id = 99)
        val catReason = TriageEngine.conciseReason(catPhoto)
        assertTrue("Expected Chinese visual label mapping, got: $catReason", catReason.contains("猫咪"))
        assertTrue("Must not expose raw English labels, got: $catReason", !catReason.contains("cat", ignoreCase = true))

        val unknownEnglishPhoto = samplePhoto(id = 100).copy(
            classificationReason = "视觉识别:fiction/event",
            imageLabels = "fiction, event"
        )
        assertEquals("画面内容识别", TriageEngine.conciseReason(unknownEnglishPhoto))

        val legacyPkgPhoto = samplePhoto(id = 101).copy(
            classificationReason = "截图来源:逆水寒手游(com.netease.nshm) · 相机EXIF直出"
        )
        val sanitizedLegacy = TriageEngine.conciseReason(legacyPkgPhoto)
        assertTrue(sanitizedLegacy.contains("来自「逆水寒手游」截图"))
        assertTrue(sanitizedLegacy.contains("相机拍摄"))
        assertTrue(!sanitizedLegacy.contains("com.netease.nshm"))
        assertTrue(!sanitizedLegacy.contains("EXIF"))
    }
}
