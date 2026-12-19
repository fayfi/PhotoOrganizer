package com.photoorganizer.app.domain.classifier

enum class ClassificationSource(val code: String, val displayLabel: String) {
    RULE("RULE", "规则"),
    LOCAL_AI("LOCAL_AI", "端侧AI"),
    CLOUD_SHEET("CLOUD_SHEET", "云端拼图"),
    MANUAL("MANUAL", "手动"),
    UNCLASSIFIED("UNCLASSIFIED", "待确认");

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
    val privacyReason: String?
)

/**
 * Combines Layer-1 deterministic rules with Layer-2 offline OCR keywords + ML Kit image labels
 * against the active (potentially user-customized) category rules.
 */
object HybridClassifier {

    fun classify(
        input: ClassificationInput,
        rules: List<CategoryRule> = DefaultCategories.DEFAULT_RULES,
        privacyShieldEnabled: Boolean = true
    ): ClassificationResult {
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

        for (rule in rules) {
            var score = 0f
            var matchedByAi = false
            val reasons = mutableListOf<String>()

            // 1. Package hint match (Layer 1)
            val pkg = ruleSignal.sourceAppPkg
            if (!pkg.isNullOrBlank() && rule.packageHints.any { it.equals(pkg, ignoreCase = true) }) {
                // Slightly favor the default subcategory of a package when no OCR refines it
                val basePkgBoost = if (rule.subCategory == ruleSignal.suggestedSubCategory) 0.56f else 0.48f
                score += basePkgBoost
                reasons.add("包名命中(${ruleSignal.sourceAppLabel ?: pkg})")
            }

            // 2. OCR & filename keyword matches (Layer 2 / user-editable keywords)
            val hitKeywords = mutableListOf<String>()
            for (rawKw in rule.keywords) {
                val kw = rawKw.trim().lowercase()
                if (kw.isEmpty()) continue
                val inOcr = ocrLower.contains(kw)
                val inFile = fileLower.contains(kw) || pathLower.contains("/$kw/")
                if (inOcr || inFile) {
                    hitKeywords.add(rawKw.trim())
                    if (inOcr) matchedByAi = true
                    // Longer, more specific keywords carry more weight
                    val kwWeight = when {
                        kw.length >= 4 -> 0.34f
                        kw.length == 3 -> 0.28f
                        kw.length == 2 -> 0.22f
                        else -> 0.14f
                    }
                    score += if (inOcr) kwWeight else kwWeight * 0.85f
                }
            }
            if (hitKeywords.isNotEmpty()) {
                reasons.add("关键词:${hitKeywords.take(4).joinToString("/")}")
            }

            // 3. ML Kit image label matches (Layer 2)
            val hitLabels = mutableListOf<String>()
            for (hint in rule.labelHints) {
                val h = hint.trim().lowercase()
                if (h.isEmpty()) continue
                if (labelSet.any { it == h || it.contains(h) }) {
                    hitLabels.add(hint.trim())
                    matchedByAi = true
                }
            }
            if (hitLabels.isNotEmpty()) {
                // Cap visual label contribution so strong OCR/package rules can override generic labels like "person"
                val labelBoost = minOf(0.46f, 0.22f + (hitLabels.size - 1) * 0.10f)
                score += labelBoost
                reasons.add("视觉标签:${hitLabels.take(3).joinToString("/")}")
            }

            // 4. Camera EXIF / Meitu / Photo heuristics
            if (rule.subCategory == "自拍与生活照") {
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
            if (ruleSignal.isScreenshot && rule.subCategory == "自拍与生活照") {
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
            finalRule = rules.firstOrNull {
                it.mainCategory == ruleSignal.suggestedMainCategory &&
                    it.subCategory == ruleSignal.suggestedSubCategory
            } ?: rules.first()
            finalConfidence = ruleSignal.ruleConfidence.coerceIn(0.30f, 0.85f)
            finalSource = ClassificationSource.RULE
            finalReason = ruleSignal.reason.ifBlank { "目录与文件名规则" }
        } else {
            // Sensible low-confidence fallback so cloud 4x4 batching can refine it if enabled
            finalRule = when {
                ruleSignal.isXiaohongshuSave -> rules.firstOrNull { it.subCategory == "穿搭美妆与饰品" }
                ruleSignal.isScreenshot -> rules.firstOrNull { it.subCategory == "故事影评与社区随笔" }
                else -> rules.firstOrNull { it.subCategory == "自拍与生活照" }
            } ?: rules.first()
            finalConfidence = 0.28f
            finalSource = if (input.ocrText.isNotBlank() || input.imageLabels.isNotEmpty()) {
                ClassificationSource.LOCAL_AI
            } else {
                ClassificationSource.RULE
            }
            finalReason = listOf(ruleSignal.reason, "待进一步确认(低置信度)")
                .filter { it.isNotBlank() }
                .joinToString(" · ")
        }

        val privacy = PrivacyShield.assess(
            fileName = input.fileName,
            ocrText = input.ocrText,
            matchedRule = finalRule,
            shieldEnabled = privacyShieldEnabled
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
            privacyReason = privacy.reason
        )
    }

    private fun normalizeScore(raw: Float): Float {
        // Smoothly map raw accumulated score into [0.35, 0.98]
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
