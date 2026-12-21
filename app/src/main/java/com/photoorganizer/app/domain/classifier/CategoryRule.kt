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
    FULL_DEFAULT(
        id = "FULL_DEFAULT",
        displayName = "全面精选包",
        subtitle = "8 大生活/求职/学习/游戏全场景分类"
    ),
    GENERAL_MINIMAL(
        id = "GENERAL_MINIMAL",
        displayName = "通用极简包",
        subtitle = "人像、风景、宠物、美食、截图、证件"
    ),
    CAREER_STUDY(
        id = "CAREER_STUDY",
        displayName = "效率求职包",
        subtitle = "求职简历、面经笔记、AI 资料、工作凭证"
    ),
    GAMING_ACG(
        id = "GAMING_ACG",
        displayName = "游戏二次元包",
        subtitle = "游戏截图、角色捏脸、插画壁纸、表情包"
    );

    fun rules(): List<CategoryRule> = when (this) {
        FULL_DEFAULT -> DefaultCategories.DEFAULT_RULES
        GENERAL_MINIMAL -> DefaultCategories.GENERAL_MINIMAL_RULES
        CAREER_STUDY -> DefaultCategories.CAREER_STUDY_RULES
        GAMING_ACG -> DefaultCategories.GAMING_ACG_RULES
    }

    companion object {
        fun fromId(id: String?): CategoryPresetPack =
            entries.firstOrNull { it.id == id } ?: FULL_DEFAULT
    }
}

data class AlbumVisibilityPartition<T>(
    val visibleNonEmpty: List<T>,
    val hiddenEmptyNames: List<String>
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
        "证件" to listOf("document", "card", "id card", "paper")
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
}

object DefaultCategories {
    val MAIN_CATEGORIES: List<String> = listOf(
        "个人生活与宠物",
        "求职招聘与职业发展",
        "学习笔记与AI产品干货",
        "网文写作干货",
        "游戏记录与美图",
        "摄影穿搭与美妆种草",
        "插画壁纸与修图素材",
        "旅游美食与休闲阅读"
    )

