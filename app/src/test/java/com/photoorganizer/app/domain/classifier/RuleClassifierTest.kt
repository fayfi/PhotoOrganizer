package com.photoorganizer.app.domain.classifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleClassifierTest {

    @Test
    fun parsesXiaomiNshScreenshotPackageName() {
        val signal = RuleClassifier.analyze(
            fileName = "Screenshot_2025-03-14-21-30-12-456_com.netease.nshm.jpg",
            filePath = "/storage/emulated/0/DCIM/Screenshots/Screenshot_2025-03-14-21-30-12-456_com.netease.nshm.jpg"
        )
        assertTrue(signal.isScreenshot)
        assertEquals("com.netease.nshm", signal.sourceAppPkg)
        assertEquals("逆水寒手游", signal.sourceAppLabel)
        assertEquals("游戏记录与美图", signal.suggestedMainCategory)
        assertEquals("逆水寒_角色美图与修图", signal.suggestedSubCategory)
        assertEquals("DCIM/Screenshots", signal.folderHint)
        assertTrue(signal.ruleConfidence >= 0.7f)
    }

    @Test
    fun parsesBossZhipinScreenshotToCareerCategory() {
        val signal = RuleClassifier.analyze(
            fileName = "Screenshot_2025-04-01-10-22-05-123_com.hpbr.bosszhipin.png",
            filePath = "/storage/emulated/0/DCIM/Screenshots/Screenshot_2025-04-01-10-22-05-123_com.hpbr.bosszhipin.png"
        )
        assertEquals("com.hpbr.bosszhipin", signal.sourceAppPkg)
        assertEquals("BOSS直聘", signal.sourceAppLabel)
        assertEquals("求职招聘与职业发展", signal.suggestedMainCategory)
        assertEquals("职位JD与HR沟通", signal.suggestedSubCategory)
    }

    @Test
    fun detectsXiaohongshuAndMeituAndWeChatAndMiSharePatterns() {
        val xhs1 = RuleClassifier.analyze(
            fileName = "Camera_XHS_1710234567890.jpg",
            filePath = "/storage/emulated/0/Pictures/RedBook/Camera_XHS_1710234567890.jpg"
        )
        assertTrue(xhs1.isXiaohongshuSave)
        assertEquals("小红书", xhs1.sourceAppLabel)

        val xhs2 = RuleClassifier.analyze(
            fileName = "Camera_1040g008312abc.jpg",
            filePath = "/storage/emulated/0/Pictures/Camera_1040g008312abc.jpg"
        )
        assertTrue(xhs2.isXiaohongshuSave)

        val meitu = RuleClassifier.analyze(
            fileName = "MEITU_20250410_193000.jpg",
            filePath = "/storage/emulated/0/Pictures/Meitu/MEITU_20250410_193000.jpg"
        )
        assertTrue(meitu.isMeituEdit)
        assertEquals("个人生活与宠物", meitu.suggestedMainCategory)

        val wx = RuleClassifier.analyze(
            fileName = "mmexport1712345678901.jpg",
            filePath = "/storage/emulated/0/Pictures/WeiXin/mmexport1712345678901.jpg"
        )
        assertTrue(wx.isWeChatImage)
        assertEquals("Pictures/WeiXin", wx.folderHint)

        val mishare = RuleClassifier.analyze(
            fileName = "IMG_20250501_140000.jpg",
            filePath = "/storage/emulated/0/Download/MiShare/IMG_20250501_140000.jpg",
            hasCameraExif = true
        )
        assertTrue(mishare.isMiShareTransfer)
        assertTrue(mishare.isCameraPhoto)
        assertEquals("Download/MiShare", mishare.folderHint)
    }

    @Test
    fun skipsHiddenTrashAndCachePathsWhileAllowingNormalFolders() {
        assertTrue(RuleClassifier.shouldSkipPath("/storage/emulated/0/DCIM/.globalTrash/img1.jpg"))
        assertTrue(RuleClassifier.shouldSkipPath("/storage/emulated/0/DCIM/.thumbnails/1234.jpg"))
        assertTrue(RuleClassifier.shouldSkipPath("/storage/emulated/0/Pictures/.gs_cache/pic.png"))
        assertTrue(RuleClassifier.shouldSkipPath("/storage/emulated/0/.tmfs/temp.jpg"))
        assertTrue(RuleClassifier.shouldSkipPath("/storage/emulated/0/.android/icon.png"))
        assertTrue(RuleClassifier.shouldSkipPath("/storage/emulated/0/DCIM/Camera/.trashed-1710000-IMG.jpg"))

        assertFalse(RuleClassifier.shouldSkipPath("/storage/emulated/0/DCIM/Camera/IMG_20250501_120000.jpg"))
        assertFalse(RuleClassifier.shouldSkipPath("/storage/emulated/0/DCIM/Screenshots/Screenshot_2025-05-01-12-00-00-111_com.xingin.xhs.jpg"))
        assertFalse(RuleClassifier.shouldSkipPath("/storage/emulated/0/Download/MiShare/photo.jpg"))
        assertNull(
            RuleClassifier.analyze(
                fileName = "IMG_20250501_120000.jpg",
                filePath = "/storage/emulated/0/DCIM/Camera/IMG_20250501_120000.jpg"
            ).sourceAppPkg
        )
    }
}
