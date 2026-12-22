package com.photoorganizer.app.domain.classifier

import com.photoorganizer.app.data.db.PhotoEntity

data class SubTagCount(
    val tag: String,
    val count: Int
)

/**
 * 100% data-driven sub-tag aggregation for album filter chip bars.
 * Never pulls from hardcoded preset subcategory lists and never shows 0-photo tags.
 */
object DynamicSubTagAggregator {

    val GENERIC_FALLBACK_TAGS: Set<String> = setOf(
        "未分类",
        "其他",
        "其它",
        "通用",
        "默认",
        "照片",
        "图片",
        "未标记",
        "待分类",
        "普通照片",
        "全部"
    )

    fun aggregate(photos: List<PhotoEntity>): List<SubTagCount> =
        aggregateTags(photos.map { it.subCategory })

    fun aggregateTags(rawTags: Iterable<String>): List<SubTagCount> {
        val counts = LinkedHashMap<String, Int>()
        for (raw in rawTags) {
            val cleaned = raw.trim()
            if (cleaned.isEmpty()) continue
            counts[cleaned] = (counts[cleaned] ?: 0) + 1
        }
        return counts.entries
            .map { SubTagCount(tag = it.key, count = it.value) }
            .sortedWith(compareByDescending<SubTagCount> { it.count }.thenBy { it.tag })
    }

    /**
     * Auto-hides the filter chip row when an album has 0 distinct sub-tags,
     * or only 1 generic/fallback sub-tag (such as the album's own name or "未分类"/"其他").
     */
    fun shouldShowChipBar(
        mainCategory: String,
        aggregated: List<SubTagCount>
    ): Boolean {
        if (aggregated.isEmpty()) return false
        if (aggregated.size == 1) {
            val single = aggregated.first().tag.trim()
            if (single.equals(mainCategory.trim(), ignoreCase = true) || single in GENERIC_FALLBACK_TAGS) {
                return false
            }
        }
        return true
    }

    fun sanitizeSubTag(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val cleaned = raw
            .trim()
            .replace(Regex("""^[#＃\[\]【】()（）"'`·•\s]+|[#＃\[\]【】()（）"'`·•\s]+$"""), "")
            .replace(Regex("""[\r\n\t]+"""), " ")
            .trim()
        return cleaned.take(10)
    }
}

/**
 * Offline (0 Token) data-driven sub-tag generator.
 * Derives concise 2-4 Chinese character tags from ML Kit Image Labeling, OCR topic cues,
 * and source/camera signals rather than hardcoded per-preset subcategory tables.
 */
object OfflineSubTagDeriver {

    private val OCR_TOPIC_RULES: List<Pair<String, List<String>>> = listOf(
        "证件证照" to listOf("身份证", "公民身份号码", "护照", "驾驶证", "毕业证", "学位证", "证件照", "银行卡", "社保卡", "营业执照", "户口本"),
        "订单凭证" to listOf("发票", "订单编号", "交易单号", "付款成功", "支付成功", "账单", "车票", "高铁票", "机票", "登机牌", "取件码", "运单号", "凭条", "收据"),
        "求职面经" to listOf("个人简历", "简历", "岗位职责", "任职要求", "薪资", "面经", "面试题", "offer", "boss直聘", "约面", "内推"),
        "聊天记录" to listOf("撤回了一条消息", "语音通话", "视频通话", "转发", "群聊", "发送消息", "按住说话", "微信聊天"),
        "捏脸妆容" to listOf("捏脸", "捏脸码", "装扮站", "瞳孔", "唇妆", "发型对比", "染发"),
        "副本战绩" to listOf("副本", "团本", "伤害统计", "秒伤", "交易行", "五杀", "mvp", "排位", "巅峰赛", "战绩"),
        "外观穿搭" to listOf("时装", "礼盒", "天赏", "染色", "穿搭码", "外观图鉴"),
        "旅行攻略" to listOf("旅游攻略", "路线", "行程", "景点", "民宿", "酒店", "避坑", "自驾游", "打卡机位"),
        "美食菜谱" to listOf("菜谱", "做法", "食材", "探店", "推荐菜", "下饭菜", "减脂餐", "烘焙"),
        "家居灵感" to listOf("软装", "瓷砖", "装修", "配色", "租房改造", "桌搭", "收纳", "宜家"),
        "穿搭美妆" to listOf("穿搭", "ootd", "口红", "眼影", "试色", "美甲", "显瘦", "妆教", "护肤"),
        "写作干货" to listOf("小说大纲", "大纲", "细纲", "黄金三章", "爽点", "人设", "伏笔", "网文", "写作技巧"),
        "产品AI" to listOf("大模型", "prompt", "提示词", "agent", "prd", "产品经理", "workflow", "工作流", "deepseek", "claude", "gemini"),
        "表情包" to listOf("表情包", "笑死", "哈哈哈哈", "熊猫头", "沙雕", "梗图", "打工人"),
        "笔记文字" to listOf("读书笔记", "思维导图", "方法论", "复盘", "书摘", "知识库", "摘要", "清单", "教程")
    )

