package com.photoorganizer.app.domain.classifier

enum class ClassificationSource(val code: String, val displayLabel: String) {
    RULE("RULE", "来源识别"),
    LOCAL_AI("LOCAL_AI", "本地识别"),
    CLOUD_SHEET("CLOUD_SHEET", "云端识别"),
    MANUAL("MANUAL", "手动归类"),
    UNCLASSIFIED("UNCLASSIFIED", "待整理");

    companion object {
        fun fromCode(code: String): ClassificationSource =
            entries.firstOrNull { it.code == code } ?: LOCAL_AI
    }
}

data class LabeledTag(
    val text: String,
    val confidence: Float
)

data class ClassificationInput(
    val fileName: String,
    val filePath: String,
    val ocrText: String = "",
    val imageLabels: List<String> = emptyList(),
    val labeledTags: List<LabeledTag> = emptyList(),
    val hasCameraExif: Boolean = false
)

data class ClassificationResult(
    val mainCategory: String,
    val subCategory: String,
    val confidence: Float,
    val source: ClassificationSource,
    val reason: String,
    val sourceAppPkg: String?,
    val sourceAppLabel: String?,
    val isPrivateLocalOnly: Boolean,
    val privacyReason: String?,
    val dynamicSubTag: String = subCategory
)

/**
 * Combines Layer-1 deterministic rules with Layer-2 offline OCR keywords,
 * user-defined category descriptions, and ML Kit image labels against active category rules.
 */
object HybridClassifier {

