package com.photoorganizer.app.domain.classifier

data class CategoryRule(
    val id: String,
    val mainCategory: String,
    val subCategory: String,
    val mainOrder: Int,
    val subOrder: Int,
    val keywords: List<String>,
    val labelHints: List<String> = emptyList(),
    val packageHints: List<String> = emptyList(),
    val isPrivacySensitive: Boolean = false,
    val isUserCustom: Boolean = false,
    val description: String = "",
    val isEnabled: Boolean = true
)

enum class CategoryPresetPack(
    val id: String,
    val displayName: String,
    val subtitle: String
) {
    GENERIC_DEFAULT(
        id = "GENERIC_DEFAULT",
        displayName = "通用默认",
        subtitle = "人像日常、风景美食、聊天截图、笔记资料、票据证件、壁纸素材"
    ),
    CAREER_STUDY(
        id = "CAREER_STUDY",
        displayName = "求职与学习专题",
        subtitle = "求职招聘、AI 与学习专题、笔记资料、票据证件"
    ),
    GAMING_ACG(
        id = "GAMING_ACG",
        displayName = "游戏与二次元专题",
        subtitle = "游戏记录、壁纸与素材、聊天截图、日常"
    ),
    CREATIVE_LIFESTYLE(
        id = "CREATIVE_LIFESTYLE",
        displayName = "创作与穿搭灵感",
        subtitle = "小说与灵感、穿搭参考、壁纸素材、风景美食"
    );

    fun rules(): List<CategoryRule> = when (this) {
        GENERIC_DEFAULT -> DefaultCategories.DEFAULT_RULES
        CAREER_STUDY -> DefaultCategories.CAREER_STUDY_RULES
        GAMING_ACG -> DefaultCategories.GAMING_ACG_RULES
        CREATIVE_LIFESTYLE -> DefaultCategories.CREATIVE_LIFESTYLE_RULES
    }

    companion object {
        fun fromId(id: String?): CategoryPresetPack = when (id) {
            "FULL_DEFAULT", "GENERAL_MINIMAL" -> GENERIC_DEFAULT
            else -> entries.firstOrNull { it.id == id } ?: GENERIC_DEFAULT
        }
    }
}

data class AlbumVisibilityPartition<T>(
    val visibleNonEmpty: List<T>,
    val hiddenEmptyNames: List<String>
)

data class LegacyTaxonomyUpgradePlan(
    val shouldUpgrade: Boolean,
    val deleteRuleIds: List<String> = emptyList(),
    val upsertRules: List<CategoryRule> = emptyList()
)

object CategoryTaxonomyHelper {

    private val TOKEN_SPLIT_REGEX = Regex("""[，,、；;。！？!?\s/·|()（）【】\[\]：:]+""")

