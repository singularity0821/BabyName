/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NamePatternFiltersTest {
    @Test
    fun generatedRegexQuotesUserTextAndCombinesAllConditions() {
        val filters = NamePatternFilters(
            startsWith = "A.",
            contains = "x+y",
            endsWith = "[",
            minimumLetters = 3,
            maximumLetters = 7,
            ignoreCase = false
        )
        val pattern = Pattern.compile(checkNotNull(filters.toRegexString()))

        assertTrue(pattern.matcher("A.x+yZ[").matches())
        assertFalse(pattern.matcher("Aax+yZ[").matches())
        assertFalse(pattern.matcher("A.x+yZ[1").matches())
    }

    @Test
    fun allLogicSupportsNegatedConditions() {
        val filters = NamePatternFilters(
            conditions = listOf(
                NamePatternCondition(
                    NamePatternConditionType.STARTS_WITH,
                    "A",
                    negated = true
                ),
                NamePatternCondition(NamePatternConditionType.CONTAINS, "e")
            ),
            logic = NamePatternConditionLogic.ALL
        )
        val pattern = Pattern.compile(checkNotNull(filters.toRegexString()))

        assertTrue(pattern.matcher("Megan").matches())
        assertFalse(pattern.matcher("Alex").matches())
        assertFalse(pattern.matcher("Maya").matches())
    }

    @Test
    fun anyLogicMatchesWhenOneConditionMatches() {
        val filters = NamePatternFilters(
            conditions = listOf(
                NamePatternCondition(
                    NamePatternConditionType.STARTS_WITH,
                    "A",
                    negated = true
                ),
                NamePatternCondition(NamePatternConditionType.ENDS_WITH, "n")
            ),
            logic = NamePatternConditionLogic.ANY
        )
        val pattern = Pattern.compile(checkNotNull(filters.toRegexString()))

        assertTrue(pattern.matcher("Aiden").matches())
        assertTrue(pattern.matcher("Maya").matches())
        assertFalse(pattern.matcher("Alex").matches())
    }

    @Test
    fun negatedConditionsQuoteUserText() {
        val filters = NamePatternFilters(
            conditions = listOf(
                NamePatternCondition(
                    NamePatternConditionType.STARTS_WITH,
                    ".",
                    negated = true
                )
            )
        )
        val pattern = Pattern.compile(checkNotNull(filters.toRegexString()))

        assertTrue(pattern.matcher("Alex").matches())
        assertFalse(pattern.matcher(".Alex").matches())
    }

    @Test
    fun exactAndNotExactConditionsRequireTheWholeName() {
        val exact = Pattern.compile(
            checkNotNull(
                NamePatternFilters(
                    conditions = listOf(
                        NamePatternCondition(NamePatternConditionType.IS, "A.*")
                    ),
                    ignoreCase = false
                ).toRegexString()
            )
        )
        assertTrue(exact.matcher("A.*").matches())
        assertFalse(exact.matcher("A123").matches())
        assertFalse(exact.matcher("A.*x").matches())

        val notExact = Pattern.compile(
            checkNotNull(
                NamePatternFilters(
                    conditions = listOf(
                        NamePatternCondition(NamePatternConditionType.IS, "Alex", negated = true)
                    )
                ).toRegexString()
            )
        )
        assertFalse(notExact.matcher("Alex").matches())
        assertFalse(notExact.matcher("aLeX").matches())
        assertTrue(notExact.matcher("Alexandra").matches())
    }

    @Test
    fun letterRangeCountsUnicodeLettersButNotSeparators() {
        val pattern = Pattern.compile(
            checkNotNull(NamePatternFilters(minimumLetters = 3, maximumLetters = 3).toRegexString())
        )

        assertTrue(pattern.matcher("Éa-n").matches())
        assertFalse(pattern.matcher("É-a-").matches())
    }

    @Test
    fun invalidLetterRangesDoNotGenerateRegex() {
        assertEquals(
            NamePatternFilterError.MINIMUM,
            NamePatternFilters(minimumLetters = -1).validationError()
        )
        assertEquals(
            NamePatternFilterError.MAXIMUM,
            NamePatternFilters(maximumLetters = 101).validationError()
        )
        assertEquals(
            NamePatternFilterError.RANGE,
            NamePatternFilters(minimumLetters = 5, maximumLetters = 4).validationError()
        )
        assertNull(NamePatternFilters(minimumLetters = 5, maximumLetters = 4).toRegexString())
    }

    @Test
    fun legacyPatternConversionIsConservativeAndPreservesCase() {
        val filters = checkNotNull(NamePatternFilters.fromLegacyPattern("(?iu)^Alex.*$"))
        val pattern = Pattern.compile(checkNotNull(filters.toRegexString()))

        assertEquals("Alex", filters.startsWith)
        assertTrue(filters.ignoreCase)
        assertTrue(pattern.matcher("aLexandre").matches())
        assertNull(NamePatternFilters.fromLegacyPattern("(?=.*Alex).*"))
    }
}
