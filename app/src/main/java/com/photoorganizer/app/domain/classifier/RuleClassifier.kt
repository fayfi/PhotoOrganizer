package com.photoorganizer.app.domain.classifier

/**
 * Layer-1 deterministic rule engine (0 token, instant).
 * Parses Xiaomi/HyperOS/Android screenshot package names, Xiaohongshu/Meitu/WeChat prefixes,
 * camera EXIF hints, and folder hints; also identifies hidden/cache/trash paths to skip.
 */
data class RuleSignal(
    val sourceAppPkg: String? = null,
    val sourceAppLabel: String? = null,
    val isScreenshot: Boolean = false,
    val isXiaohongshuSave: Boolean = false,
    val isMeituEdit: Boolean = false,
    val isCameraPhoto: Boolean = false,
    val isWeChatImage: Boolean = false,
    val isMiShareTransfer: Boolean = false,
    val folderHint: String? = null,
    val suggestedMainCategory: String? = null,
    val suggestedSubCategory: String? = null,
    val ruleConfidence: Float = 0f,
    val reason: String = ""
)

object RuleClassifier {

    // Matches Xiaomi / MIUI / HyperOS / ColorOS screenshot names with trailing package name:
    // e.g. Screenshot_2025-03-14-21-30-12-456_com.netease.nshm.jpg
    // or   Screenshot_20250314_213012_com.xingin.xhs.png
    private val XIAOMI_SCREENSHOT_PKG_REGEX = Regex(
        pattern = """^Screenshot[_-]\d{4}[-_]?\d{2}[-_]?\d{2}[-_]\d{2}[-_]?\d{2}[-_]?\d{2}(?:[-_]\d{1,4})?_([a-zA-Z][a-zA-Z0-9_]*(?:\.[a-zA-Z0-9_]+)+)(?:[-_]\w+)?\.[a-zA-Z0-9]+$""",
        option = RegexOption.IGNORE_CASE
    )

    // Fallback screenshot regex when package name appears after last underscore
    private val GENERIC_PKG_IN_FILENAME_REGEX = Regex(
        pattern = """_((?:com|cn|org|net|io|tv|me|jp)\.[a-zA-Z0-9_]+(?:\.[a-zA-Z0-9_]+)+)(?:\.[^.]+)?$""",
        option = RegexOption.IGNORE_CASE
    )

    private val KNOWN_PACKAGES: Map<String, Pair<String, Pair<String, String>?>> = mapOf(
        "com.netease.nshm" to ("逆水寒手游" to ("游戏记录与美图" to "逆水寒_角色美图与修图")),
        "com.netease.nsh" to ("逆水寒" to ("游戏记录与美图" to "逆水寒_角色美图与修图")),
        "com.tencent.tmgp.sgame" to ("王者荣耀" to ("游戏记录与美图" to "王者荣耀与以闪亮之名")),
        "com.archosaur.vvanna" to ("以闪亮之名" to ("游戏记录与美图" to "王者荣耀与以闪亮之名")),
        "com.miHoYo.Yuanshen" to ("原神" to ("游戏记录与美图" to "王者荣耀与以闪亮之名")),
        "com.miHoYo.hkrpg" to ("崩坏：星穹铁道" to ("游戏记录与美图" to "王者荣耀与以闪亮之名")),
        "com.hpbr.bosszhipin" to ("BOSS直聘" to ("求职招聘与职业发展" to "职位JD与HR沟通")),
        "com.lietou.mishu" to ("猎聘" to ("求职招聘与职业发展" to "职位JD与HR沟通")),
        "com.taou.maimai" to ("脉脉" to ("求职招聘与职业发展" to "职位JD与HR沟通")),
        "com.lagou.app" to ("拉勾招聘" to ("求职招聘与职业发展" to "职位JD与HR沟通")),
        "com.zhaopin.social" to ("智联招聘" to ("求职招聘与职业发展" to "职位JD与HR沟通")),
        "com.xingin.xhs" to ("小红书" to null),
        "com.tencent.mm" to ("微信" to null),
        "com.tencent.mobileqq" to ("QQ" to null),
        "com.ss.android.ugc.aweme" to ("抖音" to null),
        "tv.danmaku.bili" to ("哔哩哔哩" to null),
        "com.sina.weibo" to ("微博" to ("旅游美食与休闲阅读" to "故事影评与社区随笔")),
        "com.zhihu.android" to ("知乎" to ("旅游美食与休闲阅读" to "故事影评与社区随笔")),
        "com.douban.frodo" to ("豆瓣" to ("旅游美食与休闲阅读" to "故事影评与社区随笔")),
        "com.mt.mtxx.mtxx" to ("美图秀秀" to ("插画壁纸与修图素材" to "修图素材与文字贴纸")),
        "com.xt.retouch" to ("醒图" to ("插画壁纸与修图素材" to "修图素材与文字贴纸")),
        "com.meitu.wink" to ("Wink" to ("插画壁纸与修图素材" to "修图素材与文字贴纸")),
        "com.taobao.taobao" to ("淘宝" to ("摄影穿搭与美妆种草" to "穿搭美妆与饰品")),
        "com.xunmeng.pinduoduo" to ("拼多多" to ("摄影穿搭与美妆种草" to "家居收纳与好物")),
        "com.ss.android.lark" to ("飞书" to null),
        "com.alibaba.android.rimet" to ("钉钉" to null),
        "com.android.browser" to ("浏览器" to null),
        "com.android.chrome" to ("Chrome" to null),
        "com.miui.gallery" to ("小米相册" to null)
    )