    private val CN_TO_VISUAL_LABELS: Map<String, List<String>> = mapOf(
        "猫" to listOf("cat", "kitten", "pet", "feline", "whiskers"),
        "狗" to listOf("dog", "puppy", "pet", "animal"),
        "宠物" to listOf("pet", "cat", "dog", "animal"),
        "咖啡" to listOf("coffee", "drink", "cup", "cafe"),
        "甜品" to listOf("dessert", "cake", "food", "pastry"),
        "美食" to listOf("food", "dish", "meal", "restaurant", "cuisine"),
        "菜谱" to listOf("food", "dish", "meal", "cooking"),
        "装修" to listOf("interior", "furniture", "room", "lamp", "couch", "table"),
        "软装" to listOf("interior", "furniture", "room", "couch", "lamp", "curtain"),
        "家具" to listOf("furniture", "couch", "table", "chair", "desk", "bed", "shelf"),
        "灯光" to listOf("lamp", "light", "interior", "lighting"),
        "瓷砖" to listOf("tile", "floor", "interior", "room"),
        "风景" to listOf("landscape", "mountain", "sky", "beach", "lake", "nature"),
        "海" to listOf("beach", "sea", "coast", "ocean", "sky"),
        "山" to listOf("mountain", "landscape", "nature", "forest"),
        "旅行" to listOf("landscape", "architecture", "mountain", "beach", "travel"),
        "旅游" to listOf("landscape", "architecture", "mountain", "beach", "sky"),
        "穿搭" to listOf("clothing", "dress", "fashion", "shoe", "handbag"),
        "美妆" to listOf("cosmetics", "lipstick", "makeup"),
        "花" to listOf("flower", "plant", "garden", "botany"),
        "植物" to listOf("plant", "flower", "tree", "leaf"),
        "人像" to listOf("person", "face", "portrait", "smile", "selfie"),
        "自拍" to listOf("selfie", "person", "face", "portrait", "smile"),
        "插画" to listOf("illustration", "cartoon", "anime", "drawing", "art"),
        "二次元" to listOf("anime", "cartoon", "illustration", "comics"),
        "壁纸" to listOf("wallpaper", "art", "illustration", "landscape"),
        "车" to listOf("car", "vehicle", "automotive"),
        "书" to listOf("book", "paper", "text", "document"),
        "证件" to listOf("document", "card", "id card", "paper"),
        "票据" to listOf("receipt", "ticket", "barcode", "qr code")
    )

    fun extractDescriptionTokens(description: String): List<String> {
        if (description.isBlank()) return emptyList()
        return description
            .split(TOKEN_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
    }

    fun inferVisualLabelHints(vararg texts: String): List<String> {
        val combined = texts.joinToString(" ")
        if (combined.isBlank()) return emptyList()
        val inferred = LinkedHashSet<String>()
        for ((cnCue, labels) in CN_TO_VISUAL_LABELS) {
            if (combined.contains(cnCue, ignoreCase = true)) {
                inferred.addAll(labels)
            }
        }
        return inferred.toList()
    }

    fun <T> partitionByNonEmpty(
        items: List<T>,
        nameOf: (T) -> String,
        countOf: (T) -> Int
    ): AlbumVisibilityPartition<T> {
        val visible = mutableListOf<T>()
        val hidden = mutableListOf<String>()
        for (item in items) {
            if (countOf(item) > 0) {
                visible.add(item)
            } else {
                hidden.add(nameOf(item))
            }
        }
        return AlbumVisibilityPartition(visibleNonEmpty = visible, hiddenEmptyNames = hidden)
    }

    fun filterActiveRules(rules: List<CategoryRule>): List<CategoryRule> {
        val enabled = rules.filter { it.isEnabled }
        return enabled.ifEmpty { rules }
    }

    /**
     * Plans lossless v1.2.2 -> v1.3.0 category migration:
     * - Fresh install (empty existing rules): seed ONLY the 6 generic default categories.
     * - Upgrade from v1.2.2 legacy overfitted rules: upsert the 6 generic categories,
     *   remove unused legacy built-in rules (isUserCustom == false AND 0 photos referencing their mainCategory),
     *   and preserve any legacy category that already has user photos or user custom edits.
     */
    fun planLegacyBuiltInUpgrade(
        existingRules: List<CategoryRule>,
        usedPhotoMainCategories: Set<String>
    ): LegacyTaxonomyUpgradePlan {
        if (existingRules.isEmpty()) {
            return LegacyTaxonomyUpgradePlan(
                shouldUpgrade = true,
                deleteRuleIds = emptyList(),
                upsertRules = DefaultCategories.DEFAULT_RULES
            )
        }
        val hasLegacyBuiltIn = existingRules.any {
            !it.isUserCustom && it.id in DefaultCategories.LEGACY_V12_RULE_IDS
        }
        val hasGenericDefault = existingRules.any {
            it.id in DefaultCategories.DEFAULT_RULE_IDS
        }
        if (!hasLegacyBuiltIn || hasGenericDefault) {
            return LegacyTaxonomyUpgradePlan(shouldUpgrade = false)
        }
        val unusedLegacyIds = existingRules
            .filter { rule ->
                !rule.isUserCustom &&
                    rule.id in DefaultCategories.LEGACY_V12_RULE_IDS &&
                    rule.mainCategory !in usedPhotoMainCategories
            }
            .map { it.id }
        return LegacyTaxonomyUpgradePlan(
            shouldUpgrade = true,
            deleteRuleIds = unusedLegacyIds,
            upsertRules = DefaultCategories.DEFAULT_RULES
        )
    }
}

object DefaultCategories {
    /**
     * Universal 6-category default taxonomy seeded on fresh installs.
     */
    val MAIN_CATEGORIES: List<String> = listOf(
        "人像与日常",
        "风景与美食",
        "聊天与截图",
        "笔记与资料",
        "票据与证件",
        "壁纸与素材"
    )

