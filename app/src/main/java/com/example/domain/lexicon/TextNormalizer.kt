package com.example.domain.lexicon

import java.text.Normalizer
import java.util.Locale

object TextNormalizer {
    private val APOSTROPHE_REGEX = Regex("[\u2018\u2019\u02BC`]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val FTS_TOKEN_CLEAN_REGEX = Regex("[^\\p{L}\\p{N}']+")
    private val FTS_RESERVED_OPERATORS = setOf("AND", "OR", "NOT", "NEAR")

    fun normalizeEnglish(raw: String): String {
        if (raw.isEmpty()) return ""
        val nfc = Normalizer.normalize(raw, Normalizer.Form.NFC)
        val apostrophe = APOSTROPHE_REGEX.replace(nfc, "'")
        return MULTI_SPACE_REGEX.replace(apostrophe, " ")
            .trim()
            .lowercase(Locale.ROOT)
    }

    fun cleanWordToken(raw: String): String {
        val norm = normalizeEnglish(raw)
        return norm.trim('\'', '-', '.', ',', ';', ':', '!', '?', '"', '(', ')', '—', '–')
    }

    /**
     * Proper Turkish lowercasing preserving dotted/dotless I (`İ -> i`, `I -> ı`).
     */
    fun normalizeTurkish(raw: String): String {
        if (raw.isEmpty()) return ""
        val nfc = Normalizer.normalize(raw, Normalizer.Form.NFC)
        val sb = StringBuilder(nfc.length)
        for (ch in nfc) {
            when (ch) {
                'İ' -> sb.append('i')
                'I' -> sb.append('ı')
                'Ş' -> sb.append('ş')
                'Ğ' -> sb.append('ğ')
                'Ü' -> sb.append('ü')
                'Ö' -> sb.append('ö')
                'Ç' -> sb.append('ç')
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return MULTI_SPACE_REGEX.replace(sb.toString(), " ").trim()
    }

    /**
     * Diacritics-folded ASCII Turkish representation (`ş->s, ğ->g, ı->i, ö->o, ü->u, ç->c`).
     */
    fun foldTurkishAscii(raw: String): String {
        val tr = normalizeTurkish(raw)
        if (tr.isEmpty()) return ""
        val sb = StringBuilder(tr.length)
        for (ch in tr) {
            sb.append(
                when (ch) {
                    'ç' -> 'c'
                    'ğ' -> 'g'
                    'ı', 'î' -> 'i'
                    'ö' -> 'o'
                    'ş' -> 's'
                    'ü', 'û' -> 'u'
                    'â' -> 'a'
                    else -> ch
                },
            )
        }
        return sb.toString()
    }

    /**
     * Builds a safe prefix MATCH expression for SQLite FTS4/FTS5.
     * Escapes/strips SQL operators, quotes, wildcards (`%`, `_`, `*`), and boolean keywords
     * so user input can never cause SQLite FTS syntax errors or injection.
     */
    fun buildSafeFtsPrefixQuery(rawQuery: String): String? {
        val normalized = normalizeTurkish(rawQuery)
        if (normalized.isBlank()) return null

        val folded = foldTurkishAscii(normalized)
        val rawTokens = FTS_TOKEN_CLEAN_REGEX.split(folded)
            .map { it.trim('\'') }
            .filter { it.isNotEmpty() }
            .filterNot { it.uppercase(Locale.ROOT) in FTS_RESERVED_OPERATORS }
            .take(6)

        if (rawTokens.isEmpty()) return null
        return rawTokens.joinToString(separator = " ") { token ->
            val sanitized = token.replace("'", "")
            if (sanitized.length >= 2) "$sanitized*" else sanitized
        }.takeIf { it.isNotBlank() }
    }
}
