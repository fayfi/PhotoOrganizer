package com.photoorganizer.app.domain.cloud

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrPrivacyRedactorTest {

    @Test
    fun redactsChineseMobileNumbersInAllCommonFormats() {
        val sample = """
            收货人：林小姐 13812345678
            备用联系：186 9876 5432 / +86 159-0011-2233 / 86-135 888 99999
        """.trimIndent()

        val redacted = OcrPrivacyRedactor.redact(sample)
        assertFalse(redacted.contains("13812345678"))
        assertFalse(redacted.contains("186 9876 5432"))
        assertFalse(redacted.contains("159-0011-2233"))
        assertFalse(redacted.contains("135 888 99999"))
        assertTrue(redacted.contains(OcrPrivacyRedactor.TOKEN_PHONE))
    }

    @Test
    fun redacts18DigitAnd15DigitChineseIdNumbers() {
        val sample = """
            中华人民共和国居民身份证
            公民身份号码 11010119980512123X
            复核证件 310104 19951122 0412
            老版身份证号：110101850101123
        """.trimIndent()

        val redacted = OcrPrivacyRedactor.redact(sample)
        assertFalse(redacted.contains("11010119980512123X"))
        assertFalse(redacted.contains("310104 19951122 0412"))
        assertFalse(redacted.contains("110101850101123"))
        assertTrue(redacted.contains(OcrPrivacyRedactor.TOKEN_ID))
    }

    @Test
    fun redactsBankCardNumbersWithoutCorruptingTimestamps() {
        val sample = """
            招商银行储蓄卡 6225 8801 2345 6789
            工商银行卡号 6222021001123456789
            建设银行 6217-0012-3456-7890
            截图时间 2025-03-14-21-30-12
        """.trimIndent()

        val redacted = OcrPrivacyRedactor.redact(sample)
        assertFalse(redacted.contains("6225 8801 2345 6789"))
        assertFalse(redacted.contains("6222021001123456789"))
        assertFalse(redacted.contains("6217-0012-3456-7890"))
        assertTrue(redacted.contains(OcrPrivacyRedactor.TOKEN_BANK_CARD))
        assertTrue(redacted.contains("2025-03-14-21-30-12"))
    }

    @Test
    fun redactsOtpAndVerificationCodesBeforeOrAfterKeywords() {
        val sample = """
            【某平台】您的登录验证码：849201，5分钟内有效。
            动态密码 47291038 请勿泄露给他人。
            Your verification code is 654321. OTP: 9081
            583921 是您的本次支付校验码。
        """.trimIndent()

        val redacted = OcrPrivacyRedactor.redact(sample)
        assertFalse(redacted.contains("849201"))
        assertFalse(redacted.contains("47291038"))
        assertFalse(redacted.contains("654321"))
        assertFalse(redacted.contains("9081"))
        assertFalse(redacted.contains("583921"))
        assertTrue(redacted.contains(OcrPrivacyRedactor.TOKEN_OTP))
        assertTrue(redacted.contains("5分钟"))
    }

    @Test
    fun redactsMonetaryAmountsAcrossCurrencySymbolsUnitsAndPaymentLabels() {
        val sample = """
            微信支付凭证
            付款成功 ¥128.50
            商品总额 ￥1,299.00元
            实付款：328.90
            合计 45.6
            账户余额 12,345.67
            美元账单 $49.99 / 299 RMB / USD 19.99 / 88.5元
        """.trimIndent()

        val redacted = OcrPrivacyRedactor.redact(sample)
        assertFalse(redacted.contains("128.50"))
        assertFalse(redacted.contains("1,299.00"))
        assertFalse(redacted.contains("328.90"))
        assertFalse(redacted.contains("45.6"))
        assertFalse(redacted.contains("12,345.67"))
        assertFalse(redacted.contains("49.99"))
        assertFalse(redacted.contains("299 RMB"))
        assertFalse(redacted.contains("19.99"))
        assertFalse(redacted.contains("88.5"))
        assertTrue(redacted.contains(OcrPrivacyRedactor.TOKEN_AMOUNT))
    }

    @Test
    fun redactForCloudPromptTruncatesCleanlyWithoutSplittingPlaceholderTokens() {
        val longText = "订单详情 " + "普通文字内容".repeat(22) + " 联系 13812345678 实付 ¥888.00"
        val excerpt = OcrPrivacyRedactor.redactForCloudPrompt(longText, maxChars = 140)
        assertTrue(excerpt.length <= 140)
        assertFalse(excerpt.contains("13812345678"))
        assertFalse(excerpt.contains("888.00"))
        assertTrue("Must not leave unclosed bracket in excerpt: $excerpt", excerpt.count { it == '[' } == excerpt.count { it == ']' })
    }
}