    val DEFAULT_RULES: List<CategoryRule> = listOf(
        CategoryRule(
            id = "default_portrait_daily",
            mainCategory = "人像与日常",
            subCategory = "人像与日常",
            mainOrder = 1,
            subOrder = 1,
            keywords = listOf(
                "自拍", "生活照", "日常", "合照", "聚会", "生日", "纪念日", "家人", "朋友", "毕业照",
                "宠物", "猫咪", "小猫", "喵星人", "狗狗", "小狗", "萌宠", "铲屎官",
                "穿搭", "OOTD", "美妆", "口红", "家居", "收纳", "好物"
            ),
            labelHints = listOf(
                "person", "selfie", "smile", "face", "portrait", "human", "hair", "glasses",
                "cat", "kitten", "pet", "dog", "puppy", "mammal", "whiskers", "fur", "animal", "feline",
                "dress", "clothing", "fashion", "shoe", "handbag", "cosmetics", "lipstick", "jewelry"
            ),
            packageHints = listOf("com.android.camera", "com.meitu.meiyancamera", "com.campmobile.snowcamera"),
            description = "自拍人像、亲友合照、萌宠与生活日常随拍"
        ),
        CategoryRule(
            id = "default_scenery_food",
            mainCategory = "风景与美食",
            subCategory = "风景与美食",
            mainOrder = 2,
            subOrder = 1,
            keywords = listOf(
                "旅游", "风景", "景点", "旅游攻略", "路线", "行程", "酒店", "民宿", "海边", "日落",
                "古镇", "公园", "自驾游", "打卡机位",
                "美食", "菜谱", "探店", "咖啡", "奶茶", "甜品", "火锅", "烧烤", "早餐", "晚餐",
                "蛋糕", "面包", "小吃", "餐厅", "烘焙", "做法", "食材", "日料", "烤肉"
            ),
            labelHints = listOf(
                "mountain", "beach", "lake", "sky", "landscape", "sea", "sunset", "architecture",
                "bridge", "coast", "forest", "tower", "temple", "flower", "plant", "garden",
                "food", "dish", "meal", "coffee", "dessert", "cake", "fruit", "cuisine",
                "drink", "restaurant", "noodle", "soup", "salad", "pizza", "sushi"
            ),
            description = "旅行风景、街景建筑、餐厅探店与美食饮品"
        ),
        CategoryRule(
            id = "default_chat_screenshots",
            mainCategory = "聊天与截图",
            subCategory = "聊天与截图",
            mainOrder = 3,
            subOrder = 1,
            keywords = listOf(
                "撤回了一条消息", "语音通话", "视频通话", "群聊", "发送消息", "按住说话", "微信聊天", "聊天记录",
                "截图", "转发", "朋友圈", "微博", "热评", "神评", "吐槽",
                "BOSS直聘", "职位详情", "招聘", "薪资", "底薪", "双休", "五险一金", "面试邀约", "约面", "HR",
                "逆水寒", "素问", "血河", "神相", "九灵", "碎梦", "捏脸", "装扮站", "副本", "团本",
                "秒伤", "交易行", "铜钱", "纹玉", "内功", "打造", "时装", "外观", "天赏", "染色",
                "王者荣耀", "五杀", "MVP", "排位", "巅峰赛", "战绩", "以闪亮之名", "羁绊", "原神", "星穹铁道"
            ),
            labelHints = listOf("screenshot"),
            packageHints = listOf(
                "com.tencent.mm", "com.tencent.mobileqq", "com.xingin.xhs",
                "com.sina.weibo", "com.zhihu.android", "com.douban.frodo",
                "com.ss.android.ugc.aweme", "tv.danmaku.bili",
                "com.ss.android.lark", "com.alibaba.android.rimet",
                "com.android.browser", "com.android.chrome",
                "com.hpbr.bosszhipin", "com.lietou.mishu", "com.taou.maimai", "com.lagou.app", "com.zhaopin.social",
                "com.netease.nshm", "com.netease.nsh", "com.tencent.tmgp.sgame",
                "com.archosaur.vvanna", "com.miHoYo.Yuanshen", "com.miHoYo.hkrpg"
            ),
            description = "社交聊天、应用界面、网页与日常屏幕截图"
        ),
        CategoryRule(
            id = "default_notes_docs",
            mainCategory = "笔记与资料",
            subCategory = "笔记与资料",
            mainOrder = 4,
            subOrder = 1,
            keywords = listOf(
                "笔记", "读书笔记", "书摘", "思维导图", "方法论", "复盘", "知识库", "教程", "干货",
                "清单", "总结", "大纲", "细纲", "写作", "网文", "伏笔", "人设", "黄金三章",
                "个人简历", "简历", "面经", "面试题", "八股文", "作品集", "岗位职责", "任职要求",
                "教育背景", "工作经历", "项目经验", "职业规划",
                "AI", "大模型", "LLM", "Agent", "Prompt", "提示词", "产品经理", "PRD", "需求分析",
                "交互设计", "工作流", "Workflow", "人工智能", "算法", "架构", "原型", "竞品分析",
                "电商", "运营", "转化率", "ROI", "GMV", "流量", "选品", "数据分析", "复购", "私域",
                "学习计划", "时间管理", "自律", "个人成长", "认知", "考研", "考公", "英语", "单词",
                "拍照姿势", "姿势教程", "构图", "调色参数", "影评", "书评", "随笔"
            ),
            labelHints = listOf("paper", "book", "document"),
            description = "文档幻灯片、学习笔记、文章摘录与参考资料"
        ),
        CategoryRule(
            id = "default_receipts_ids",
            mainCategory = "票据与证件",
            subCategory = "票据与证件",
            mainOrder = 5,
            subOrder = 1,
            keywords = listOf(
                "身份证", "居民身份证", "公民身份号码", "签发机关", "证件照", "护照", "驾驶证",
                "毕业证", "学位证", "资格证", "银行卡", "储蓄卡", "信用卡", "社保卡", "医保卡",
                "营业执照", "结婚证", "荣誉证书", "获奖证书", "学生证", "体检报告", "房产证", "户口本",
                "发票", "电子发票", "收据", "账单", "订单编号", "交易单号", "付款成功", "支付成功",
                "转账", "快递", "取件码", "运单号", "车票", "高铁票", "机票", "登机牌",
                "预约成功", "缴费", "水电费", "挂号", "电子凭证", "合同", "凭条", "报销"
            ),
            labelHints = listOf("receipt", "ticket", "barcode", "qr code", "id card", "card"),
            isPrivacySensitive = true,
            description = "订单账单、快递凭条、车票发票与个人证件（默认仅本地）"
        ),
        CategoryRule(
            id = "default_wallpapers_assets",
            mainCategory = "壁纸与素材",
            subCategory = "壁纸与素材",
            mainOrder = 6,
            subOrder = 1,
            keywords = listOf(
                "壁纸", "平板壁纸", "手机壁纸", "锁屏", "头像", "插画", "二次元", "动漫",
                "治愈系", "4K壁纸", "约稿", "立绘", "Q版", "原画", "手绘", "三丽鸥", "线条小狗",
                "贴纸", "文字贴纸", "素材", "抠图", "字体", "边框", "排版", "涂鸦",
                "笔刷", "背景图", "透明底", "模板", "醒图", "美图秀秀", "手账素材",
                "表情包", "哈哈哈", "笑死", "搞笑", "段子", "抽象", "梗图", "熊猫头", "沙雕", "打工人"
            ),
            labelHints = listOf("cartoon", "anime", "illustration", "drawing", "art", "painting", "poster", "fiction", "comics", "meme", "comic", "wallpaper"),
            packageHints = listOf("com.mt.mtxx.mtxx", "com.xt.retouch", "com.meitu.wink"),
            description = "插画壁纸、表情包、头像与修图参考素材"
        )
    )

