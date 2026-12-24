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

data class ClassificationInput(
    val fileName: String,
    val filePath: String,
    val ocrText: String = "",
    val imageLabels: List<String> = emptyList(),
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
        val labelSet = input.imageLabels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

        var bestRule: CategoryRule? = null
        var bestScore = 0f
        var bestMatchedByAi = false
        var bestReasonParts = listOf<String>()

        for (rule in activeRules) {
            var score = 0f
            var matchedByAi = false
            val reasons = mutableListOf<String>()

            // 1. Package hint match (Layer 1)
            val pkg = ruleSignal.sourceAppPkg
            if (!pkg.isNullOrBlank() && rule.packageHints.any { it.equals(pkg, ignoreCase = true) }) {
                val basePkgBoost = if (rule.subCategory == ruleSignal.suggestedSubCategory) 0.56f else 0.48f
                score += basePkgBoost
                val label = ruleSignal.sourceAppLabel
                reasons.add(if (!label.isNullOrBlank()) "来自「$label」" else "应用来源识别")
            }

            // 2. OCR & filename keyword matches (Layer 2 / user-editable keywords + description terms)
            val hitKeywords = mutableListOf<String>()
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
                    score += if (inOcr) kwWeight else kwWeight * 0.85f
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
                val inLabel = labelSet.any { it == token || it.contains(token) }
                if (inOcr || inFile || inLabel) {
                    hitDescTokens.add(rawToken.trim())
                    if (inOcr || inLabel) matchedByAi = true
                    val tokenWeight = when {
                        rule.isUserCustom && token.length >= 3 -> 0.30f
                        rule.isUserCustom -> 0.24f
                        token.length >= 3 -> 0.22f
                        else -> 0.16f
                    }
                    score += tokenWeight
                }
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
            val hitLabels = mutableListOf<String>()
            for (hint in effectiveLabelHints) {
                val h = hint.trim().lowercase()
                if (h.isEmpty()) continue
                if (labelSet.any { it == h || it.contains(h) }) {
                    hitLabels.add(hint.trim())
                    matchedByAi = true
                }
            }
            if (hitLabels.isNotEmpty()) {
                val labelBoost = minOf(0.46f, 0.22f + (hitLabels.size - 1) * 0.10f)
                score += if (rule.isUserCustom) labelBoost * 1.08f else labelBoost
                val chineseVisualTags = OfflineSubTagDeriver.translateVisualLabels(hitLabels)
                if (chineseVisualTags.isNotEmpty()) {
                    reasons.add("画面内容：${chineseVisualTags.take(3).joinToString("、")}")
                } else {
                    reasons.add("画面内容识别")
                }
            }

            // 4. Camera EXIF / Meitu / Photo heuristics
            val isSelfieBucket = rule.subCategory == "自拍与生活照" || rule.subCategory == "自拍与合照"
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

            // 5. Screenshot without game package slightly penalizes camera-only selfie category
            if (ruleSignal.isScreenshot && isSelfieBucket) {
                score *= 0.65f
            }

            if (score > bestScore) {
                bestScore = score
                bestRule = rule
                bestMatchedByAi = matchedByAi
                bestReasonParts = reasons
            }
        }

        // Fallback when no strong keyword/label matched
        val finalRule: CategoryRule
        val finalConfidence: Float
        val finalSource: ClassificationSource
        val finalReason: String

        if (bestRule != null && bestScore >= 0.22f) {
            finalRule = bestRule
            finalConfidence = normalizeScore(bestScore)
            finalSource = if (bestMatchedByAi) ClassificationSource.LOCAL_AI else ClassificationSource.RULE
            finalReason = bestReasonParts.joinToString(" · ")
        } else if (ruleSignal.suggestedMainCategory != null && ruleSignal.suggestedSubCategory != null) {
            finalRule = activeRules.firstOrNull {
                it.mainCategory == ruleSignal.suggestedMainCategory &&
                    it.subCategory == ruleSignal.suggestedSubCategory
            } ?: activeRules.firstOrNull {
                it.mainCategory == ruleSignal.suggestedMainCategory
            } ?: activeRules.first()
            finalConfidence = ruleSignal.ruleConfidence.coerceIn(0.30f, 0.85f)
            finalSource = ClassificationSource.RULE
            finalReason = ruleSignal.reason.ifBlank { "目录与文件名规则" }
        } else {
            finalRule = when {
                ruleSignal.isXiaohongshuSave -> activeRules.firstOrNull {
                    it.subCategory == "穿搭美妆与饰品" || it.mainCategory.contains("截图")
                }
                ruleSignal.isScreenshot -> activeRules.firstOrNull {
                    it.subCategory == "故事影评与社区随笔" || it.mainCategory.contains("截图")
                }
                else -> activeRules.firstOrNull {
                    it.subCategory == "自拍与生活照" || it.subCategory == "自拍与合照"
                }
            } ?: activeRules.first()
            finalConfidence = 0.28f
            finalSource = if (input.ocrText.isNotBlank() || input.imageLabels.isNotEmpty()) {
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

        val dynamicSubTag = OfflineSubTagDeriver.derive(
            input = input,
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

    private fun normalizeScore(raw: Float): Float {
        val mapped = when {
            raw >= 1.10f -> 0.96f
            raw >= 0.85f -> 0.90f + (raw - 0.85f) * 0.24f
            raw >= 0.55f -> 0.74f + (raw - 0.55f) * 0.53f
            raw >= 0.30f -> 0.52f + (raw - 0.30f) * 0.88f
            else -> 0.35f + raw * 0.56f
        }
        return mapped.coerceIn(0.25f, 0.98f)
    }
}