    private val SKIP_SEGMENTS = listOf(
        ".globalt",
        ".globaltrash",
        ".thumbnails",
        ".tmfs",
        ".android",
        ".trash",
        ".trashed",
        "android/data",
        "android/obb",
        "/cache/",
        "/.cache/"
    )

    /**
     * Returns true if the given file path belongs to a hidden, cache, or system trash folder
     * that should be excluded from scanning by default.
     */
    fun shouldSkipPath(filePath: String): Boolean {
        val normalized = filePath.replace('\\', '/').lowercase()
        if (SKIP_SEGMENTS.any { normalized.contains(it) }) return true

        val segments = normalized.split('/')
        for (seg in segments) {
            if (seg.isEmpty()) continue
            // Skip hidden directories like .globalTrash, .thumbnails, .gs*, .tmfs, .android
            if (seg.startsWith(".gs") || seg.startsWith(".tmfs") || seg == ".globaltrash" ||
                seg == ".thumbnails" || seg == ".android" || seg == ".trash"
            ) {
                return true
            }
            // Any hidden directory (not the file itself unless trashed)
            if (seg.startsWith(".") && seg != segments.last()) {
                return true
            }
            // MediaStore trashed filename prefix (.trashed-...)
            if (seg.startsWith(".trashed-")) {
                return true
            }
        }
        return false
    }