    val DEFAULT_RULE_IDS: Set<String> = DEFAULT_RULES.map { it.id }.toSet()

    /** Legacy v1.2.x overfitted built-in rule IDs eligible for automatic pruning if unused on upgrade. */
    val LEGACY_V12_RULE_IDS: Set<String> = setOf(
        "life_selfie", "life_id_cert", "life_pets", "life_receipt",
        "career_jd_hr", "career_resume_interview",
        "study_ai_product", "study_ecommerce_ops", "study_reading_growth",
        "writing_novel",
        "game_nsh_beauty", "game_nsh_face", "game_nsh_profile", "game_nsh_dungeon", "game_nsh_cosmetic", "game_hok_vvanna",
        "style_photo_pose", "style_fashion_beauty", "style_home_goods",
        "art_wallpaper", "art_retouch_assets", "art_memes",
        "leisure_travel", "leisure_food", "leisure_reading_social"
    )

    // --- Optional Scene Preset Packs (imported only when user selects a pack in Category Management) ---

    val CAREER_STUDY_RULES: List<CategoryRule> = listOf(
        CategoryRule(
            id = "cs_career",
            mainCategory = "求职招聘",
            subCategory = "求职招聘",
            mainOrder = 1,
            subOrder = 1,
            keywords = listOf(
                "岗位职责", "任职要求", "职位描述", "职位详情", "招聘", "在招", "薪资", "底薪",
                "BOSS直聘", "猎聘", "拉勾", "智联", "脉脉", "面试邀约", "约面", "HR",
                "个人简历", "简历", "面经", "面试题", "八股文", "作品集", "offer", "谈薪", "项目经验", "双休", "五险一金"
            ),
            packageHints = listOf("com.hpbr.bosszhipin", "com.lietou.mishu", "com.taou.maimai", "com.lagou.app", "com.zhaopin.social"),
            description = "岗位 JD、HR 沟通记录、个人简历与面经复盘"
        ),
        CategoryRule(
            id = "cs_ai_study",
            mainCategory = "AI 与学习专题",
            subCategory = "AI 与学习专题",
            mainOrder = 2,
            subOrder = 1,
            keywords = listOf(
                "AI", "大模型", "LLM", "Agent", "Prompt", "提示词", "产品经理", "PRD", "工作流",
                "DeepSeek", "Claude", "Gemini", "Cursor", "RAG", "算法", "架构", "原型",
                "电商", "运营", "转化率", "ROI", "数据分析", "读书笔记", "思维导图", "方法论", "复盘"
            ),
            labelHints = listOf("paper", "book", "document"),
            description = "AI 工具、产品方法论、运营与读书笔记"
        ),
        DEFAULT_RULES.first { it.id == "default_receipts_ids" }.copy(mainOrder = 3),
        DEFAULT_RULES.first { it.id == "default_chat_screenshots" }.copy(
            mainOrder = 4,
            packageHints = listOf("com.tencent.mm", "com.tencent.mobileqq", "com.ss.android.lark", "com.alibaba.android.rimet")
        ),
        DEFAULT_RULES.first { it.id == "default_portrait_daily" }.copy(mainOrder = 5),
        DEFAULT_RULES.first { it.id == "default_scenery_food" }.copy(mainOrder = 6)
    )

