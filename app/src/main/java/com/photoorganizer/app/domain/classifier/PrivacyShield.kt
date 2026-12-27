package com.photoorganizer.app.domain.classifier

data class PrivacyAssessment(
    val isPrivateLocalOnly: Boolean,
    val reason: String? = null
)

/**
 * Privacy Shield (enabled by default).
 * Detects sensitive personal documents (IDs, certificates, resumes, bank cards, personal receipts)
 * so they are strictly kept on-device and NEVER sent to any cloud vision API.
 */
object PrivacyShield {

    private val SENSITIVE_KEYWORDS: List<Pair<String, String>> = listOf(
        "居民身份证" to "检测到身份证信息",
        "公民身份号码" to "检测到身份证号码",
        "身份证" to "检测到身份证关键词",
        "证件照" to "检测到证件照",
        "护照" to "检测到护照证件",
        "驾驶证" to "检测到驾驶证",
        "毕业证" to "检测到证书文件",
        "学位证" to "检测到证书文件",
        "资格证" to "检测到证书文件",
        "荣誉证书" to "检测到证书文件",
        "营业执照" to "检测到证照信息",
        "社保卡" to "检测到社保卡信息",
        "医保卡" to "检测到医保信息",
        "个人简历" to "检测到个人简历",
        "简历" to "检测到简历内容",
        "教育背景" to "检测到简历内容",
        "银行卡" to "检测到银行卡信息",
        "储蓄卡" to "检测到银行卡信息",
        "信用卡" to "检测到银行卡信息",
        "个人凭证" to "检测到个人凭证",
        "电子凭证" to "检测到个人凭证",
        "电子发票" to "检测到发票凭证",
        "交易单号" to "检测到交易凭证",
        "付款成功" to "检测到支付凭证",
        "转账" to "检测到转账凭证",
        "体检报告" to "检测到医疗隐私",
        "病历" to "检测到医疗隐私",
        "验证码" to "检测到敏感验证码",
        "户口本" to "检测到户籍证件",
        "房产证" to "检测到资产证件"
    )

    // 18-digit Chinese national ID number pattern
    private val CHINESE_ID_REGEX = Regex("""(?<!\d)[1-9]\d{5}(?:19|20)\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\d|3[01])\d{3}[\dXx](?!\d)""")

    // 16-to-19 digit bank card number (with optional spaces/dashes)
    private val BANK_CARD_REGEX = Regex("""(?<!\d)(?:\d{4}[\s-]?){3}\d{4,7}(?!\d)""")

    fun assess(
        fileName: String,
        ocrText: String,
        matchedRule: CategoryRule? = null,
        shieldEnabled: Boolean = true
    ): PrivacyAssessment {
        if (!shieldEnabled) {
            return PrivacyAssessment(isPrivateLocalOnly = false, reason = null)
        }

        val combined = "$fileName\n$ocrText"

        if (CHINESE_ID_REGEX.containsMatchIn(combined)) {
            return PrivacyAssessment(true, "识别到18位身份证号格式")
        }

        for ((kw, reason) in SENSITIVE_KEYWORDS) {
            if (combined.contains(kw, ignoreCase = true)) {
                return PrivacyAssessment(true, reason)
            }
        }

        if (BANK_CARD_REGEX.containsMatchIn(ocrText) &&
            (ocrText.contains("银行") || ocrText.contains("卡") || ocrText.contains("VALID") || ocrText.contains("UNIONPAY"))
        ) {
            return PrivacyAssessment(true, "识别到银行卡号格式")
        }

        if (matchedRule?.isPrivacySensitive == true || matchedRule?.mainCategory == "票据与证件") {
            return PrivacyAssessment(true, "命中隐私敏感分类:${matchedRule.mainCategory}")
        }

        return PrivacyAssessment(false, null)
    }
}