    fun analyze(
        fileName: String,
        filePath: String,
        hasCameraExif: Boolean = false
    ): RuleSignal {
        val normalizedPath = filePath.replace('\\', '/')
        val lowerPath = normalizedPath.lowercase()
        val lowerName = fileName.lowercase()

        var pkg: String? = null
        var appLabel: String? = null
        var isScreenshot = lowerName.startsWith("screenshot") || lowerPath.contains("/screenshots/")
        var isXhs = false
        var isMeitu = false
        var isCamera = hasCameraExif
        var isWeChat = false
        val isMiShare = lowerPath.contains("/download/mishare/") || lowerPath.contains("/mishare/")

        val reasons = mutableListOf<String>()
        var suggestedMain: String? = null
        var suggestedSub: String? = null
        var confidence = 0f

        // 1. Extract Xiaomi/Android screenshot package name
        val screenshotMatch = XIAOMI_SCREENSHOT_PKG_REGEX.find(fileName)
            ?: if (isScreenshot) GENERIC_PKG_IN_FILENAME_REGEX.find(fileName) else null
        if (screenshotMatch != null) {
            pkg = screenshotMatch.groupValues[1]
            isScreenshot = true
            val known = KNOWN_PACKAGES[pkg]
            if (known != null) {
                appLabel = known.first
                reasons.add("截图来源:${known.first}($pkg)")
                if (known.second != null) {
                    suggestedMain = known.second!!.first
                    suggestedSub = known.second!!.second
                    confidence = maxOf(confidence, 0.72f)
                }
            } else {
                appLabel = pkg.substringAfterLast('.')
                reasons.add("截图包名:$pkg")
            }
        }

        // 2. Xiaohongshu saved image patterns
        if (lowerName.startsWith("camera_xhs_") || lowerName.startsWith("camera_1040g") ||
            lowerName.startsWith("xhs_") || lowerPath.contains("/redbook/") || lowerPath.contains("/xiaohongshu/")
        ) {
            isXhs = true
            if (appLabel == null) appLabel = "小红书"
            if (pkg == null) pkg = "com.xingin.xhs"
            reasons.add("小红书保存图片")
        }

        // 3. Meitu / Retouch patterns
        if (lowerName.startsWith("meitu_") || lowerName.startsWith("mtxx_") || lowerName.startsWith("xt_") ||
            lowerPath.contains("/meitu/") || lowerPath.contains("/xingtu/")
        ) {
            isMeitu = true
            if (appLabel == null) appLabel = "美图/修图"
            reasons.add("美图修图导出")
            if (suggestedMain == null) {
                suggestedMain = "个人生活与宠物"
                suggestedSub = "自拍与生活照"
                confidence = maxOf(confidence, 0.50f)
            }
        }

        // 4. WeChat image patterns
        if (lowerName.startsWith("mmexport") || lowerName.startsWith("wx_camera_") ||
            lowerPath.contains("/pictures/weixin/") || lowerPath.contains("/tencent/micromsg/")
        ) {
            isWeChat = true
            if (appLabel == null) appLabel = "微信"
            if (pkg == null) pkg = "com.tencent.mm"
            reasons.add("微信保存图片")
        }

        // 5. Folder hints
        val folderHint = when {
            lowerPath.contains("/dcim/screenshots/") -> "DCIM/Screenshots"
            lowerPath.contains("/dcim/camera/") -> {
                isCamera = true
                "DCIM/Camera"
            }
            lowerPath.contains("/download/mishare/") -> "Download/MiShare"
            lowerPath.contains("/pictures/weixin/") -> "Pictures/WeiXin"
            lowerPath.contains("/pictures/screenshots/") -> "Pictures/Screenshots"
            else -> null
        }

        // 6. Camera filename pattern (IMG_YYYYMMDD_HHMMSS, MVIMG_, PXL_)
        if (!isScreenshot && (lowerName.startsWith("img_") || lowerName.startsWith("mvimg_") || lowerName.startsWith("pxl_"))) {
            if (folderHint == "DCIM/Camera" || hasCameraExif) {
                isCamera = true
            }
        }

        if (isCamera && !isScreenshot && suggestedMain == null) {
            reasons.add(if (hasCameraExif) "相机EXIF直出" else "相机目录照片")
            suggestedMain = "个人生活与宠物"
            suggestedSub = "自拍与生活照"
            confidence = maxOf(confidence, 0.42f)
        }

        if (isMiShare) {
            reasons.add("小米互传文件")
        }

        return RuleSignal(
            sourceAppPkg = pkg,
            sourceAppLabel = appLabel,
            isScreenshot = isScreenshot,
            isXiaohongshuSave = isXhs,
            isMeituEdit = isMeitu,
            isCameraPhoto = isCamera,
            isWeChatImage = isWeChat,
            isMiShareTransfer = isMiShare,
            folderHint = folderHint,
            suggestedMainCategory = suggestedMain,
            suggestedSubCategory = suggestedSub,
            ruleConfidence = confidence,
            reason = reasons.joinToString(" · ")
        )
    }
}