    val GAMING_ACG_RULES: List<CategoryRule> = listOf(
        CategoryRule(
            id = "acg_games",
            mainCategory = "游戏记录",
            subCategory = "游戏记录",
            mainOrder = 1,
            subOrder = 1,
            keywords = listOf(
                "逆水寒", "会呼吸的江湖", "素问", "血河", "神相", "九灵", "碎梦", "铁衣", "龙吟",
                "捏脸", "捏脸码", "装扮站", "时装", "外观", "天赏", "染色", "副本", "镜天阁", "秒伤", "交易行", "铜钱", "纹玉", "内功",
                "王者荣耀", "五杀", "MVP", "排位", "巅峰赛", "战绩",
                "以闪亮之名", "羁绊", "原神", "崩坏", "星穹铁道", "恋与深空", "光遇", "蛋仔派对", "抽卡"
            ),
            packageHints = listOf(
                "com.netease.nshm", "com.netease.nsh", "com.tencent.tmgp.sgame",
                "com.archosaur.vvanna", "com.miHoYo.Yuanshen", "com.miHoYo.hkrpg"
            ),
            description = "手游截图、角色捏脸、战绩与外观记录"
        ),
        DEFAULT_RULES.first { it.id == "default_wallpapers_assets" }.copy(mainOrder = 2),
        DEFAULT_RULES.first { it.id == "default_chat_screenshots" }.copy(
            mainOrder = 3,
            packageHints = listOf("com.tencent.mm", "com.tencent.mobileqq", "com.xingin.xhs", "tv.danmaku.bili")
        ),
        DEFAULT_RULES.first { it.id == "default_portrait_daily" }.copy(mainOrder = 4),
        DEFAULT_RULES.first { it.id == "default_scenery_food" }.copy(mainOrder = 5),
        DEFAULT_RULES.first { it.id == "default_receipts_ids" }.copy(mainOrder = 6)
    )

