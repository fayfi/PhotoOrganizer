package com.photoorganizer.app.data.db

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import com.photoorganizer.app.domain.classifier.CategoryRule

object SyncStatus {
    const val UNSYNCED = "UNSYNCED"
    const val SYNCED = "SYNCED"
    const val OUT_OF_SYNC = "OUT_OF_SYNC"

    /** Legacy v1.2.1 value migrated to [UNSYNCED] in DB v3. */
    const val VIRTUAL = "VIRTUAL"

    fun isPendingSync(status: String): Boolean =
        status == UNSYNCED || status == OUT_OF_SYNC || status == VIRTUAL
}

object ReviewStatus {
    const val PENDING = "PENDING"
    const val CONFIRMED = "CONFIRMED"
    const val AUTO_CONFIRMED = "AUTO_CONFIRMED"
    const val SKIPPED = "SKIPPED"

    fun isOrganized(status: String): Boolean =
        status == CONFIRMED || status == AUTO_CONFIRMED
}

@Entity(
    tableName = "photos",
    indices = [
        Index(value = ["filePath"], unique = true),
        Index(value = ["mainCategory", "subCategory"]),
        Index(value = ["md5Hash"]),
        Index(value = ["syncStatus"]),
        Index(value = ["reviewStatus"]),
        Index(value = ["autoConfirmedBatchId"])
    ]
)
data class PhotoEntity(
    @PrimaryKey
    val mediaId: Long,
    val filePath: String,
    val contentUri: String,
    val fileName: String,
    val folderPath: String,
    val fileSize: Long,
    val width: Int,
    val height: Int,
    val dateAddedSec: Long,
    val dateModifiedSec: Long,
    val dateTakenMs: Long,
    val mimeType: String,
    val sourceAppPkg: String? = null,
    val sourceAppLabel: String? = null,
    val mainCategory: String,
    val subCategory: String,
    val confidence: Float,
    val classificationSource: String,
    val classificationReason: String,
    val ocrText: String = "",
    val ocrSearchTokens: String = "",
    val imageLabels: String = "",
    val isPrivateLocalOnly: Boolean = false,
    val privacyReason: String? = null,
    val md5Hash: String? = null,
    val dHash: Long? = null,
    val syncStatus: String = SyncStatus.UNSYNCED,
    val syncedPath: String? = null,
    val originalRelativePath: String? = null,
    val lastAnalyzedModifiedSec: Long = 0L,
    val reviewStatus: String = ReviewStatus.PENDING,
    val autoConfirmedBatchId: String? = null
)

@Fts4(contentEntity = PhotoEntity::class)
@Entity(tableName = "photos_fts")
data class PhotoFtsEntity(
    val fileName: String,
    val sourceAppLabel: String?,
    val mainCategory: String,
    val subCategory: String,
    val ocrText: String,
    val ocrSearchTokens: String,
    val imageLabels: String
)

@Entity(tableName = "category_definitions")
data class CategoryDefinitionEntity(
    @PrimaryKey
    val id: String,
    val mainCategory: String,
    val subCategory: String,
    val mainOrder: Int,
    val subOrder: Int,
    val keywordsCsv: String,
    val labelHintsCsv: String = "",
    val packageHintsCsv: String = "",
    val isPrivacySensitive: Boolean = false,
    val isUserCustom: Boolean = false,
    val description: String = "",
    val isEnabled: Boolean = true
) {
    fun toRule(): CategoryRule = CategoryRule(
        id = id,
        mainCategory = mainCategory,
        subCategory = subCategory,
        mainOrder = mainOrder,
        subOrder = subOrder,
        keywords = keywordsCsv.split(",", "，", "、", "\n").map { it.trim() }.filter { it.isNotEmpty() },
        labelHints = labelHintsCsv.split(",", "，").map { it.trim() }.filter { it.isNotEmpty() },
        packageHints = packageHintsCsv.split(",", "，").map { it.trim() }.filter { it.isNotEmpty() },
        isPrivacySensitive = isPrivacySensitive,
        isUserCustom = isUserCustom,
        description = description,
        isEnabled = isEnabled
    )

    companion object {
        fun fromRule(rule: CategoryRule): CategoryDefinitionEntity = CategoryDefinitionEntity(
            id = rule.id,
            mainCategory = rule.mainCategory,
            subCategory = rule.subCategory,
            mainOrder = rule.mainOrder,
            subOrder = rule.subOrder,
            keywordsCsv = rule.keywords.joinToString(", "),
            labelHintsCsv = rule.labelHints.joinToString(", "),
            packageHintsCsv = rule.packageHints.joinToString(", "),
            isPrivacySensitive = rule.isPrivacySensitive,
            isUserCustom = rule.isUserCustom,
            description = rule.description,
            isEnabled = rule.isEnabled
        )
    }
}

@Entity(
    tableName = "sync_history",
    indices = [Index(value = ["batchId"])]
)
data class SyncHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val batchId: String,
    val mediaId: Long,
    val originalPath: String,
    val originalRelativePath: String? = null,
    val syncedPath: String,
    val mainCategory: String,
    val timestampMs: Long,
    val isReverted: Boolean = false
)
