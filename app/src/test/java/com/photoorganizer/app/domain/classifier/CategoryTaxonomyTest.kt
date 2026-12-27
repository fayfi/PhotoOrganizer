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
            AlbumStub("风景与美食", 0),
            AlbumStub("聊天与截图", 7),
            AlbumStub("票据与证件", 0),
            AlbumStub("装修灵感", 4)
        )

        val partition = CategoryTaxonomyHelper.partitionByNonEmpty(
            items = albums,
            nameOf = { it.name },
            countOf = { it.count }
        )

        assertEquals(listOf("人像与日常", "聊天与截图", "装修灵感"), partition.visibleNonEmpty.map { it.name })
        assertEquals(listOf("风景与美食", "票据与证件"), partition.hiddenEmptyNames)
    }

    @Test
    fun defaultTaxonomyIsCleanGenericSixCategoriesAndSpecializedPacksAreOptional() {
        val defaults = DefaultCategories.DEFAULT_RULES
        assertEquals(
            listOf("人像与日常", "风景与美食", "聊天与截图", "笔记与资料", "票据与证件", "壁纸与素材"),
            defaults.map { it.mainCategory }
        )
        assertTrue(defaults.first { it.mainCategory == "票据与证件" }.isPrivacySensitive)

        val career = CategoryPresetPack.CAREER_STUDY.rules()
        val gaming = CategoryPresetPack.GAMING_ACG.rules()
        val creative = CategoryPresetPack.CREATIVE_LIFESTYLE.rules()

        assertTrue(career.any { it.mainCategory == "求职招聘" })
        assertTrue(career.any { it.mainCategory == "AI 与学习专题" })
        assertTrue(gaming.any { it.mainCategory == "游戏记录" })
        assertTrue(creative.any { it.mainCategory == "小说与灵感" })
        assertTrue(creative.any { it.mainCategory == "穿搭参考" })

        val mixed = defaults.mapIndexed { idx, rule ->
            if (idx == 0) rule.copy(isEnabled = false) else rule
        }
        val active = CategoryTaxonomyHelper.filterActiveRules(mixed)
        assertEquals(defaults.size - 1, active.size)
        assertFalse(active.any { it.id == defaults.first().id })
    }

    @Test
    fun legacyUpgradePlanSeedsGenericOnFreshInstallAndPrunesOnlyUnusedLegacyBuiltIns() {
        // 1. Fresh install -> seeds ONLY the 6 generic categories
        val freshPlan = CategoryTaxonomyHelper.planLegacyBuiltInUpgrade(
            existingRules = emptyList(),
            usedPhotoMainCategories = emptySet()
        )
        assertTrue(freshPlan.shouldUpgrade)
        assertTrue(freshPlan.deleteRuleIds.isEmpty())
        assertEquals(6, freshPlan.upsertRules.size)

        // 2. Upgrade from v1.2.2 -> removes unused legacy built-ins, preserves used legacy + custom rules, upserts 6 generic
        val legacyExisting = listOf(
            CategoryRule("life_selfie", "个人生活与宠物", "自拍与生活照", 1, 1, emptyList(), isUserCustom = false),
            CategoryRule("game_nsh_beauty", "游戏记录与美图", "逆水寒_角色美图与修图", 5, 1, emptyList(), isUserCustom = false),
            CategoryRule("writing_novel", "网文写作干货", "网文创作方法与教程", 4, 1, emptyList(), isUserCustom = false),
            CategoryRule("custom_coffee", "咖啡探店", "咖啡探店", 9, 1, listOf("拿铁"), isUserCustom = true)
        )
        val upgradePlan = CategoryTaxonomyHelper.planLegacyBuiltInUpgrade(
            existingRules = legacyExisting,
            usedPhotoMainCategories = setOf("个人生活与宠物")
        )
        assertTrue(upgradePlan.shouldUpgrade)
        // Unused legacy built-in rules deleted; used legacy ("个人生活与宠物") and custom ("咖啡探店") preserved
        assertEquals(setOf("game_nsh_beauty", "writing_novel"), upgradePlan.deleteRuleIds.toSet())
        assertEquals(6, upgradePlan.upsertRules.size)

        // 3. Subsequent launch after generic rules exist -> idempotent no-op
        val postUpgradeExisting = legacyExisting.filterNot { it.id in upgradePlan.deleteRuleIds } + upgradePlan.upsertRules
        val secondPass = CategoryTaxonomyHelper.planLegacyBuiltInUpgrade(
            existingRules = postUpgradeExisting,
            usedPhotoMainCategories = setOf("个人生活与宠物")
        )
        assertFalse(secondPass.shouldUpgrade)
    }
}
