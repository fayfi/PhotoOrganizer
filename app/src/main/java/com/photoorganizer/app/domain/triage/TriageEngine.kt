package com.photoorganizer.app.domain.triage

import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.data.db.ReviewStatus
import com.photoorganizer.app.domain.classifier.ClassificationSource
import com.photoorganizer.app.domain.classifier.OfflineSubTagDeriver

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

    private val PAREN_PKG_REGEX = Regex("""\s*\([a-zA-Z0-9_]+(?:\.[a-zA-Z0-9_]+)+\)""")
    private val SCREENSHOT_SOURCE_REGEX = Regex("""截图来源[:：]\s*([^·]+)""")
    private val SCREENSHOT_PKG_REGEX = Regex("""截图包名[:：]\s*[^·]+""")
    private val VISUAL_SEGMENT_REGEX = Regex("""(?:视觉识别|视觉标签|画面识别|画面特征|画面内容)[:：]\s*([^·]+)""")
    private val ASCII_WORD_REGEX = Regex("""[a-zA-Z]{2,}""")

    fun sourceBadgeLabel(sourceCode: String): String {
        return when (ClassificationSource.fromCode(sourceCode)) {
            ClassificationSource.LOCAL_AI -> "本地识别"
            ClassificationSource.RULE -> "来源识别"
            ClassificationSource.CLOUD_SHEET -> "云端识别"
            ClassificationSource.MANUAL -> "手动归类"
            ClassificationSource.UNCLASSIFIED -> "待整理"
        }
    }

    fun conciseReason(photo: PhotoEntity): String {
        val raw = photo.classificationReason.trim()
        if (raw.isNotEmpty()) {
            var cleaned = raw
                .replace(PAREN_PKG_REGEX, "")
                .replace(SCREENSHOT_SOURCE_REGEX) { match ->
                    val appName = match.groupValues[1].trim()
                    if (appName.isNotEmpty()) "来自「$appName」截图" else "应用截图"
                }
                .replace(SCREENSHOT_PKG_REGEX, "应用截图")
                .replace("相机EXIF直出", "相机拍摄")
                .replace("相机目录照片", "相机拍摄")
                .replace("关键词:", "识别关键词：")
                .replace("包名命中", "来源应用")
                .replace("云端4x4拼图: ", "云端识别：")
                .replace("云端4x4拼图：", "云端识别：")
                .replace("云端4×4拼图：", "云端识别：")
                .replace("待确认归类（低置信度）", "待确认归类")

            // Translate any English visual label tokens inside visual segments into Chinese
            cleaned = VISUAL_SEGMENT_REGEX.replace(cleaned) { match ->
                val payload = match.groupValues[1].trim()
                if (ASCII_WORD_REGEX.containsMatchIn(payload)) {
                    val tokens = payload.split("/", "、", ",", "，").map { it.trim() }.filter { it.isNotEmpty() }
                    val mapped = OfflineSubTagDeriver.translateVisualLabels(tokens)
                    if (mapped.isNotEmpty()) "画面内容：${mapped.take(3).joinToString("、")}" else "画面内容识别"
                } else {
                    "画面内容：$payload"
                }
            }
            if (cleaned.isNotBlank()) return cleaned
        }
        if (photo.imageLabels.isNotBlank()) {
            val mapped = OfflineSubTagDeriver.translateVisualLabels(photo.imageLabels.split(","))
            return if (mapped.isNotEmpty()) {
                "画面内容：${mapped.take(3).joinToString("、")}"
            } else {
                "画面内容识别"
            }
        }
        return "本地智能识别"
    }
}
