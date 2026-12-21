package com.photoorganizer.app.domain.triage

import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.data.db.ReviewStatus
import com.photoorganizer.app.domain.classifier.ClassificationSource

/**
 * Pure domain logic for the Pending Triage Inbox (待整理收件箱).
 * Directly unit-testable without Room/Android dependencies.
 */
object TriageEngine {

    fun pendingQueue(photos: List<PhotoEntity>): List<PhotoEntity> {
        return photos
            .filter { it.reviewStatus == ReviewStatus.PENDING }
            .sortedWith(
                compareBy<PhotoEntity>(
                    { if (it.confidence < 0.55f) 0 else 1 },
                    { -it.dateTakenMs }
                )
            )
    }

    fun confirmSingle(photos: List<PhotoEntity>, mediaId: Long): List<PhotoEntity> {
        return photos.map { photo ->
            if (photo.mediaId == mediaId) photo.copy(reviewStatus = ReviewStatus.CONFIRMED) else photo
        }
    }

    fun confirmAllPending(photos: List<PhotoEntity>): List<PhotoEntity> {
        return photos.map { photo ->
            if (photo.reviewStatus == ReviewStatus.PENDING) {
                photo.copy(reviewStatus = ReviewStatus.CONFIRMED)
            } else {
                photo
            }
        }
    }

    fun reassignCategory(
        photos: List<PhotoEntity>,
        mediaId: Long,
        newMainCategory: String,
        newSubCategory: String
    ): List<PhotoEntity> {
        return photos.map { photo ->
            if (photo.mediaId == mediaId) {
                photo.copy(
                    mainCategory = newMainCategory.trim(),
                    subCategory = newSubCategory.trim(),
                    confidence = 1.0f,
                    classificationSource = ClassificationSource.MANUAL.code,
                    classificationReason = "用户手动归类",
                    reviewStatus = ReviewStatus.CONFIRMED
                )
            } else {
                photo
            }
        }
    }

    fun sourceBadgeLabel(sourceCode: String): String {
        return when (ClassificationSource.fromCode(sourceCode)) {
            ClassificationSource.LOCAL_AI -> "端侧视觉 · 0 Token"
            ClassificationSource.RULE -> "来源规则"
            ClassificationSource.CLOUD_SHEET -> "云端拼图"
            ClassificationSource.MANUAL -> "手动归档"
            ClassificationSource.UNCLASSIFIED -> "待分类"
        }
    }

    fun conciseReason(photo: PhotoEntity): String {
        val raw = photo.classificationReason.trim()
        if (raw.isNotEmpty()) {
            return raw.replace("关键词:", "识别关键词：")
                .replace("视觉标签:", "画面特征：")
                .replace("视觉识别:", "画面识别：")
                .replace("包名命中", "来源应用")
                .replace("云端4x4拼图: ", "云端识别：")
        }
        if (photo.imageLabels.isNotBlank()) {
            return "画面识别：${photo.imageLabels.split(",").take(3).joinToString(" / ") { it.trim() }}"
        }
        return "端侧智能归类建议"
    }
}
