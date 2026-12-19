package com.photoorganizer.app.domain.classifier

/**
 * Generates FTS-friendly search tokens for mixed CJK + Latin/digit text.
 * SQLite's built-in unicode61 tokenizer does not segment Chinese phrases without spaces,
 * so indexing CJK unigrams + bigrams enables instant FTS4 matches for arbitrary Chinese
 * substrings like "抚仙湖" or "面经".
 */
object CjkTokenizer {
    fun buildSearchTokens(vararg texts: String?): String {
        val tokens = LinkedHashSet<String>()
        for (raw in texts) {
            if (raw.isNullOrBlank()) continue
            val normalized = raw.lowercase()
            val cjkBuffer = StringBuilder()
            val latinBuffer = StringBuilder()

            fun flushCjk() {
                if (cjkBuffer.isEmpty()) return
                val seq = cjkBuffer.toString()
                for (i in seq.indices) {
                    tokens.add(seq[i].toString())
                    if (i + 1 < seq.length) {
                        tokens.add(seq.substring(i, i + 2))
                    }
                }
                cjkBuffer.clear()
            }

            fun flushLatin() {
                if (latinBuffer.isEmpty()) return
                tokens.add(latinBuffer.toString())
                latinBuffer.clear()
            }

            for (ch in normalized) {
                when {
                    isCjk(ch) -> {
                        flushLatin()
                        cjkBuffer.append(ch)
                    }
                    ch.isLetterOrDigit() || ch == '_' -> {
                        flushCjk()
                        latinBuffer.append(ch)
                    }
                    else -> {
                        flushCjk()
                        flushLatin()
                    }
                }
            }
            flushCjk()
            flushLatin()
        }
        return tokens.joinToString(" ")
    }

    /**
     * Converts a user search query into a safe FTS4 MATCH expression using bigrams for CJK.
     */
    fun buildFtsQuery(rawQuery: String): String {
        val trimmed = rawQuery.trim().lowercase()
        if (trimmed.isEmpty()) return ""
        val terms = LinkedHashSet<String>()
        val cjkBuffer = StringBuilder()
        val latinBuffer = StringBuilder()

        fun flushCjk() {
            if (cjkBuffer.isEmpty()) return
            val seq = cjkBuffer.toString()
            if (seq.length == 1) {
                terms.add(seq)
            } else {
                for (i in 0 until seq.length - 1) {
                    terms.add(seq.substring(i, i + 2))
                }
            }
            cjkBuffer.clear()
        }

        fun flushLatin() {
            if (latinBuffer.isEmpty()) return
            terms.add("${latinBuffer}*")
            latinBuffer.clear()
        }

        for (ch in trimmed) {
            when {
                isCjk(ch) -> {
                    flushLatin()
                    cjkBuffer.append(ch)
                }
                ch.isLetterOrDigit() || ch == '_' -> {
                    flushCjk()
                    latinBuffer.append(ch)
                }
                else -> {
                    flushCjk()
                    flushLatin()
                }
            }
        }
        flushCjk()
        flushLatin()
        return terms.joinToString(" AND ")
    }

    private fun isCjk(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x4E00..0x9FFF) ||
            (code in 0x3400..0x4DBF) ||
            (code in 0xF900..0xFAFF)
    }
}
