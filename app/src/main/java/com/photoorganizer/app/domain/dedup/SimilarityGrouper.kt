package com.photoorganizer.app.domain.dedup

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlin.math.abs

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

enum class WinningSpec {
    RESOLUTION,
    FILE_SIZE,
    TIME,
    NONE
}

enum class KeepReason(
    val badgeLabel: String,
    val shortBadgeLabel: String,
    val winningSpec: WinningSpec
) {
    EXACT_ORIGINAL(
        badgeLabel = "推荐保留 · 保留原图",
        shortBadgeLabel = "保留原图",
        winningSpec = WinningSpec.TIME
    ),
    HIGHEST_RESOLUTION(
        badgeLabel = "推荐保留 · 分辨率最高",
        shortBadgeLabel = "分辨率最高",
        winningSpec = WinningSpec.RESOLUTION
    ),
    LARGEST_FILE_SIZE(
        badgeLabel = "推荐保留 · 原图体积最大",
        shortBadgeLabel = "原图体积最大",
        winningSpec = WinningSpec.FILE_SIZE
    ),
    EARLIEST_CAPTURE(
        badgeLabel = "推荐保留 · 最早拍摄",
        shortBadgeLabel = "最早拍摄",
        winningSpec = WinningSpec.TIME
    )
}

data class DuplicateGroup(
    val groupId: String,
    val type: DuplicateGroupType,
    val items: List<PhotoSimilarityItem>,
    val recommendedKeepId: Long,
    val defaultSelectedDeleteIds: Set<Long>,
    val maxHammingDistance: Int = 0,
    val keepReason: KeepReason = KeepReason.EXACT_ORIGINAL
) {
    val reclaimableBytes: Long
        get() = items.filter { it.mediaId in defaultSelectedDeleteIds }.sumOf { it.fileSize }

    /**
     * Promotes [newKeepId] as the kept photo in this group and updates [currentSelectedDeleteIds]:
     * - removes [newKeepId] from the delete set
     * - adds the previous keeper [previousKeepId] (if distinct and in this group) to the delete set.
     */
    fun swapKeeperInSelection(
        newKeepId: Long,
        previousKeepId: Long,
        currentSelectedDeleteIds: Set<Long>
    ): Set<Long> {
        val groupIds = items.map { it.mediaId }.toSet()
        if (newKeepId !in groupIds) return currentSelectedDeleteIds
        val updated = currentSelectedDeleteIds.toMutableSet()
        updated.remove(newKeepId)
        if (previousKeepId != newKeepId && previousKeepId in groupIds) {
            updated.add(previousKeepId)
        }
        return updated
    }
}

object SimilarityGrouper {

    /** 24-hour proximity window for similar-burst photo grouping. */
    const val DEFAULT_TIME_WINDOW_MS: Long = 24L * 60L * 60L * 1000L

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

    fun isWithinTimeWindow(
        dateTakenA: Long,
        dateTakenB: Long,
        maxTimeWindowMs: Long = DEFAULT_TIME_WINDOW_MS
    ): Boolean {
        if (maxTimeWindowMs <= 0L) return true
        if (dateTakenA <= 0L || dateTakenB <= 0L) return true
        return abs(dateTakenA - dateTakenB) <= maxTimeWindowMs
    }