    val DEFAULT_RULES: List<CategoryRule> = listOf(
        // 1. 个人生活与宠物
        CategoryRule(
            id = "life_selfie",
            mainCategory = "个人生活与宠物",
            subCategory = "自拍与生活照",
            mainOrder = 1,
            subOrder = 1,
            keywords = listOf("自拍", "生活照", "日常", "合照", "聚会", "生日", "纪念日", "家人", "朋友", "毕业照"),
            labelHints = listOf("person", "selfie", "smile", "face", "portrait", "human", "hair", "glasses"),
            packageHints = listOf("com.android.camera", "com.meitu.meiyancamera", "com.campmobile.snowcamera"),
            description = "人物自拍、亲友合照与日常生活瞬间"
        ),
        CategoryRule(
            id = "life_id_cert",
            mainCategory = "个人生活与宠物",
            subCategory = "证件与证书",
            mainOrder = 1,
            subOrder = 2,
            keywords = listOf(
                "身份证", "居民身份证", "公民身份号码", "签发机关", "证件照", "护照", "驾驶证",
                "毕业证", "学位证", "资格证", "银行卡", "社保卡", "营业执照", "结婚证",
                "荣誉证书", "获奖证书", "学生证", "体检报告", "房产证", "户口本"
            ),
            labelHints = listOf("document", "card", "paper", "id card"),
            isPrivacySensitive = true,
            description = "身份证、护照、证书与隐私证件（绝不上云）"
        ),
        CategoryRule(
            id = "life_pets",
            mainCategory = "个人生活与宠物",
            subCategory = "猫咪萌宠",
            mainOrder = 1,
            subOrder = 3,
            keywords = listOf("猫咪", "猫", "喵星人", "布偶猫", "英短", "美短", "橘猫", "暹罗", "小猫", "萌宠", "宠物", "铲屎官", "狗狗", "小狗", "猫粮", "猫砂"),
            labelHints = listOf("cat", "kitten", "pet", "dog", "puppy", "mammal", "whiskers", "fur", "animal", "feline"),
            description = "猫咪、狗狗及萌宠日常照片"
        ),
        CategoryRule(
            id = "life_receipt",
            mainCategory = "个人生活与宠物",
            subCategory = "生活记录与凭证",
            mainOrder = 1,
            subOrder = 4,
            keywords = listOf(
                "发票", "电子发票", "收据", "账单", "订单编号", "交易单号", "付款成功", "支付成功",
                "转账", "快递", "取件码", "运单号", "车票", "高铁票", "机票", "登机牌",
                "预约成功", "缴费", "水电费", "医保", "挂号", "电子凭证", "合同", "凭条"
            ),
            labelHints = listOf("receipt", "ticket", "barcode", "qr code"),
            isPrivacySensitive = true,
            description = "电子发票、支付账单、车票与生活凭证"
        ),

        // 2. 求职招聘与职业发展
        CategoryRule(
            id = "career_jd_hr",
            mainCategory = "求职招聘与职业发展",
            subCategory = "职位JD与HR沟通",
            mainOrder = 2,
            subOrder = 1,
            keywords = listOf(
                "岗位职责", "任职要求", "职位描述", "职位详情", "招聘", "在招", "薪资", "底薪",
                "BOSS直聘", "猎聘", "拉勾", "智联", "脉脉", "面试邀约", "约面", "HR",
                "投递简历", "实习生", "校招", "社招", "内推", "双休", "五险一金", "工作地点"
            ),
            packageHints = listOf("com.hpbr.bosszhipin", "com.lietou.mishu", "com.taou.maimai", "com.lagou.app", "com.zhaopin.social"),
            description = "招聘岗位描述、薪资福利与 HR 聊天截图"
        ),
        CategoryRule(
            id = "career_resume_interview",
            mainCategory = "求职招聘与职业发展",
            subCategory = "简历模板与面经干货",
            mainOrder = 2,
            subOrder = 2,
            keywords = listOf(
                "个人简历", "简历", "简历模板", "教育背景", "工作经历", "项目经验", "面经",
                "面试题", "八股文", "自我介绍", "求职", "作品集", "笔试", "面试复盘",
                "谈薪", "offer", "一面", "二面", "终面", "简历优化", "职业规划"
            ),
            isPrivacySensitive = false,
            description = "简历模板、面试经验复盘与求职干货"
        ),

        // 3. 学习笔记与AI产品干货
        CategoryRule(
            id = "study_ai_product",
            mainCategory = "学习笔记与AI产品干货",
            subCategory = "AI与产品学习",
            mainOrder = 3,
            subOrder = 1,
            keywords = listOf(
                "AI", "大模型", "LLM", "Agent", "Prompt", "提示词", "产品经理", "PRD",
                "需求分析", "交互设计", "ChatGPT", "Claude", "DeepSeek", "Gemini", "Cursor",
                "RAG", "工作流", "Workflow", "人工智能", "算法", "架构", "原型", "竞品分析",
                "用户画像", "AIGC", "智能体", "MCP", "微调"
            ),
            description = "AI 工具、大模型提示词、产品经理与原型干货"
        ),
        CategoryRule(
            id = "study_ecommerce_ops",
            mainCategory = "学习笔记与AI产品干货",
            subCategory = "电商与运营资料",
            mainOrder = 3,
            subOrder = 2,
            keywords = listOf(
                "电商", "运营", "转化率", "ROI", "GMV", "流量", "选品", "爆款", "投流",
                "千川", "抖店", "淘宝运营", "拼多多", "小红书运营", "涨粉", "复购", "私域",
                "获客", "留存", "漏斗", "数据分析", "直播带货", "起号", "变现", "IP打造"
            ),
            description = "电商选品、流量运营与数据分析资料"
        ),
        CategoryRule(
            id = "study_reading_growth",
            mainCategory = "学习笔记与AI产品干货",
            subCategory = "读书笔记与个人成长",
            mainOrder = 3,
            subOrder = 3,
            keywords = listOf(
                "读书笔记", "书摘", "思维导图", "笔记", "认知", "复盘", "效率", "时间管理",
                "方法论", "书单", "摘抄", "知识库", "Notion", "Obsidian", "英语", "单词",
                "考研", "考公", "学习计划", "自律", "个人成长", "框架"
            ),
            description = "读书摘抄、思维导图与个人成长笔记"
        ),

        // 4. 网文写作干货
        CategoryRule(
            id = "writing_novel",
            mainCategory = "网文写作干货",
            subCategory = "网文创作方法与教程",
            mainOrder = 4,
            subOrder = 1,
            keywords = listOf(
                "网文", "写小说", "小说大纲", "大纲", "细纲", "黄金三章", "爽点", "人设",
                "伏笔", "节奏", "签约", "晋江", "起点", "番茄小说", "七猫", "存稿",
                "剧情", "冲突", "人物塑造", "写作技巧", "脑洞", "梗概", "书名", "简介",
                "码字", "过稿", "章纲", "开头", "拉扯感", "群像"
            ),
            description = "小说大纲、人设伏笔与网文写作教程"
        ),

        // 5. 游戏记录与美图
        CategoryRule(
            id = "game_nsh_beauty",
            mainCategory = "游戏记录与美图",
            subCategory = "逆水寒_角色美图与修图",
            mainOrder = 5,
            subOrder = 1,
            keywords = listOf(
                "逆水寒", "会呼吸的江湖", "大宋", "素问", "血河", "神相", "九灵", "碎梦",
                "铁衣", "龙吟", "玄机", "沧澜", "潮光", "角色美图", "逆水寒拍照", "成女", "成男"
            ),
            packageHints = listOf("com.netease.nshm", "com.netease.nsh"),
            description = "逆水寒角色拍照与美图修图"
        ),
        CategoryRule(
            id = "game_nsh_face",
            mainCategory = "游戏记录与美图",
            subCategory = "逆水寒_捏脸与发型对比",
            mainOrder = 5,
            subOrder = 2,
            keywords = listOf(
                "捏脸", "捏脸数据", "捏脸码", "装扮站", "染发", "发型对比", "脸型",
                "瞳孔", "唇妆", "眼妆", "妆容数据", "销冠", "绝美捏脸", "逆水寒捏脸", "拉条"
            ),
            packageHints = listOf("com.netease.nshm"),
            description = "捏脸数据码、装扮站妆容与发型对比"
        ),
        CategoryRule(
            id = "game_nsh_profile",
            mainCategory = "游戏记录与美图",
            subCategory = "逆水寒_个人主页与合照",
            mainOrder = 5,
            subOrder = 3,
            keywords = listOf(
                "个人主页", "装评", "馆藏", "情缘", "结义", "师徒", "帮会", "亲密度",
                "风雅", "庄园", "合照", "双人动作", "好友", "身份等级", "江湖风景"
            ),
            packageHints = listOf("com.netease.nshm"),
            description = "角色主页、装评馆藏与情缘好友合照"
        ),
        CategoryRule(
            id = "game_nsh_dungeon",
            mainCategory = "游戏记录与美图",
            subCategory = "逆水寒_日常副本与交易行",
            mainOrder = 5,
            subOrder = 4,
            keywords = listOf(
                "副本", "舞阳城", "镜天阁", "永夜星都", "团本", "伤害统计", "秒伤",
                "交易行", "铜钱", "纹玉", "拍卖", "掉落", "打造", "特技", "内功",
                "词条", "装备", "战力", "秘境", "风云令", "通关", "首通"
            ),
            packageHints = listOf("com.netease.nshm"),
            description = "团本伤害统计、内功词条与交易行记录"
        ),
        CategoryRule(
            id = "game_nsh_cosmetic",
            mainCategory = "游戏记录与美图",
            subCategory = "逆水寒_外观图鉴攻略",
            mainOrder = 5,
            subOrder = 5,
            keywords = listOf(
                "外观", "时装", "礼盒", "祥瑞", "坐骑", "天赏", "天赏石", "染色",
                "染膏", "穿搭码", "返场", "外观图鉴", "商城", "衣品值", "白发", "黑发"
            ),
            packageHints = listOf("com.netease.nshm"),
            description = "时装礼盒、染色方案与天赏外观攻略"
        ),
        CategoryRule(
            id = "game_hok_vvanna",
            mainCategory = "游戏记录与美图",
            subCategory = "王者荣耀与以闪亮之名",
            mainOrder = 5,
            subOrder = 6,
            keywords = listOf(
                "王者荣耀", "王者", "五杀", "MVP", "排位", "巅峰赛", "战绩", "荣耀王者",
                "以闪亮之名", "闪亮", "染盘", "羁绊", "套装", "时尚对决", "家园",
                "原神", "崩坏", "星穹铁道", "恋与深空", "光遇", "蛋仔派对"
            ),
            packageHints = listOf("com.tencent.tmgp.sgame", "com.archosaur.vvanna", "com.miHoYo.Yuanshen", "com.miHoYo.hkrpg"),
            description = "王者战绩、以闪亮之名与其他手游记录"
        ),

        // 6. 摄影穿搭与美妆种草
        CategoryRule(
            id = "style_photo_pose",
            mainCategory = "摄影穿搭与美妆种草",
            subCategory = "摄影姿势与策划灵感",
            mainOrder = 6,
            subOrder = 1,
            keywords = listOf(
                "拍照姿势", "姿势教程", "构图", "机位", "调色", "调色参数", "醒图参数",
                "约拍", "写真", "拍摄策划", "氛围感", "光影", "胶片", "拍立得", "摄影技巧", "打卡机位"
            ),
            description = "拍照姿势参考、调色参数与摄影机位"
        ),
        CategoryRule(
            id = "style_fashion_beauty",
            mainCategory = "摄影穿搭与美妆种草",
            subCategory = "穿搭美妆与饰品",
            mainOrder = 6,
            subOrder = 2,
            keywords = listOf(
                "穿搭", "OOTD", "口红", "眼影", "粉底", "妆教", "护肤", "显瘦", "显白",
                "连衣裙", "外套", "耳环", "项链", "手链", "饰品", "美甲", "试色",
                "种草", "同款", "包包", "鞋子", "防晒", "腮红", "高光"
            ),
            labelHints = listOf("dress", "cosmetics", "lipstick", "jewelry", "fashion", "shoe", "handbag", "clothing", "sunglasses"),
            description = "日常穿搭 OOTD、美妆试色与饰品好物"
        ),
        CategoryRule(
            id = "style_home_goods",
            mainCategory = "摄影穿搭与美妆种草",
            subCategory = "家居收纳与好物",
            mainOrder = 6,
            subOrder = 3,
            keywords = listOf(
                "收纳", "家居", "好物", "好物推荐", "租房改造", "改造", "桌搭", "书桌",
                "卧室", "厨房", "平价好物", "购物清单", "测评", "宜家", "装修", "软装",
                "香薰", "台灯", "杯子", "整理"
            ),
            labelHints = listOf("furniture", "desk", "room", "couch", "lamp", "bed", "shelf", "table", "interior"),
            description = "家居软装、桌面收纳与生活好物种草"
        ),

        // 7. 插画壁纸与修图素材
        CategoryRule(
            id = "art_wallpaper",
            mainCategory = "插画壁纸与修图素材",
            subCategory = "二次元插画与可爱壁纸",
            mainOrder = 7,
            subOrder = 1,
            keywords = listOf(
                "壁纸", "平板壁纸", "手机壁纸", "锁屏", "头像", "插画", "二次元", "动漫",
                "治愈系", "可爱", "4K壁纸", "约稿", "立绘", "Q版", "原画", "手绘", "三丽鸥", "线条小狗"
            ),
            labelHints = listOf("cartoon", "anime", "illustration", "drawing", "art", "painting", "poster", "fiction", "comics"),
            description = "二次元插画、头像与手机平板壁纸"
        ),
        CategoryRule(
            id = "art_retouch_assets",
            mainCategory = "插画壁纸与修图素材",
            subCategory = "修图素材与文字贴纸",
            mainOrder = 7,
            subOrder = 2,
            keywords = listOf(
                "贴纸", "文字贴纸", "素材", "抠图", "字体", "边框", "排版", "涂鸦",
                "笔刷", "背景图", "透明底", "模板", "醒图", "美图秀秀", "拼图", "手账素材", "水印"
            ),
            packageHints = listOf("com.mt.mtxx.mtxx", "com.xt.retouch", "com.meitu.wink"),
            description = "贴纸模板、字体排版与修图素材"
        ),
        CategoryRule(
            id = "art_memes",
            mainCategory = "插画壁纸与修图素材",
            subCategory = "表情包与搞笑段子",
            mainOrder = 7,
            subOrder = 3,
            keywords = listOf(
                "表情包", "哈哈哈", "笑死", "搞笑", "段子", "抽象", "梗图", "熊猫头",
                "沙雕", "发疯", "摸鱼", "打工人", "破防", "救命", "无语", "离谱", "好笑", "梗"
            ),
            labelHints = listOf("meme", "comic"),
            description = "趣味表情包、抽象梗图与搞笑段子"
        ),

        // 8. 旅游美食与休闲阅读
        CategoryRule(
            id = "leisure_travel",
            mainCategory = "旅游美食与休闲阅读",
            subCategory = "旅游攻略与路线",
            mainOrder = 8,
            subOrder = 1,
            keywords = listOf(
                "旅游", "攻略", "旅游攻略", "路线", "景点", "酒店", "民宿", "行程", "避坑",
                "云南", "抚仙湖", "大理", "丽江", "成都", "重庆", "西安", "杭州", "三亚",
                "海边", "门票", "古镇", "公园", "日落", "自驾游", "特种兵旅游", "游玩"
            ),
            labelHints = listOf("mountain", "beach", "lake", "sky", "landscape", "sea", "sunset", "architecture", "bridge", "coast", "forest", "tower", "temple"),
            description = "旅行风景、城市攻略与出行路线"
        ),
        CategoryRule(
            id = "leisure_food",
            mainCategory = "旅游美食与休闲阅读",
            subCategory = "美食与菜谱",
            mainOrder = 8,
            subOrder = 2,
            keywords = listOf(
                "美食", "菜谱", "探店", "奶茶", "咖啡", "甜品", "火锅", "烧烤", "好吃",
                "做法", "食材", "减脂餐", "早餐", "晚餐", "蛋糕", "面包", "小吃", "餐厅",
                "推荐菜", "下饭菜", "烤肉", "日料", "烘焙"
            ),
            labelHints = listOf("food", "dish", "meal", "coffee", "dessert", "cake", "fruit", "cuisine", "drink", "restaurant", "noodle", "soup", "salad", "pizza", "sushi"),
            description = "美食探店、咖啡甜品与家常菜谱"
        ),
        CategoryRule(
            id = "leisure_reading_social",
            mainCategory = "旅游美食与休闲阅读",
            subCategory = "故事影评与社区随笔",
            mainOrder = 8,
            subOrder = 3,
            keywords = listOf(
                "影评", "书评", "剧评", "电影", "电视剧", "综艺", "豆瓣", "微博", "知乎",
                "随笔", "散文", "故事", "语录", "文案", "句子", "神评", "热评", "吐槽",
                "心情", "日记", "安利", "片单", "书单推荐"
            ),
            packageHints = listOf("com.sina.weibo", "com.zhihu.android", "com.douban.frodo"),
            description = "书影评价、社区热评与随笔文案"
        )
    )

