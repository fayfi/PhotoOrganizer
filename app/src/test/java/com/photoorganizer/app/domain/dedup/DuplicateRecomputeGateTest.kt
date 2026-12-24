package com.photoorganizer.app.domain.dedup

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DuplicateRecomputeGateTest {

    private fun sampleItem(id: Long, dHash: Long = 0x1111_1111_1111_1111L) = PhotoSimilarityItem(
        mediaId = id,
        filePath = "/storage/emulated/0/DCIM/Camera/img_$id.jpg",
        contentUri = "content://media/external/images/media/$id",
        fileName = "img_$id.jpg",
        fileSize = 500_000L,
        width = 1080,
        height = 1920,
        dateTakenMs = 1_700_000_000_000L + id * 1000L,
        md5Hash = "md5_$id",
        dHash = dHash
    )

    @Test
    fun clusteringDoesNotThrashDuringActiveScanAndRunsOnceWhenScanCompletes() = runTest {
        val photosFlow = MutableStateFlow(listOf(sampleItem(1), sampleItem(2)))
        val isScanningFlow = MutableStateFlow(false)

        var clusterInvocations = 0
        val emittedSizes = mutableListOf<Int>()

        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            DuplicateRecomputeGate.gatedSnapshots(photosFlow, isScanningFlow).collect { snapshot ->
                clusterInvocations++
                emittedSizes.add(snapshot.size)
                // Also run real grouper to verify end-to-end compatibility
                SimilarityGrouper.groupSimilarPhotos(snapshot)
            }
        }

        // 1. Initial startup emission -> runs ONCE
        advanceUntilIdle()
        assertEquals(1, clusterInvocations)
        assertEquals(listOf(2), emittedSizes)

        // 2. Scan starts -> 100 incremental Room upsert emissions while isScanning == true
        isScanningFlow.value = true
        advanceUntilIdle()

        val growing = photosFlow.value.toMutableList()
        for (id in 3L..102L) {
            growing.add(sampleItem(id))
            photosFlow.value = growing.toList()
            advanceUntilIdle()
        }

        // Clustering MUST NOT have run a single time during the active scan!
        assertEquals(1, clusterInvocations)

        // 3. Scan completes -> clustering runs EXACTLY ONCE on the final 102-photo snapshot
        isScanningFlow.value = false
        advanceUntilIdle()
        assertEquals(2, clusterInvocations)
        assertEquals(listOf(2, 102), emittedSizes)

        // 4. Category/triage metadata update producing an identical PhotoSimilarityItem list -> 0 extra runs
        photosFlow.value = growing.toList()
        advanceUntilIdle()
        assertEquals(2, clusterInvocations)

        // 5. User deletes 1 photo while not scanning -> recomputes immediately
        photosFlow.value = growing.dropLast(1)
        advanceUntilIdle()
        assertEquals(3, clusterInvocations)
        assertEquals(listOf(2, 102, 101), emittedSizes)

        job.cancel()
    }
}
