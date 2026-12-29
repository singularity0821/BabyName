/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import java.io.Serializable
import java.util.regex.Pattern

internal data class NamePatternFilters(
    val startsWith: String = "",
    val contains: String = "",
    val endsWith: String = "",
    val minimumLetters: Int? = null,
    val maximumLetters: Int? = null,
    val ignoreCase: Boolean = true
) : Serializable {
    fun validationError(): NamePatternFilterError? = when {
        minimumLetters != null && minimumLetters !in 0..MAX_LETTERS ->
            NamePatternFilterError.MINIMUM
        maximumLetters != null && maximumLetters !in 0..MAX_LETTERS ->
            NamePatternFilterError.MAXIMUM
        minimumLetters != null && maximumLetters != null && minimumLetters > maximumLetters ->
            NamePatternFilterError.RANGE
        else -> null
    }

    fun toRegexString(): String? {
        if (validationError() != null) return null
        if (startsWith.isEmpty() && contains.isEmpty() && endsWith.isEmpty() &&
            minimumLetters == null && maximumLetters == null
        ) {
            return ".*"
        }

        val constraints = buildList {
            if (minimumLetters != null || maximumLetters != null) {
                val minimum = minimumLetters ?: 0
                val quantifier = when {
                    maximumLetters == null -> "{$minimum,}"
                    else -> "{$minimum,$maximumLetters}"
                }
                add("(?=(?:\\P{L}*\\p{L})$quantifier\\P{L}*)")
            }
            if (startsWith.isNotEmpty()) add("(?=${Pattern.quote(startsWith)})")
            if (contains.isNotEmpty()) add("(?=.*${Pattern.quote(contains)})")
            if (endsWith.isNotEmpty()) add("(?=.*${Pattern.quote(endsWith)}$)")
        }
        val flags = if (ignoreCase) "(?iu)" else ""
        return flags + "^" + constraints.joinToString("") + ".*\$"
    }

    fun hasRules(): Boolean = startsWith.isNotEmpty() || contains.isNotEmpty() ||
        endsWith.isNotEmpty() || minimumLetters != null || maximumLetters != null

    companion object {
        private const val serialVersionUID = 1L
        const val MAX_LETTERS = 100

        fun fromLegacyPattern(pattern: String): NamePatternFilters? {
            if (pattern == ".*") return NamePatternFilters()

            val inlineFlags = Regex("^\\(\\?([iu]+)\\)").find(pattern)
            val ignoreCase = inlineFlags?.groupValues?.get(1)?.contains('i') == true
            var source = if (inlineFlags == null) pattern else pattern.substring(inlineFlags.value.length)
            source = source.removePrefix("^").removeSuffix("\$")
            if (source == ".*") return NamePatternFilters(ignoreCase = ignoreCase)
            if (!source.endsWith(".*")) return null

            val prefix = source.removeSuffix(".*")
            if (!Regex("^[\\p{L} '-]*$").matches(prefix)) return null
            return NamePatternFilters(startsWith = prefix, ignoreCase = ignoreCase)
        }
    }
}

internal enum class NamePatternFilterError {
    MINIMUM,
    MAXIMUM,
    RANGE
}
