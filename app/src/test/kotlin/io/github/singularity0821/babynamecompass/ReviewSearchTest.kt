/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewSearchTest {
    @Test
    fun searchMatchesOnlyReviewCandidatesIgnoringCaseAndOuterWhitespace() {
        val candidates = listOf(1 to "Alice", 2 to "Malik", 3 to "Bob")
        assertEquals(listOf(1 to "Alice", 2 to "Malik"), findReviewCandidates(candidates, " ALi "))
        assertTrue(findReviewCandidates(candidates, " ").isEmpty())
        assertTrue(findReviewCandidates(candidates, "Zoë").isEmpty())
    }

    @Test
    fun customNamesAppendInStableOrderWithoutDuplicatingDatabaseNames() {
        val names = arrayListOf(
            BabyName(0, "Alice", emptyArray()),
            BabyName(1, "Bob", emptyArray())
        )
        BabyNameDatabase.appendCustomNames(names, listOf("Zoë", "Alice", "Ari", "Zoë"))
        assertEquals(listOf("Alice", "Bob", "Zoë", "Ari"), names.map { it.name })
        assertEquals(listOf(0, 1, 2, 3), names.map { it.id })
        assertTrue(names.last().origins.isEmpty())
    }

    @Test
    fun customNamesRejectBlankOrControlCharacters() {
        assertFalse(BabyNameDatabase.isValidCustomName(" "))
        assertFalse(BabyNameDatabase.isValidCustomName("A\nB"))
        assertTrue(BabyNameDatabase.isValidCustomName("Zoë-Marie"))
    }

    @Test
    fun savingListReviewRetainsAdditionsAndOriginalOrder() {
        val project = BabyNameProject().apply {
            nexts = listOf(1, 2, 3)
            nextsIndex = 2
        }
        saveScrollReview(project, listOf(4, 3, 1), mapOf(4 to 5f))
        assertEquals(listOf(1, 3, 4), project.nexts)
        assertEquals(1, project.nextsIndex)
        assertEquals(5f, project.scores[4])
    }

    @Test
    fun customNameIsVisibleWithoutOriginOrGenderFilters() {
        val custom = BabyName(0, "Zoë", emptyArray())
        assertTrue(ReviewFilters().matcher()(custom))
        assertFalse(ReviewFilters(gender = BabyNameProject.GenderSelection.FEMALE).matcher()(custom))
        assertFalse(ReviewFilters(origins = setOf("France")).matcher()(custom))
    }

    @Test
    fun revealingSearchResultClearsOnlyConflictingFilters() {
        val name = BabyName(0, "Zoë", emptyArray())
        val filters = ReviewFilters(
            pattern = "Zo",
            gender = BabyNameProject.GenderSelection.FEMALE,
            ratingLevels = setOf(5f),
            hideBelowRating = 4f,
            sort = ReviewSort.RELEVANCE
        )
        val revealed = filters.revealing(name, 2f, ReviewJudgmentMode.STARS)
        assertEquals(BabyNameProject.GenderSelection.ALL, revealed.gender)
        assertTrue(revealed.ratingLevels.isEmpty())
        assertEquals(0f, revealed.hideBelowRating)
        assertEquals("Zo", revealed.pattern)
        assertEquals(ReviewSort.RELEVANCE, revealed.sort)
        assertEquals(revealed, revealed.revealing(name, 2f, ReviewJudgmentMode.STARS))

        val nameOnlyConflict = filters.revealing(name, 5f, ReviewJudgmentMode.STARS)
        assertEquals(setOf(5f), nameOnlyConflict.ratingLevels)
        assertEquals(4f, nameOnlyConflict.hideBelowRating)
    }
}