    val GENERAL_MINIMAL_RULES: List<CategoryRule> = listOf(
        CategoryRule(
            id = "gen_portrait",
            mainCategory = "人像与日常",
            subCategory = "自拍与合照",
            mainOrder = 1,
            subOrder = 1,
            keywords = listOf("自拍", "生活照", "日常", "合照", "聚会", "生日", "家人", "朋友"),
            labelHints = listOf("person", "selfie", "smile", "face", "portrait", "human"),
            packageHints = listOf("com.android.camera", "com.meitu.meiyancamera"),
            description = "人物自拍、聚会合照与日常生活照"
        ),
        CategoryRule(
            id = "gen_scenery",
            mainCategory = "风景与旅行",
            subCategory = "自然风光与游记",
            mainOrder = 2,
            subOrder = 1,
            keywords = listOf("旅游", "风景", "日落", "海边", "山川", "景点", "酒店", "行程", "攻略"),
            labelHints = listOf("mountain", "beach", "lake", "sky", "landscape", "sea", "sunset", "architecture", "forest"),
            description = "自然风景、城市街拍与旅行攻略"
        ),
        CategoryRule(
            id = "gen_pets",
            mainCategory = "宠物萌物",
            subCategory = "猫狗与动物",
            mainOrder = 3,
            subOrder = 1,
            keywords = listOf("猫", "猫咪", "小猫", "狗", "小狗", "宠物", "萌宠", "铲屎官"),
            labelHints = listOf("cat", "kitten", "pet", "dog", "puppy", "animal", "whiskers", "feline"),
            description = "猫咪、狗狗及可爱小动物照片"
        ),
        CategoryRule(
            id = "gen_food",
            mainCategory = "美食与探店",
            subCategory = "餐饮与菜谱",
            mainOrder = 4,
            subOrder = 1,
            keywords = listOf("美食", "菜谱", "探店", "咖啡", "奶茶", "甜品", "火锅", "烧烤", "早餐", "餐厅"),
            labelHints = listOf("food", "dish", "meal", "coffee", "dessert", "cake", "drink", "restaurant"),
            description = "餐厅打卡、咖啡甜品与家常料理"
        ),
        CategoryRule(
            id = "gen_screenshots",
            mainCategory = "屏幕截图与资料",
            subCategory = "应用截图与备忘",
            mainOrder = 5,
            subOrder = 1,
            keywords = listOf("截图", "笔记", "教程", "清单", "备忘", "链接", "攻略", "聊天", "网页"),
            packageHints = listOf("com.xingin.xhs", "com.tencent.mm", "com.zhihu.android", "com.sina.weibo"),
            description = "信息截图、社交图文与学习备忘"
        ),
        CategoryRule(
            id = "gen_docs",
            mainCategory = "证件与票据",
            subCategory = "证照发票凭证",
            mainOrder = 6,
            subOrder = 1,
            keywords = listOf("身份证", "护照", "驾驶证", "证件照", "发票", "账单", "订单编号", "车票", "机票", "合同", "毕业证"),
            labelHints = listOf("document", "card", "receipt", "ticket", "paper"),
            isPrivacySensitive = true,
            description = "个人证件、电子发票、订单与隐私凭证"
        )
    )