    /**
     * Computes the objective, verifiable keep reason for [keep] relative to [others] in a group.
     */
    fun computeKeepReason(
        type: DuplicateGroupType,
        keep: PhotoSimilarityItem,
        others: List<PhotoSimilarityItem>
    ): KeepReason {
        if (type == DuplicateGroupType.EXACT_MD5) {
            return KeepReason.EXACT_ORIGINAL
        }
        if (others.isEmpty()) return KeepReason.EARLIEST_CAPTURE
        val maxOtherPixels = others.maxOf { it.pixelArea }
        if (keep.pixelArea > maxOtherPixels) {
            return KeepReason.HIGHEST_RESOLUTION
        }
        val maxOtherSize = others.maxOf { it.fileSize }
        if (keep.fileSize > maxOtherSize) {
            return KeepReason.LARGEST_FILE_SIZE
        }
        return KeepReason.EARLIEST_CAPTURE
    }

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
                val others = sorted.drop(1)
                DuplicateGroup(
                    groupId = "md5_${keep.md5Hash}",
                    type = DuplicateGroupType.EXACT_MD5,
                    items = sorted,
                    recommendedKeepId = keep.mediaId,
                    defaultSelectedDeleteIds = others.map { it.mediaId }.toSet(),
                    maxHammingDistance = 0,
                    keepReason = computeKeepReason(DuplicateGroupType.EXACT_MD5, keep, others)
                )
            }
            .sortedByDescending { it.reclaimableBytes }
    }

    /**
     * Groups near-duplicate / burst photos whose 64-bit dHash Hamming distance is <= [maxHammingDistance]
     * AND whose timestamps (when both > 0) are within [maxTimeWindowMs] (default 24 hours).
     *
     * Uses bounded-diameter complete-linkage clustering rather than unconstrained Union-Find so
     * long-chain transitive merging can NEVER drift across days or exceed [maxHammingDistance].
     *
     * Keeps the photo with the strongest objective specs (largest pixelArea -> largest fileSize -> earliest capture).
     */
    fun groupSimilarPhotos(
        items: List<PhotoSimilarityItem>,
        maxHammingDistance: Int = 8,
        excludeMediaIds: Set<Long> = emptySet(),
        maxTimeWindowMs: Long = DEFAULT_TIME_WINDOW_MS
    ): List<DuplicateGroup> {
        val candidates = items
            .filter { it.dHash != null && it.mediaId !in excludeMediaIds }
            .sortedWith(
                compareBy<PhotoSimilarityItem>(
                    { if (it.dateTakenMs > 0L) it.dateTakenMs else Long.MAX_VALUE },
                    { it.mediaId }
                )
            )
        if (candidates.size < 2) return emptyList()

        // Complete-linkage clustering: every pair inside a cluster must satisfy BOTH
        // dHash Hamming distance <= maxHammingDistance AND time proximity <= maxTimeWindowMs.
        val clusters = mutableListOf<MutableList<PhotoSimilarityItem>>()
        for (candidate in candidates) {
            val candHash = candidate.dHash!!
            var bestCluster: MutableList<PhotoSimilarityItem>? = null
            var bestMaxDist = Int.MAX_VALUE

            for (cluster in clusters) {
                var allCompatible = true
                var maxDistToCluster = 0
                for (member in cluster) {
                    if (!isWithinTimeWindow(candidate.dateTakenMs, member.dateTakenMs, maxTimeWindowMs)) {
                        allCompatible = false
                        break
                    }
                    val d = hammingDistance(candHash, member.dHash!!)
                    if (d > maxHammingDistance) {
                        allCompatible = false
                        break
                    }
                    if (d > maxDistToCluster) maxDistToCluster = d
                }
                if (allCompatible && maxDistToCluster < bestMaxDist) {
                    bestMaxDist = maxDistToCluster
                    bestCluster = cluster
                }
            }

            if (bestCluster != null) {
                bestCluster.add(candidate)
            } else {
                clusters.add(mutableListOf(candidate))
            }
        }

        return clusters
            .filter { it.size >= 2 }
            .map { cluster ->
                var maxDistInCluster = 0
                for (i in cluster.indices) {
                    for (j in i + 1 until cluster.size) {
                        val d = hammingDistance(cluster[i].dHash!!, cluster[j].dHash!!)
                        if (d > maxDistInCluster) maxDistInCluster = d
                    }
                }
                val sorted = cluster.sortedWith(
                    compareBy<PhotoSimilarityItem>(
                        { -it.pixelArea },
                        { -it.fileSize },
                        { if (it.dateTakenMs > 0L) it.dateTakenMs else Long.MAX_VALUE },
                        { it.mediaId }
                    )
                )
                val keep = sorted.first()
                val others = sorted.drop(1)
                DuplicateGroup(
                    groupId = "dhash_${keep.mediaId}",
                    type = DuplicateGroupType.SIMILAR_DHASH,
                    items = sorted,
                    recommendedKeepId = keep.mediaId,
                    defaultSelectedDeleteIds = others.map { it.mediaId }.toSet(),
                    maxHammingDistance = maxDistInCluster,
                    keepReason = computeKeepReason(DuplicateGroupType.SIMILAR_DHASH, keep, others)
                )
            }
            .sortedByDescending { it.reclaimableBytes }
    }
}
