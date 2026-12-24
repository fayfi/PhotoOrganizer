package com.photoorganizer.app.domain.dedup

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull

/**
 * Gates O(N^2) duplicate/similar clustering so it NEVER thrashes during active scans.
 * While [isScanningFlow] is true, intermediate Room upsert emissions are suppressed;
 * once scanning finishes (transitions to false), the latest snapshot is emitted once.
 */
object DuplicateRecomputeGate {
    fun gatedSnapshots(
        itemsFlow: Flow<List<PhotoSimilarityItem>>,
        isScanningFlow: Flow<Boolean>
    ): Flow<List<PhotoSimilarityItem>> = combine(
        itemsFlow,
        isScanningFlow.distinctUntilChanged()
    ) { items, isScanning ->
        if (isScanning) null else items
    }
        .filterNotNull()
        .distinctUntilChanged()
}

/**
 * Lightweight projection for duplicate and near-duplicate clustering.
 * Pure Kotlin so it is directly unit-testable without Android dependencies.
 */
data class PhotoSimilarityItem(
    val mediaId: Long,
    val filePath: String,
    val contentUri: String,
    val fileName: String,
    val fileSize: Long,
    val width: Int,
    val height: Int,
    val dateTakenMs: Long,
    val md5Hash: String?,
    val dHash: Long?
) {
    val pixelArea: Long get() = width.toLong() * height.toLong()
}

enum class DuplicateGroupType {
    EXACT_MD5,
    SIMILAR_DHASH
}

data class DuplicateGroup(
    val groupId: String,
    val type: DuplicateGroupType,
    val items: List<PhotoSimilarityItem>,
    val recommendedKeepId: Long,
    val defaultSelectedDeleteIds: Set<Long>,
    val maxHammingDistance: Int = 0
) {
    val reclaimableBytes: Long
        get() = items.filter { it.mediaId in defaultSelectedDeleteIds }.sumOf { it.fileSize }
}

object SimilarityGrouper {

    /**
     * Computes a 64-bit difference hash (dHash) from a 9x8 (width=9, height=8, length=72)
     * row-major grayscale luminance array.
     */
    fun computeDHashFromGrayscale9x8(pixels9x8: IntArray): Long {
        require(pixels9x8.size == 72) { "Expected 9x8 (72) grayscale pixels, got ${pixels9x8.size}" }
        var hash = 0L
        var bitIndex = 0
        for (y in 0 until 8) {
            val rowOffset = y * 9
            for (x in 0 until 8) {
                val left = pixels9x8[rowOffset + x]
                val right = pixels9x8[rowOffset + x + 1]
                if (left > right) {
                    hash = hash or (1L shl bitIndex)
                }
                bitIndex++
            }
        }
        return hash
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /**
     * Groups exact duplicates sharing the same MD5 hash.
     * Protects the earliest photo (smallest dateTakenMs; tiebreak largest pixelArea, then mediaId)
     * and auto-selects non-earliest copies for deletion.
     */
    fun groupExactDuplicates(items: List<PhotoSimilarityItem>): List<DuplicateGroup> {
        return items
            .filter { !it.md5Hash.isNullOrBlank() }
            .groupBy { it.md5Hash!! }
            .values
            .filter { it.size >= 2 }
            .map { group ->
                val sorted = group.sortedWith(
                    compareBy<PhotoSimilarityItem>(
                        { if (it.dateTakenMs > 0L) it.dateTakenMs else Long.MAX_VALUE },
                        { -it.pixelArea },
                        { it.mediaId }
                    )
                )
                val keep = sorted.first()
                DuplicateGroup(
                    groupId = "md5_${keep.md5Hash}",
                    type = DuplicateGroupType.EXACT_MD5,
                    items = sorted,
                    recommendedKeepId = keep.mediaId,
                    defaultSelectedDeleteIds = sorted.drop(1).map { it.mediaId }.toSet(),
                    maxHammingDistance = 0
                )
            }
            .sortedByDescending { it.reclaimableBytes }
    }

    /**
     * Groups near-duplicate / burst photos whose 64-bit dHash Hamming distance is <= maxHammingDistance.
     * Uses Union-Find connected-component clustering.
     * Keeps the sharpest/largest photo (largest pixelArea, tiebreak largest fileSize, earliest timestamp)
     * unselected by default.
     */
    fun groupSimilarPhotos(
        items: List<PhotoSimilarityItem>,
        maxHammingDistance: Int = 8,
        excludeMediaIds: Set<Long> = emptySet()
    ): List<DuplicateGroup> {
        val candidates = items.filter { it.dHash != null && it.mediaId !in excludeMediaIds }
        val n = candidates.size
        if (n < 2) return emptyList()

        val parent = IntArray(n) { it }
        fun find(i: Int): Int {
            var x = i
            while (parent[x] != x) {
                parent[x] = parent[parent[x]]
                x = parent[x]
            }
            return x
        }

        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }

        val edgeMaxDist = mutableMapOf<Int, Int>()
        for (i in 0 until n) {
            val hi = candidates[i].dHash!!
            for (j in i + 1 until n) {
                val dist = hammingDistance(hi, candidates[j].dHash!!)
                if (dist <= maxHammingDistance) {
                    union(i, j)
                }
            }
        }

        val clusters = mutableMapOf<Int, MutableList<PhotoSimilarityItem>>()
        for (i in 0 until n) {
            val root = find(i)
            clusters.getOrPut(root) { mutableListOf() }.add(candidates[i])
        }

        return clusters.values
            .filter { it.size >= 2 }
            .map { cluster ->
                var maxDistInCluster = 0
                for (i in cluster.indices) {
                    for (j in i + 1 until cluster.size) {
                        val d = hammingDistance(cluster[i].dHash!!, cluster[j].dHash!!)
                        if (d > maxDistInCluster) maxDistInCluster = d
                    }
                }
                // Keep the sharpest / largest resolution photo (largest pixelArea, then largest fileSize)
                val sorted = cluster.sortedWith(
                    compareBy<PhotoSimilarityItem>(
                        { -it.pixelArea },
                        { -it.fileSize },
                        { if (it.dateTakenMs > 0L) it.dateTakenMs else Long.MAX_VALUE },
                        { it.mediaId }
                    )
                )
                val keep = sorted.first()
                edgeMaxDist[keep.mediaId.toInt()] = maxDistInCluster
                DuplicateGroup(
                    groupId = "dhash_${keep.mediaId}",
                    type = DuplicateGroupType.SIMILAR_DHASH,
                    items = sorted,
                    recommendedKeepId = keep.mediaId,
                    defaultSelectedDeleteIds = sorted.drop(1).map { it.mediaId }.toSet(),
                    maxHammingDistance = maxDistInCluster
                )
            }
            .sortedByDescending { it.reclaimableBytes }
    }
}
