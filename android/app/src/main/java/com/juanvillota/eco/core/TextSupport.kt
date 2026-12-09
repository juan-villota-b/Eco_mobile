package com.juanvillota.eco.core

import java.text.Normalizer

/** Small, dependency-free text helpers shared by the deterministic core. */
internal object TextSupport {
    private val marks = Regex("\\p{Mn}+")
    private val whitespace = Regex("\\s+")

    /** Lowercases and removes accents so regexes can be written in plain ASCII. */
    fun foldLower(value: String): String {
        val decomposed = Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD)
        return marks.replace(decomposed, "")
    }

    fun collapse(value: String): String = whitespace.replace(value.trim(), " ")

    fun clean(value: String, limit: Int): String = collapse(value).take(limit)

    fun preview(value: String, limit: Int = 160): String {
        val clean = clean(value, limit + 1)
        return if (clean.length <= limit) clean else clean.take(limit - 1).trimEnd() + "…"
    }

    fun trimPunctuation(value: String): String =
        value.trim().trim(' ', '.', ',', ';', ':', '¿', '?', '¡', '!')
}
