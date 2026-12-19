package com.photoorganizer.app.domain.dedup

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
    }
}