    val CREATIVE_LIFESTYLE_RULES: List<CategoryRule> = listOf(
        CategoryRule(
            id = "cl_novel_writing",
            mainCategory = "小说与灵感",
            subCategory = "小说与灵感",
            mainOrder = 1,
            subOrder = 1,
            keywords = listOf(
                "网文", "写小说", "小说大纲", "大纲", "细纲", "黄金三章", "爽点", "人设",
                "伏笔", "节奏", "签约", "晋江", "起点", "番茄小说", "存稿", "剧情", "冲突",
                "人物塑造", "写作技巧", "脑洞", "章纲", "群像", "影评", "书评", "语录", "文案"
            ),
            description = "小说大纲、人物设定、写作教程与文案灵感"
        ),
        CategoryRule(
            id = "cl_fashion_style",
            mainCategory = "穿搭参考",
            subCategory = "穿搭参考",
            mainOrder = 2,
            subOrder = 1,
            keywords = listOf(
                "穿搭", "OOTD", "口红", "眼影", "粉底", "妆教", "护肤", "显瘦", "显白",
                "连衣裙", "外套", "耳环", "项链", "饰品", "美甲", "试色", "种草",
                "拍照姿势", "姿势教程", "构图", "调色参数", "写真", "氛围感", "家居", "软装", "桌搭"
            ),
            labelHints = listOf("dress", "cosmetics", "lipstick", "jewelry", "fashion", "shoe", "handbag", "clothing"),
            description = "日常穿搭、美妆试色、拍照姿势与软装灵感"
        ),
        DEFAULT_RULES.first { it.id == "default_wallpapers_assets" }.copy(mainOrder = 3),
        DEFAULT_RULES.first { it.id == "default_scenery_food" }.copy(mainOrder = 4),
        DEFAULT_RULES.first { it.id == "default_portrait_daily" }.copy(mainOrder = 5),
        DEFAULT_RULES.first { it.id == "default_receipts_ids" }.copy(mainOrder = 6)
    )
}
