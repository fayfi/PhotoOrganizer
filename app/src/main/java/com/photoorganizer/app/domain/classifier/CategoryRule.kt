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
    val isUserCustom: Boolean = false
)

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
            packageHints = listOf("com.android.camera", "com.meitu.meiyancamera", "com.campmobile.snowcamera")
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
            isPrivacySensitive = true
        ),
        CategoryRule(
            id = "life_pets",
            mainCategory = "个人生活与宠物",
            subCategory = "猫咪萌宠",
            mainOrder = 1,
            subOrder = 3,
            keywords = listOf("猫咪", "猫", "喵星人", "布偶猫", "英短", "美短", "橘猫", "暹罗", "小猫", "萌宠", "宠物", "铲屎官", "狗狗", "小狗", "猫粮", "猫砂"),
            labelHints = listOf("cat", "kitten", "pet", "dog", "puppy", "mammal", "whiskers", "fur", "animal", "feline")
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
            isPrivacySensitive = true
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
            packageHints = listOf("com.hpbr.bosszhipin", "com.lietou.mishu", "com.taou.maimai", "com.lagou.app", "com.zhaopin.social")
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
            isPrivacySensitive = false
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
            )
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
            )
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
            )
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
            )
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
            packageHints = listOf("com.netease.nshm", "com.netease.nsh")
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
            packageHints = listOf("com.netease.nshm")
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
            packageHints = listOf("com.netease.nshm")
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
            packageHints = listOf("com.netease.nshm")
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
            packageHints = listOf("com.netease.nshm")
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
            packageHints = listOf("com.tencent.tmgp.sgame", "com.archosaur.vvanna", "com.miHoYo.Yuanshen", "com.miHoYo.hkrpg")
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
            )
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
            labelHints = listOf("dress", "cosmetics", "lipstick", "jewelry", "fashion", "shoe", "handbag", "clothing", "sunglasses")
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
            labelHints = listOf("furniture", "desk", "room", "couch", "lamp", "bed", "shelf", "table", "interior")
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
            labelHints = listOf("cartoon", "anime", "illustration", "drawing", "art", "painting", "poster", "fiction", "comics")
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
            packageHints = listOf("com.mt.mtxx.mtxx", "com.xt.retouch", "com.meitu.wink")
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
            labelHints = listOf("meme", "comic")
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
            labelHints = listOf("mountain", "beach", "lake", "sky", "landscape", "sea", "sunset", "architecture", "bridge", "coast", "forest", "tower", "temple")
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
            labelHints = listOf("food", "dish", "meal", "coffee", "dessert", "cake", "fruit", "cuisine", "drink", "restaurant", "noodle", "soup", "salad", "pizza", "sushi")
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
            packageHints = listOf("com.sina.weibo", "com.zhihu.android", "com.douban.frodo")
        )
    )
}
