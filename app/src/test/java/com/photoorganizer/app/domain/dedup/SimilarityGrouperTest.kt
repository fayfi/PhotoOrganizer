package com.photoorganizer.app.domain.dedup

import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.domain.classifier.ClassificationSource
import com.photoorganizer.app.domain.scanner.Md5ScanReuseHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimilarityGrouperTest {

    private fun photo(
        id: Long,
        dateTakenMs: Long = 1000L * id,
        width: Int = 1080,
        height: Int = 1920,
        size: Long = 1_000_000L,
        md5: String? = null,
        dHash: Long? = null
    ) = PhotoSimilarityItem(
        mediaId = id,
        filePath = "/storage/emulated/0/DCIM/photo_$id.jpg",
        contentUri = "content://media/external/images/media/$id",
        fileName = "photo_$id.jpg",
        fileSize = size,
        width = width,
        height = height,
        dateTakenMs = dateTakenMs,
        md5Hash = md5,
        dHash = dHash
    )

    @Test
    fun exactMd5DuplicatesProtectEarliestOriginalAndSelectCopies() {
        val items = listOf(
            photo(id = 10, dateTakenMs = 2000L, size = 500_000L, md5 = "abc123"),
            photo(id = 11, dateTakenMs = 1000L, size = 500_000L, md5 = "abc123"), // earliest -> keep
            photo(id = 12, dateTakenMs = 3000L, size = 500_000L, md5 = "abc123"),
            photo(id = 13, dateTakenMs = 1500L, size = 800_000L, md5 = "unique999")
        )

        val groups = SimilarityGrouper.groupExactDuplicates(items)
        assertEquals(1, groups.size)
        val group = groups.first()
        assertEquals(DuplicateGroupType.EXACT_MD5, group.type)
        assertEquals(11L, group.recommendedKeepId)
        assertEquals(setOf(10L, 12L), group.defaultSelectedDeleteIds)
        assertEquals(1_000_000L, group.reclaimableBytes)
    }

    @Test
    fun dHashComputationAndHammingDistanceWorkAccurately() {
        // Monotonically decreasing left-to-right gradient -> every left > right -> all 64 bits = 1 (-1L)
        val descending = IntArray(72) { idx -> 200 - (idx % 9) * 20 }
        val hashDesc = SimilarityGrouper.computeDHashFromGrayscale9x8(descending)
        assertEquals(-1L, hashDesc)

        // Monotonically increasing -> every left < right -> all 64 bits = 0 (0L)
        val ascending = IntArray(72) { idx -> (idx % 9) * 20 }
        val hashAsc = SimilarityGrouper.computeDHashFromGrayscale9x8(ascending)
        assertEquals(0L, hashAsc)

        assertEquals(64, SimilarityGrouper.hammingDistance(hashDesc, hashAsc))
        assertEquals(3, SimilarityGrouper.hammingDistance(0b111000L, 0b000000L))
    }

    @Test
    fun similarDHashGroupingKeepsSharpestLargestAndSeparatesDistantPhotos() {
        val baseHash = 0x0F0F_0F0F_0F0F_0F0FL
        val nearHash1 = baseHash xor 0b1011L          // Hamming distance = 3 (<= 8)
        val nearHash2 = baseHash xor 0b1111_0000L     // Hamming distance = 4 (<= 8)
        val distantHash = baseHash xor 0xFFFF_0000L   // Hamming distance = 16 (> 8)

        val items = listOf(
            photo(id = 1, width = 1200, height = 1600, size = 900_000L, dHash = baseHash),
            photo(id = 2, width = 3000, height = 4000, size = 3_500_000L, dHash = nearHash1), // sharpest/largest -> keep
            photo(id = 3, width = 1200, height = 1600, size = 850_000L, dHash = nearHash2),
            photo(id = 4, width = 2000, height = 2000, size = 2_000_000L, dHash = distantHash)
        )

        val groups = SimilarityGrouper.groupSimilarPhotos(items, maxHammingDistance = 8)
        assertEquals(1, groups.size)
        val group = groups.first()
        assertEquals(DuplicateGroupType.SIMILAR_DHASH, group.type)
        assertEquals(3, group.items.size)
        assertEquals(2L, group.recommendedKeepId)
        assertFalse(2L in group.defaultSelectedDeleteIds)
        assertEquals(setOf(1L, 3L), group.defaultSelectedDeleteIds)
        assertTrue(group.maxHammingDistance <= 8)
        assertEquals(KeepReason.HIGHEST_RESOLUTION, group.keepReason)
        assertEquals("推荐保留 · 分辨率最高", group.keepReason.badgeLabel)
    }

    @Test
    fun similarGroupingRespects24HourWindowAndPreventsTransitiveChaining() {
        val baseHash = 0x0F0F_0F0F_0F0F_0F0FL
        val hourMs = 60L * 60L * 1000L
        val dayMs = 24L * hourMs

        // Two identical-hash photos taken 30 days apart MUST NOT merge into a similar burst
        val distantInTime = listOf(
            photo(id = 10, dateTakenMs = 1_700_000_000_000L, dHash = baseHash),
            photo(id = 11, dateTakenMs = 1_700_000_000_000L + 30 * dayMs, dHash = baseHash)
        )
        assertTrue(SimilarityGrouper.groupSimilarPhotos(distantInTime, maxHammingDistance = 8).isEmpty())

        // Anti-chaining across time: A(0h) ~ B(20h) ~ C(40h) -> A and C are 40h apart (> 24h), must NOT all merge!
        val chainItems = listOf(
            photo(id = 20, dateTakenMs = 1_700_000_000_000L, dHash = baseHash),
            photo(id = 21, dateTakenMs = 1_700_000_000_000L + 20 * hourMs, dHash = baseHash),
            photo(id = 22, dateTakenMs = 1_700_000_000_000L + 40 * hourMs, dHash = baseHash)
        )
        val chainGroups = SimilarityGrouper.groupSimilarPhotos(chainItems, maxHammingDistance = 8)
        for (g in chainGroups) {
            val minT = g.items.minOf { it.dateTakenMs }
            val maxT = g.items.maxOf { it.dateTakenMs }
            assertTrue("Group spanned ${(maxT - minT) / hourMs}h > 24h", maxT - minT <= dayMs)
        }
    }

    @Test
    fun objectiveKeepReasonsAndSwappableKeeperSelectionWorkCorrectly() {
        val baseHash = 0x1234_5678_9ABC_DEF0L
        // Same resolution, larger fileSize -> LARGEST_FILE_SIZE
        val sizeItems = listOf(
            photo(id = 30, dateTakenMs = 2000L, width = 1080, height = 1920, size = 3_500_000L, dHash = baseHash),
            photo(id = 31, dateTakenMs = 1000L, width = 1080, height = 1920, size = 1_200_000L, dHash = baseHash xor 1L)
        )
        val sizeGroup = SimilarityGrouper.groupSimilarPhotos(sizeItems).first()
        assertEquals(30L, sizeGroup.recommendedKeepId)
        assertEquals(KeepReason.LARGEST_FILE_SIZE, sizeGroup.keepReason)
        assertEquals("推荐保留 · 原图体积最大", sizeGroup.keepReason.badgeLabel)

        // Same resolution and fileSize, earlier timestamp -> EARLIEST_CAPTURE
        val timeItems = listOf(
            photo(id = 40, dateTakenMs = 5000L, width = 1080, height = 1920, size = 1_000_000L, dHash = baseHash),
            photo(id = 41, dateTakenMs = 1000L, width = 1080, height = 1920, size = 1_000_000L, dHash = baseHash xor 1L)
        )
        val timeGroup = SimilarityGrouper.groupSimilarPhotos(timeItems).first()
        assertEquals(41L, timeGroup.recommendedKeepId)
        assertEquals(KeepReason.EARLIEST_CAPTURE, timeGroup.keepReason)
        assertEquals("推荐保留 · 最早拍摄", timeGroup.keepReason.badgeLabel)

        // Swapping keeper from 41 -> 40 unselects 40 and selects 41 for trash
        val updatedSelection = timeGroup.swapKeeperInSelection(
            newKeepId = 40L,
            previousKeepId = 41L,
            currentSelectedDeleteIds = timeGroup.defaultSelectedDeleteIds
        )
        assertEquals(setOf(41L), updatedSelection)
        assertFalse(40L in updatedSelection)
    }

    @Test
    fun exactMd5ReuseCopiesClassificationAndPrivacyWithoutRedundantAnalysis() {
        val existing = PhotoEntity(
            mediaId = 100L,
            filePath = "/storage/emulated/0/DCIM/Camera/orig.jpg",
            contentUri = "content://media/external/images/media/100",
            fileName = "orig.jpg",
            folderPath = "DCIM/Camera",
            fileSize = 1_500_000L,
            width = 1080,
            height = 1920,
            dateAddedSec = 1000L,
            dateModifiedSec = 1000L,
            dateTakenMs = 1_000_000L,
            mimeType = "image/jpeg",
            mainCategory = "个人生活与宠物",
            subCategory = "电子凭证",
            confidence = 0.91f,
            classificationSource = ClassificationSource.LOCAL_AI.code,
            classificationReason = "关键词:电子发票",
            ocrText = "电子发票 支付成功",
            imageLabels = "Receipt, Paper",
            isPrivateLocalOnly = true,
            privacyReason = "敏感票据",
            md5Hash = "deadbeef1234",
            dHash = 123456L
        )
        val reused = Md5ScanReuseHelper.buildReusedClassification(
            reuseSource = existing,
            currentFileName = "copy_of_orig.jpg",
            currentFilePath = "/storage/emulated/0/Pictures/copy_of_orig.jpg"
        )
        assertEquals("个人生活与宠物", reused.mainCategory)
        assertEquals("电子凭证", reused.subCategory)
        assertEquals(0.91f, reused.confidence, 0.001f)
        assertEquals("电子发票 支付成功", reused.ocrText)
        assertEquals("Receipt, Paper", reused.imageLabels)
        assertTrue(reused.isPrivateLocalOnly)
        assertEquals(123456L, reused.dHash)
    }
}
