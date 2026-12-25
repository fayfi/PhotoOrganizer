package com.photoorganizer.app.domain.cloud

/**
 * Local privacy redactor applied to OCR text BEFORE any excerpt is sent to a cloud vision API.
 * Strictly redacts:
 * - 18-digit Chinese resident ID numbers (and 15-digit IDs in ID context) -> [证件号]
 * - 16-19 digit bank card numbers (with optional space/hyphen separators) -> [银行卡号]
 * - Chinese mobile phone numbers (including +86 and space/hyphen variants) -> [手机号]
 * - 4-8 digit verification / OTP codes near OTP keywords -> [验证码]
 * - Exact monetary amounts (currency symbol prefixed, unit suffixed, or payment-label prefixed) -> [金额]
 */
object OcrPrivacyRedactor {

    const val TOKEN_PHONE = "[手机号]"
    const val TOKEN_ID = "[证件号]"
    const val TOKEN_BANK_CARD = "[银行卡号]"
    const val TOKEN_OTP = "[验证码]"
    const val TOKEN_AMOUNT = "[金额]"

    // 1. 18-digit Chinese Resident ID (contiguous or 6-8-4 space/hyphen grouped)
    private val ID_18_REGEX = Regex(
        """(?<!\d)[1-9]\d{5}[ \t-]?(?:18|19|20)\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\d|3[01])[ \t-]?\d{3}[\dXx](?!\d)"""
    )

    // 1b. 15-digit legacy Chinese ID when preceded by ID context
    private val ID_15_CONTEXT_REGEX = Regex(
        """((?:居民身份证|身份证号?|证件号码?|身份号码?|公民身份|护照号?|驾驶证号?)[^\n\r]{0,12}?)(?<!\d)\d{15}(?!\d)"""
    )

    // 2. 16-19 digit bank card numbers (contiguous or space/hyphen separated groups)
    private val BANK_CARD_CONTIGUOUS_REGEX = Regex("""(?<!\d)\d{16,19}(?!\d)""")
    private val BANK_CARD_GROUPED_REGEX = Regex("""(?<!\d)\d{4}(?:[ \t-]\d{3,4}){3,4}(?!\d)""")
    private val DATE_TIME_PREFIX_REGEX = Regex("""^(?:19|20)\d{2}-\d{2}-\d{2}""")

    // 3. Chinese mobile numbers (1[3-9]xxxxxxxxx, optional +86/86 prefix, optional space/hyphen separators)
    private val MOBILE_REGEX = Regex(
        """(?<!\d)(?:\+?86[ \t-]?)?1[3-9]\d(?:[ \t-]?\d{4}[ \t-]?\d{4}|[ \t-]?\d{3}[ \t-]?\d{5}|[ \t-]?\d{3}[ \t-]?\d{3}[ \t-]?\d{3})(?!\d)"""
    )

    // 4. 4-8 digit verification / OTP codes near OTP keywords (both before and after keyword)
    private val OTP_AFTER_KEYWORD_REGEX = Regex(
        """((?:验证码|校验码|动态码|动态密码|确认码|安全码|verification[ \t]*code|auth[ \t]*code|code|otp)(?:[ \t:：为是()（）\[\]【】]|is){0,14})(?<!\d)\d{4,8}(?!\d)""",
        RegexOption.IGNORE_CASE
    )
    private val OTP_BEFORE_KEYWORD_REGEX = Regex(
        """(?<!\d)\d{4,8}(?!\d)((?:[ \t]|是|为|您|你|的|本次|当前|登录|注册|支付|交易|短信|动态){0,10}(?:验证码|校验码|动态码|动态密码|确认码|code|otp))""",
        RegexOption.IGNORE_CASE
    )

    // 5. Exact monetary amounts
    private val AMOUNT_PREFIX_CURRENCY_REGEX = Regex(
        """(?:US\$|HK\$|¥|￥|\$|RMB|CNY|USD)[ \t]*[+-]?(?:\d{1,3}(?:,\d{3})+|\d+)(?:\.\d{1,2})?(?:[ \t]*元)?""",
        RegexOption.IGNORE_CASE
    )
    private val AMOUNT_SUFFIX_CURRENCY_REGEX = Regex(
        """(?<!\d)[+-]?(?:\d{1,3}(?:,\d{3})+|\d+)(?:\.\d{1,2})?[ \t]*(?:人民币|RMB|CNY|USD|美元|港元|港币|元)""",
        RegexOption.IGNORE_CASE
    )
    private val AMOUNT_LABEL_PREFIX_REGEX = Regex(
        """((?:实付款?|应付款?|交易金额|消费金额|账单金额|总金额|总计|总额|总价|合计|小计|到手价|支付成功|付款成功|收款成功|转账成功|退款成功|扣款成功|金额|余额|支付|付款|收款|转账|退款|扣款|优惠|立减)[ \t:：为是()（）+-]{0,8})(?:\d{1,3}(?:,\d{3})+|\d+)(?:\.\d{1,2})?(?!\d)"""
    )

    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun redact(text: String): String {
        if (text.isBlank()) return ""
        var out = text

        // 1. Resident ID numbers first (longest structured identifier)
        out = ID_18_REGEX.replace(out, TOKEN_ID)
        out = ID_15_CONTEXT_REGEX.replace(out) { m -> "${m.groupValues[1]}$TOKEN_ID" }

        // 2. Bank card numbers (16-19 digits, contiguous or space/hyphen grouped)
        out = BANK_CARD_CONTIGUOUS_REGEX.replace(out, TOKEN_BANK_CARD)
        out = BANK_CARD_GROUPED_REGEX.replace(out) { m ->
            val raw = m.value
            val digitsOnly = raw.filter { it.isDigit() }
            if (digitsOnly.length in 16..19 && !DATE_TIME_PREFIX_REGEX.containsMatchIn(raw)) {
                TOKEN_BANK_CARD
            } else {
                raw
            }
        }

        // 3. Chinese mobile numbers
        out = MOBILE_REGEX.replace(out, TOKEN_PHONE)

        // 4. Verification / OTP codes
        out = OTP_AFTER_KEYWORD_REGEX.replace(out) { m -> "${m.groupValues[1]}$TOKEN_OTP" }
        out = OTP_BEFORE_KEYWORD_REGEX.replace(out) { m -> "$TOKEN_OTP${m.groupValues[1]}" }

        // 5. Monetary amounts
        out = AMOUNT_PREFIX_CURRENCY_REGEX.replace(out, TOKEN_AMOUNT)
        out = AMOUNT_SUFFIX_CURRENCY_REGEX.replace(out, TOKEN_AMOUNT)
        out = AMOUNT_LABEL_PREFIX_REGEX.replace(out) { m -> "${m.groupValues[1]}$TOKEN_AMOUNT" }

        return out
    }

    /**
     * Redacts OCR text and produces a compact single-line excerpt (up to [maxChars])
     * safe for injection into cloud vision user prompts without cutting a token mid-bracket.
     */
    fun redactForCloudPrompt(ocrText: String, maxChars: Int = 140): String {
        if (ocrText.isBlank() || maxChars <= 0) return ""
        val redacted = redact(ocrText)
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        if (redacted.length <= maxChars) return redacted
        var cut = redacted.take(maxChars)
        val lastOpen = cut.lastIndexOf('[')
        val lastClose = cut.lastIndexOf(']')
        if (lastOpen > lastClose) {
            cut = cut.substring(0, lastOpen).trimEnd()
        }
        return cut
    }
}
