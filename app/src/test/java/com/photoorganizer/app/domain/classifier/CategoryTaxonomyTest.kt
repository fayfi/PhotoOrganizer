package com.photoorganizer.app.domain.classifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryTaxonomyTest {

    private data class AlbumStub(val name: String, val count: Int)

    @Test
    fun hidesEmptyCategoriesAndRetainsNonEmptyAlbums() {
        val albums = listOf(
            AlbumStub("人像与日常", 18),
            AlbumStub("风景与旅行", 0),
            AlbumStub("宠物萌物", 7),
            AlbumStub("美食与探店", 0),
            AlbumStub("装修灵感", 4)
        )

        val partition = CategoryTaxonomyHelper.partitionByNonEmpty(
            items = albums,
            nameOf = { it.name },
            countOf = { it.count }
        )

        assertEquals(listOf("人像与日常", "宠物萌物", "装修灵感"), partition.visibleNonEmpty.map { it.name })
        assertEquals(listOf("风景与旅行", "美食与探店"), partition.hiddenEmptyNames)
    }

    @Test
    fun presetPacksProvideDistinctTaxonomiesAndRespectEnabledFilter() {
        val minimal = CategoryPresetPack.GENERAL_MINIMAL.rules()
        val career = CategoryPresetPack.CAREER_STUDY.rules()
        val gaming = CategoryPresetPack.GAMING_ACG.rules()

        assertTrue(minimal.any { it.mainCategory == "人像与日常" })
        assertTrue(minimal.any { it.mainCategory == "证件与票据" && it.isPrivacySensitive })
        assertTrue(career.any { it.mainCategory == "求职与招聘" })
        assertTrue(gaming.any { it.mainCategory == "二次元插画与壁纸" })

        val mixed = minimal.mapIndexed { idx, rule ->
            if (idx == 0) rule.copy(isEnabled = false) else rule
        }
        val active = CategoryTaxonomyHelper.filterActiveRules(mixed)
        assertEquals(minimal.size - 1, active.size)
        assertFalse(active.any { it.id == minimal.first().id })
    }
}
