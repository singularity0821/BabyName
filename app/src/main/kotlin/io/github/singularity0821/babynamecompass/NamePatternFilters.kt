/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import java.io.Serializable
import java.util.regex.Pattern

internal enum class NamePatternConditionType {
    IS,
    STARTS_WITH,
    CONTAINS,
    ENDS_WITH
}

internal enum class NamePatternConditionLogic {
    ALL,
    ANY
}

internal data class NamePatternCondition(
    val type: NamePatternConditionType,
    val value: String,
    val negated: Boolean = false
) : Serializable {
    companion object {
        private const val serialVersionUID = 1L
    }
}

internal data class NamePatternFilters(
    val startsWith: String = "",
    val contains: String = "",
    val endsWith: String = "",
    val minimumLetters: Int? = null,
    val maximumLetters: Int? = null,
    val ignoreCase: Boolean = true,
    val conditions: List<NamePatternCondition>? = null,
    val logic: NamePatternConditionLogic? = null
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

    fun conditionsForEditing(): List<NamePatternCondition> = conditions ?: buildList {
        if (startsWith.isNotEmpty()) {
            add(NamePatternCondition(NamePatternConditionType.STARTS_WITH, startsWith))
        }
        if (contains.isNotEmpty()) {
            add(NamePatternCondition(NamePatternConditionType.CONTAINS, contains))
        }
        if (endsWith.isNotEmpty()) {
            add(NamePatternCondition(NamePatternConditionType.ENDS_WITH, endsWith))
        }
    }

    fun conditionLogic(): NamePatternConditionLogic = logic ?: NamePatternConditionLogic.ALL

    fun toRegexString(): String? {
        if (validationError() != null) return null

        val constraints = buildList {
            if (minimumLetters != null || maximumLetters != null) {
                val minimum = minimumLetters ?: 0
                val quantifier = when {
                    maximumLetters == null -> "{$minimum,}"
                    else -> "{$minimum,$maximumLetters}"
                }
                add("(?=(?:\\P{L}*\\p{L})$quantifier\\P{L}*)")
            }
            val assertions = conditionsForEditing()
                .filter { it.value.isNotEmpty() }
                .map { condition ->
                    val quotedValue = Pattern.quote(condition.value)
                    val expression = when (condition.type) {
                        NamePatternConditionType.IS -> "$quotedValue\$"
                        NamePatternConditionType.STARTS_WITH -> quotedValue
                        NamePatternConditionType.CONTAINS -> ".*$quotedValue"
                        NamePatternConditionType.ENDS_WITH -> ".*$quotedValue\$"
                    }
                    if (condition.negated) "(?!$expression)" else "(?=$expression)"
                }
            if (assertions.isNotEmpty()) {
                add(
                    if (conditionLogic() == NamePatternConditionLogic.ANY && assertions.size > 1) {
                        "(?:${assertions.joinToString("|")})"
                    } else {
                        assertions.joinToString("")
                    }
                )
            }
        }
        if (constraints.isEmpty()) return ".*"
        val flags = if (ignoreCase) "(?iu)" else ""
        return flags + "^" + constraints.joinToString("") + ".*\$"
    }

    fun hasRules(): Boolean = conditionsForEditing().any { it.value.isNotEmpty() } ||
        minimumLetters != null || maximumLetters != null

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