    val CAREER_STUDY_RULES: List<CategoryRule> = listOf(
        CategoryRule(
            id = "cs_jd",
            mainCategory = "求职与招聘",
            subCategory = "岗位JD与沟通",
            mainOrder = 1,
            subOrder = 1,
            keywords = listOf("岗位职责", "任职要求", "招聘", "薪资", "BOSS直聘", "猎聘", "脉脉", "面试邀约", "HR", "内推"),
            packageHints = listOf("com.hpbr.bosszhipin", "com.lietou.mishu", "com.taou.maimai", "com.lagou.app"),
            description = "岗位信息、薪资对比与 HR 沟通记录"
        ),
        CategoryRule(
            id = "cs_resume",
            mainCategory = "简历与面经",
            subCategory = "面试复盘与作品集",
            mainOrder = 2,
            subOrder = 1,
            keywords = listOf("个人简历", "简历", "面经", "面试题", "八股文", "作品集", "offer", "谈薪", "项目经验"),
            description = "个人简历、面试真题与复盘资料"
        ),
        CategoryRule(
            id = "cs_ai_notes",
            mainCategory = "AI与产品笔记",
            subCategory = "大模型与工具效率",
            mainOrder = 3,
            subOrder = 1,
            keywords = listOf("AI", "大模型", "LLM", "Agent", "Prompt", "PRD", "产品经理", "工作流", "DeepSeek", "Claude", "Gemini"),
            description = "AI 工具教程、产品原型与提示词收藏"
        ),
        CategoryRule(
            id = "cs_reading",
            mainCategory = "读书与方法论",
            subCategory = "书摘与思维导图",
            mainOrder = 4,
            subOrder = 1,
            keywords = listOf("读书笔记", "书摘", "思维导图", "方法论", "复盘", "英语", "单词", "学习计划", "Notion"),
            description = "阅读笔记、知识框架与个人成长资料"
        ),
        CategoryRule(
            id = "cs_receipts",
            mainCategory = "工作凭证与证件",
            subCategory = "发票报销与证照",
            mainOrder = 5,
            subOrder = 1,
            keywords = listOf("发票", "报销", "身份证", "合同", "毕业证", "学位证", "账单", "机票", "高铁票"),
            labelHints = listOf("document", "receipt", "card"),
            isPrivacySensitive = true,
            description = "报销发票、差旅车票与个人证照"
        ),
        CategoryRule(
            id = "cs_daily",
            mainCategory = "日常生活记录",
            subCategory = "生活与休闲",
            mainOrder = 6,
            subOrder = 1,
            keywords = listOf("自拍", "日常", "美食", "咖啡", "旅行", "宠物"),
            labelHints = listOf("person", "food", "cat", "dog", "landscape"),
            description = "工作之外的日常随拍、美食与风景"
        )
    )