    private val VISUAL_LABEL_RULES: List<Pair<String, List<String>>> = listOf(
        "猫咪" to listOf("cat", "kitten", "feline", "whiskers"),
        "狗狗" to listOf("dog", "puppy", "canine"),
        "萌宠" to listOf("pet", "animal", "fur", "hamster", "rabbit", "bird"),
        "咖啡饮品" to listOf("coffee", "espresso", "latte", "cafe", "tea", "drink", "cup"),
        "甜品烘焙" to listOf("dessert", "cake", "pastry", "ice cream", "bakery"),
        "美食" to listOf("food", "dish", "meal", "cuisine", "restaurant", "noodle", "soup", "salad", "pizza", "sushi", "fruit"),
        "人像" to listOf("selfie", "portrait", "face", "smile", "person", "human"),
        "风景" to listOf("mountain", "beach", "lake", "landscape", "sunset", "sea", "coast", "forest", "sky", "architecture", "tower", "bridge"),
        "花草" to listOf("flower", "plant", "garden", "tree", "leaf", "botany"),
        "家居" to listOf("furniture", "interior", "room", "couch", "lamp", "desk", "bed", "table", "shelf", "tile"),
        "穿搭" to listOf("clothing", "dress", "fashion", "shoe", "handbag", "jewelry", "sunglasses"),
        "插画" to listOf("anime", "cartoon", "illustration", "drawing", "painting", "comics", "art", "poster"),
        "文档" to listOf("document", "receipt", "ticket", "card", "paper", "book", "barcode", "qr code")
    )

    fun derive(
        input: ClassificationInput,
        ruleSignal: RuleSignal,
        mainCategory: String = ""
    ): String {
        val ocrLower = input.ocrText.lowercase()
        val fileLower = input.fileName.lowercase()
        val labelsLower = input.imageLabels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }

        // 1. OCR topic cues
        if (ocrLower.isNotBlank()) {
            for ((tag, cues) in OCR_TOPIC_RULES) {
                if (cues.any { ocrLower.contains(it) }) {
                    return tag
                }
            }
        }

        // 2. ML Kit visual labels
        if (labelsLower.isNotEmpty()) {
            for ((tag, hints) in VISUAL_LABEL_RULES) {
                if (hints.any { hint -> labelsLower.any { it == hint || it.contains(hint) } }) {
                    return tag
                }
            }
        }

        // 3. WeChat / chat screenshot or dense text screenshot
        if (ruleSignal.isWeChatImage && ruleSignal.isScreenshot) {
            return "聊天记录"
        }
        if (input.ocrText.trim().length >= 24) {
            return "笔记文字"
        }

        // 4. Source app / capture type signals
        val pkgLower = ruleSignal.sourceAppPkg?.lowercase().orEmpty()
        if (pkgLower.contains("netease.nsh") || pkgLower.contains("sgame") || pkgLower.contains("vvanna") || pkgLower.contains("mihoyo")) {
            return "游戏截图"
        }
        if (fileLower.contains("wechat") || ruleSignal.isWeChatImage) {
            return "聊天记录"
        }
        if (ruleSignal.isScreenshot) {
            return "截屏"
        }
        if (ruleSignal.isXiaohongshuSave) {
            return "笔记图"
        }
        if (ruleSignal.isMeituEdit) {
            return "修图"
        }
        if (ruleSignal.isCameraPhoto) {
            return "实拍"
        }

        return if (mainCategory.contains("截")) "截屏" else "实拍"
    }
}