    fun classify(
        input: ClassificationInput,
        rules: List<CategoryRule> = DefaultCategories.DEFAULT_RULES,
        privacyShieldEnabled: Boolean = true
    ): ClassificationResult {
        val activeRules = CategoryTaxonomyHelper.filterActiveRules(rules)
        val ruleSignal = RuleClassifier.analyze(
            fileName = input.fileName,
            filePath = input.filePath,
            hasCameraExif = input.hasCameraExif
        )

        val ocrLower = input.ocrText.lowercase()
        val fileLower = input.fileName.lowercase()
        val pathLower = input.filePath.replace('\\', '/').lowercase()
        val labelConfidenceMap: Map<String, Float> = buildMap {
            for (raw in input.imageLabels) {
                val key = raw.trim().lowercase()
                if (key.isNotEmpty()) put(key, DEFAULT_LEGACY_LABEL_CONFIDENCE)
            }
            for (tag in input.labeledTags) {
                val key = tag.text.trim().lowercase()
                if (key.isNotEmpty()) {
                    val c = tag.confidence.coerceIn(0f, 1f)
                    val prev = this[key]
                    if (prev == null || c > prev) put(key, c)
                }
            }
        }
        val labelSet = labelConfidenceMap.keys

        var bestRule: CategoryRule? = null
        var bestScore = 0f
        var bestMatchedByAi = false
        var bestHasDedicatedPkg = false
        var bestReasonParts = listOf<String>()
        val bestScoreByMain = HashMap<String, Float>()

        for (rule in activeRules) {
            var score = 0f
            var matchedByAi = false
            var matchedDedicatedPkg = false
            val reasons = mutableListOf<String>()

            // 1. Package hint match (Layer 1)
            // Dedicated app packages (e.g. games, recruitment apps) get strong provenance boost
            // when routing to a matching scene rule or dedicated screenshot rule.
            val pkg = ruleSignal.sourceAppPkg
            if (!pkg.isNullOrBlank() && rule.packageHints.any { it.equals(pkg, ignoreCase = true) }) {
                val pkgLower = pkg.lowercase()
                val isDedicatedApp = pkgLower in DEDICATED_DOMAIN_PACKAGES
                val isDedicatedChatOrGame = pkgLower in DEDICATED_SCREENSHOT_PACKAGES
                val matchesSuggested = rule.mainCategory == ruleSignal.suggestedMainCategory ||
                    rule.subCategory == ruleSignal.suggestedSubCategory
                val isGenericXhsSave = pkgLower == "com.xingin.xhs" && !ruleSignal.isScreenshot
                val basePkgBoost = when {
                    isDedicatedApp && matchesSuggested -> 0.94f
                    isDedicatedApp && rule.mainCategory == "聊天与截图" && isDedicatedChatOrGame -> 0.88f
                    isDedicatedApp -> 0.52f
                    isGenericXhsSave -> 0.14f
                    matchesSuggested -> 0.38f
                    else -> 0.30f
                }
                if (isDedicatedApp && (matchesSuggested || (rule.mainCategory == "聊天与截图" && isDedicatedChatOrGame))) {
                    matchedDedicatedPkg = true
                }
                score += basePkgBoost
                val label = ruleSignal.sourceAppLabel
                reasons.add(if (!label.isNullOrBlank()) "来自「$label」" else "应用来源识别")
            }

            // 2. OCR & filename keyword matches (Layer 2 / user-editable keywords + description terms)
            val hitKeywords = mutableListOf<String>()
            val keywordWeights = mutableListOf<Float>()
            val seenLowerKeywords = HashSet<String>()

            for (rawKw in rule.keywords) {
                val kw = rawKw.trim().lowercase()
                if (kw.isEmpty() || !seenLowerKeywords.add(kw)) continue
                val inOcr = ocrLower.contains(kw)
                val inFile = fileLower.contains(kw) || pathLower.contains("/$kw/")
                if (inOcr || inFile) {
                    hitKeywords.add(rawKw.trim())
                    if (inOcr) matchedByAi = true
                    val kwWeight = when {
                        kw.length >= 4 -> 0.34f
                        kw.length == 3 -> 0.28f
                        kw.length == 2 -> 0.22f
                        else -> 0.14f
                    }
                    keywordWeights.add(if (inOcr) kwWeight else kwWeight * 0.85f)
                }
            }

            // 2b. Custom category description & category title tokens
            val descriptionTokens = buildList {
                if (rule.description.isNotBlank()) {
                    addAll(CategoryTaxonomyHelper.extractDescriptionTokens(rule.description))
                }
                if (rule.isUserCustom) {
                    add(rule.mainCategory.trim())
                    if (rule.subCategory != rule.mainCategory) {
                        add(rule.subCategory.trim())
                    }
                }
            }
            val hitDescTokens = mutableListOf<String>()
            for (rawToken in descriptionTokens) {
                val token = rawToken.trim().lowercase()
                if (token.length < 2 || !seenLowerKeywords.add(token)) continue
                val inOcr = ocrLower.contains(token)
                val inFile = fileLower.contains(token) || pathLower.contains("/$token/")
                val matchedLabelConf = labelConfidenceMap.entries
                    .filter { (k, _) -> k == token || k.contains(token) }
                    .maxOfOrNull { it.value }
                val inLabel = matchedLabelConf != null
                if (inOcr || inFile || inLabel) {
                    hitDescTokens.add(rawToken.trim())
                    if (inOcr || inLabel) matchedByAi = true
                    val baseWeight = when {
                        rule.isUserCustom && token.length >= 3 -> 0.30f
                        rule.isUserCustom -> 0.24f
                        token.length >= 3 -> 0.22f
                        else -> 0.16f
                    }
                    val tokenWeight = if (!inOcr && !inFile && matchedLabelConf != null) {
                        baseWeight * matchedLabelConf
                    } else {
                        baseWeight
                    }
                    keywordWeights.add(tokenWeight)
                }
            }

            if (keywordWeights.isNotEmpty()) {
                // Diminishing returns prevent generic keyword dumps from drowning out deterministic signals
                val sortedWeights = keywordWeights.sortedDescending()
                var kwTotal = 0f
                sortedWeights.forEachIndexed { idx, w ->
                    val decay = when (idx) {
                        0 -> 1.0f
                        1 -> 0.80f
                        2 -> 0.65f
                        3 -> 0.40f
                        else -> 0.22f
                    }
                    kwTotal += w * decay
                }
                val kwCap = if (rule.isUserCustom) 1.02f else 0.90f
                score += minOf(kwCap, kwTotal + if (rule.isUserCustom && sortedWeights.size >= 2) 0.08f else 0f)
            }

            val allHits = (hitKeywords + hitDescTokens).distinct()
            if (allHits.isNotEmpty()) {
                reasons.add("关键词:${allHits.take(4).joinToString("/")}")
            }

            // 3. ML Kit image label matches (explicit labelHints + bilingual visual hints for custom descriptions)
            val effectiveLabelHints = if (rule.labelHints.isNotEmpty() || !rule.isUserCustom) {
                rule.labelHints
            } else {
                CategoryTaxonomyHelper.inferVisualLabelHints(
                    rule.mainCategory,
                    rule.subCategory,
                    rule.description,
                    rule.keywords.joinToString(" ")
                )
            }
            val hitLabels = mutableListOf<Pair<String, Float>>()
            for (hint in effectiveLabelHints) {
                val h = hint.trim().lowercase()
                if (h.isEmpty()) continue
                val bestMatchConf = labelConfidenceMap.entries
                    .filter { (k, _) -> k == h || k.contains(h) }
                    .maxOfOrNull { it.value }
                if (bestMatchConf != null) {
                    hitLabels.add(hint.trim() to bestMatchConf)
                    matchedByAi = true
                }
            }
            if (hitLabels.isNotEmpty()) {
                // Weight ML Kit image label hits by their real float confidence
                val sortedHits = hitLabels.sortedByDescending { it.second }
                val primaryBoost = 0.28f * sortedHits.first().second
                val secondaryBoost = sortedHits.drop(1).sumOf { (0.12f * it.second).toDouble() }.toFloat()
                val labelBoost = minOf(0.50f, primaryBoost + secondaryBoost)
                score += if (rule.isUserCustom) labelBoost * 1.08f else labelBoost
                val chineseVisualTags = OfflineSubTagDeriver.translateVisualLabels(sortedHits.map { it.first })
                if (chineseVisualTags.isNotEmpty()) {
                    reasons.add("画面内容：${chineseVisualTags.take(3).joinToString("、")}")
                } else {
                    reasons.add("画面内容识别")
                }
            }

            // 4. Camera EXIF / Meitu / Photo heuristics
            val isSelfieBucket = rule.id == "default_portrait_daily" ||
                rule.mainCategory == "人像与日常" ||
                rule.subCategory == "自拍与生活照" ||
                rule.subCategory == "自拍与合照"
            if (isSelfieBucket) {
                if (ruleSignal.isCameraPhoto && ocrLower.length < 20) {
                    score += 0.24f
                    reasons.add("相机直出低文字")
                }
                if (ruleSignal.isMeituEdit && ocrLower.length < 25) {
                    score += 0.26f
                    reasons.add("美图人像修图")
                }
            }

            // 5. Screenshot slightly penalizes camera-only portrait/daily category
            if (ruleSignal.isScreenshot && isSelfieBucket) {
                score *= 0.65f
            }

            val prevMainBest = bestScoreByMain[rule.mainCategory] ?: 0f
            if (score > prevMainBest) {
                bestScoreByMain[rule.mainCategory] = score
            }

            if (score > bestScore) {
                bestScore = score
                bestRule = rule
                bestMatchedByAi = matchedByAi
                bestHasDedicatedPkg = matchedDedicatedPkg
                bestReasonParts = reasons
            }
        }

        // Fallback when no strong keyword/label matched
        val finalRule: CategoryRule
        val finalConfidence: Float
        val finalSource: ClassificationSource
        val finalReason: String

        val matchedSuggestedRule = if (ruleSignal.suggestedMainCategory != null) {
            activeRules.firstOrNull {
                it.mainCategory == ruleSignal.suggestedMainCategory &&
                    (ruleSignal.suggestedSubCategory == null || it.subCategory == ruleSignal.suggestedSubCategory)
            } ?: activeRules.firstOrNull {
                it.mainCategory == ruleSignal.suggestedMainCategory
            }
        } else {
            null
        }

        if (bestRule != null && bestScore >= 0.22f) {
            val secondBestMainScore = bestScoreByMain.entries
                .filter { it.key != bestRule.mainCategory }
                .maxOfOrNull { it.value } ?: 0f
            finalRule = bestRule
            finalConfidence = normalizeScore(
                raw = bestScore,
                secondBestMainScore = secondBestMainScore,
                hasDedicatedPackageMatch = bestHasDedicatedPkg
            )
            finalSource = if (bestMatchedByAi) ClassificationSource.LOCAL_AI else ClassificationSource.RULE
            finalReason = bestReasonParts.joinToString(" · ")
        } else if (matchedSuggestedRule != null) {
            finalRule = matchedSuggestedRule
            finalConfidence = ruleSignal.ruleConfidence.coerceIn(0.30f, 0.85f)
            finalSource = ClassificationSource.RULE
            finalReason = ruleSignal.reason.ifBlank { "目录与文件名规则" }
        } else {
            finalRule = when {
                ruleSignal.isScreenshot -> activeRules.firstOrNull {
                    it.mainCategory == "聊天与截图" || it.mainCategory.contains("截图")
                }
                ruleSignal.isXiaohongshuSave -> activeRules.firstOrNull {
                    it.mainCategory == "笔记与资料" || it.mainCategory == "聊天与截图" || it.mainCategory.contains("穿搭")
                }
                else -> activeRules.firstOrNull {
                    it.mainCategory == "人像与日常" || it.subCategory == "自拍与生活照" || it.subCategory == "自拍与合照"
                }
            } ?: activeRules.first()
            finalConfidence = 0.28f
            finalSource = if (input.ocrText.isNotBlank() || labelSet.isNotEmpty()) {
                ClassificationSource.LOCAL_AI
            } else {
                ClassificationSource.RULE
            }
            finalReason = listOf(ruleSignal.reason, "待确认归类")
                .filter { it.isNotBlank() }
                .joinToString(" · ")
        }

        val privacy = PrivacyShield.assess(
            fileName = input.fileName,
            ocrText = input.ocrText,
            matchedRule = finalRule,
            shieldEnabled = privacyShieldEnabled
        )

        val normalizedInput = if (input.imageLabels.isEmpty() && input.labeledTags.isNotEmpty()) {
            input.copy(imageLabels = input.labeledTags.map { it.text })
        } else {
            input
        }

        val dynamicSubTag = OfflineSubTagDeriver.derive(
            input = normalizedInput,
            ruleSignal = ruleSignal,
            mainCategory = finalRule.mainCategory
        )

        return ClassificationResult(
            mainCategory = finalRule.mainCategory,
            subCategory = finalRule.subCategory,
            confidence = finalConfidence,
            source = finalSource,
            reason = finalReason,
            sourceAppPkg = ruleSignal.sourceAppPkg,
            sourceAppLabel = ruleSignal.sourceAppLabel,
            isPrivateLocalOnly = privacy.isPrivateLocalOnly,
            privacyReason = privacy.reason,
            dynamicSubTag = dynamicSubTag
        )
    }