    val GAMING_ACG_RULES: List<CategoryRule> = listOf(
        CategoryRule(
            id = "acg_nsh",
            mainCategory = "逆水寒手游",
            subCategory = "角色美图与捏脸",
            mainOrder = 1,
            subOrder = 1,
            keywords = listOf("逆水寒", "捏脸", "装扮站", "时装", "外观", "染色", "天赏", "副本", "秒伤", "素问", "碎梦"),
            packageHints = listOf("com.netease.nshm", "com.netease.nsh"),
            description = "逆水寒角色拍照、捏脸数据与外观攻略"
        ),
        CategoryRule(
            id = "acg_mobile_games",
            mainCategory = "热门手游记录",
            subCategory = "战绩抽卡与家园",
            mainOrder = 2,
            subOrder = 1,
            keywords = listOf("王者荣耀", "五杀", "MVP", "原神", "星穹铁道", "恋与深空", "以闪亮之名", "光遇", "蛋仔派对", "抽卡"),
            packageHints = listOf("com.tencent.tmgp.sgame", "com.archosaur.vvanna", "com.miHoYo.Yuanshen", "com.miHoYo.hkrpg"),
            description = "王者荣耀、二次元手游战绩与装扮截图"
        ),
        CategoryRule(
            id = "acg_illustration",
            mainCategory = "二次元插画与壁纸",
            subCategory = "立绘头像与高清壁纸",
            mainOrder = 3,
            subOrder = 1,
            keywords = listOf("壁纸", "头像", "插画", "二次元", "动漫", "立绘", "约稿", "原画", "手绘", "4K壁纸"),
            labelHints = listOf("anime", "cartoon", "illustration", "art", "drawing", "comics"),
            description = "同人立绘、头像壁纸与动漫美图"
        ),
        CategoryRule(
            id = "acg_memes",
            mainCategory = "表情包与梗图",
            subCategory = "沙雕段子与斗图",
            mainOrder = 4,
            subOrder = 1,
            keywords = listOf("表情包", "哈哈哈", "搞笑", "段子", "抽象", "梗图", "熊猫头", "沙雕", "打工人"),
            labelHints = listOf("meme", "comic"),
            description = "聊天表情包、搞笑截图与趣味梗图"
        ),
        CategoryRule(
            id = "acg_assets",
            mainCategory = "修图与手账素材",
            subCategory = "贴纸模板与调色",
            mainOrder = 5,
            subOrder = 1,
            keywords = listOf("贴纸", "素材", "抠图", "字体", "醒图", "美图秀秀", "调色参数", "模板"),
            packageHints = listOf("com.mt.mtxx.mtxx", "com.xt.retouch", "com.meitu.wink"),
            description = "修图贴纸、调色预设与排版素材"
        ),
        CategoryRule(
            id = "acg_life",
            mainCategory = "生活与日常",
            subCategory = "随手拍与证件",
            mainOrder = 6,
            subOrder = 1,
            keywords = listOf("自拍", "美食", "猫咪", "旅行", "身份证", "发票"),
            labelHints = listOf("person", "food", "cat", "dog", "landscape"),
            description = "日常拍照、美食宠物与生活记录"
        )
    )
}
