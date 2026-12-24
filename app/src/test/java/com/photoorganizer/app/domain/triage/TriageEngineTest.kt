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
            samplePhoto(id = 4, confidence = 0.42f, reviewStatus = ReviewStatus.PENDING, dateTakenMs = 2000L)
        )

        val queue = TriageEngine.pendingQueue(photos)
        assertEquals(listOf(4L, 2L, 1L), queue.map { it.mediaId })
    }

    @Test
    fun confirmSingleBatchConfirmAndReassignWorkCorrectly() {
        val initial = listOf(
            samplePhoto(id = 10, reviewStatus = ReviewStatus.PENDING),
            samplePhoto(id = 11, reviewStatus = ReviewStatus.PENDING),
            samplePhoto(id = 12, reviewStatus = ReviewStatus.PENDING)
        )

        val afterSingle = TriageEngine.confirmSingle(initial, 10L)
        assertEquals(ReviewStatus.CONFIRMED, afterSingle.first { it.mediaId == 10L }.reviewStatus)
        assertEquals(2, TriageEngine.pendingQueue(afterSingle).size)

        val afterReassign = TriageEngine.reassignCategory(afterSingle, 11L, "装修灵感", "装修灵感")
        val reassigned = afterReassign.first { it.mediaId == 11L }
        assertEquals("装修灵感", reassigned.mainCategory)
        assertEquals(ReviewStatus.CONFIRMED, reassigned.reviewStatus)
        assertEquals(ClassificationSource.MANUAL.code, reassigned.classificationSource)
        assertEquals(1.0f, reassigned.confidence, 0.001f)

        val afterBatch = TriageEngine.confirmAllPending(afterReassign)
        assertTrue(TriageEngine.pendingQueue(afterBatch).isEmpty())
        assertTrue(afterBatch.all { it.reviewStatus == ReviewStatus.CONFIRMED })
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