    private const val DEFAULT_LEGACY_LABEL_CONFIDENCE = 0.72f

    private val DEDICATED_DOMAIN_PACKAGES: Set<String> = setOf(
        "com.netease.nshm",
        "com.netease.nsh",
        "com.tencent.tmgp.sgame",
        "com.archosaur.vvanna",
        "com.mihoyo.yuanshen",
        "com.mihoyo.hkrpg",
        "com.hpbr.bosszhipin",
        "com.lietou.mishu",
        "com.taou.maimai",
        "com.lagou.app",
        "com.zhaopin.social"
    )

    /**
     * Packages whose screenshots deterministically belong to "聊天与截图" when the user
     * has not imported an optional game/recruitment preset pack.
     */
    private val DEDICATED_SCREENSHOT_PACKAGES: Set<String> = setOf(
        "com.netease.nshm",
        "com.netease.nsh",
        "com.tencent.tmgp.sgame",
        "com.archosaur.vvanna",
        "com.mihoyo.yuanshen",
        "com.mihoyo.hkrpg",
        "com.hpbr.bosszhipin",
        "com.lietou.mishu",
        "com.taou.maimai",
        "com.lagou.app",
        "com.zhaopin.social"
    )

    private fun normalizeScore(
        raw: Float,
        secondBestMainScore: Float = 0f,
        hasDedicatedPackageMatch: Boolean = false
    ): Float {
        val base = when {
            raw >= 1.15f -> 0.96f
            raw >= 0.88f -> 0.90f + (raw - 0.88f) * (0.06f / 0.27f)
            raw >= 0.55f -> 0.74f + (raw - 0.55f) * (0.16f / 0.33f)
            raw >= 0.30f -> 0.52f + (raw - 0.30f) * (0.22f / 0.25f)
            else -> 0.35f + raw * 0.56f
        }.coerceIn(0.25f, 0.97f)

        if (hasDedicatedPackageMatch || secondBestMainScore < 0.20f || raw <= 0f) {
            return base
        }
        val marginRatio = ((raw - secondBestMainScore) / raw).coerceIn(0f, 1f)
        val marginPenalty = 0.68f + 0.32f * marginRatio
        val adjusted = (base * marginPenalty).coerceIn(0.25f, 0.96f)
        return if (secondBestMainScore >= 0.30f && marginRatio < 0.45f) {
            adjusted.coerceAtMost(0.76f)
        } else {
            adjusted
        }
    }
}
