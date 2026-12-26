/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewFiltersTest {
    @Test
    fun defaultCutoffHidesRatingsBelowFourAndLeavesUnratedNamesVisible() {
        assertFalse(isRatingVisible(1f, DEFAULT_HIDE_BELOW_RATING))
        assertFalse(isRatingVisible(3.5f, DEFAULT_HIDE_BELOW_RATING))
        assertTrue(isRatingVisible(4f, DEFAULT_HIDE_BELOW_RATING))
        assertTrue(isRatingVisible(null, DEFAULT_HIDE_BELOW_RATING))
    }

    @Test
    fun ratingFilterSelectsMultipleLevelsAndUnratedNames() {
        val ids = listOf(1, 2, 3, 4)
        val scores = mapOf(1 to 3f, 2 to 4f, 3 to 5f)
        val filters = ReviewFilters(ratingLevels = setOf(3f, 5f), includeUnrated = true)

        assertEquals(
            listOf(1, 3, 4),
            visibleReviewIds(ids, scores, filters, hideBelowRating = 0f) {
                BabyName(it, "Name $it", emptyArray())
            }
        )
    }

    @Test
    fun noManualRatingSelectionDoesNotRestrictTheList() {
        val ids = listOf(1, 2)
        val scores = mapOf(1 to 2f)

        assertEquals(
            ids,
            visibleReviewIds(ids, scores, ReviewFilters(), hideBelowRating = 0f) {
                BabyName(it, "Name $it", emptyArray())
            }
        )
    }

    @Test
    fun reactionFilterMatchesOnlyLoveMaybePassAndUnrated() {
        val ids = listOf(1, 2, 3, 4, 5)
        val scores = mapOf(1 to 1f, 2 to 3f, 3 to 4f, 4 to 7f)
        val filters = ReviewFilters(
            ratingLevels = setOf(1f, 3f, 4f, 7f),
            includeUnrated = true
        )

        assertEquals(
            setOf(1f, 4f, 7f),
            filters.ratingLevelsForMode(ReviewJudgmentMode.REACTIONS)
        )
        assertEquals(
            listOf(1, 3, 4, 5),
            visibleReviewIds(
                ids,
                scores,
                filters,
                hideBelowRating = 0f,
                judgmentMode = ReviewJudgmentMode.REACTIONS
            ) {
                BabyName(it, "Name $it", emptyArray())
            }
        )
    }

    @Test
    fun ratingFilterActivityIsModeAware() {
        val starOnlyFilter = ReviewFilters(ratingLevels = setOf(3f))

        assertTrue(starOnlyFilter.hasFilterChanges(ReviewJudgmentMode.STARS))
        assertFalse(starOnlyFilter.hasFilterChanges(ReviewJudgmentMode.REACTIONS))
    }

    @Test
    fun ratingChoicesAndCutoffsSkipHalfStarsAndFollowJudgmentMode() {
        assertEquals(
            (0..7).map { it.toFloat() }.toSet(),
            ratingChoicesForMode(ReviewJudgmentMode.STARS)
        )
        assertEquals(
            listOf(0f, 1f, 4f, 7f),
            hideBelowRatingOptions(ReviewJudgmentMode.REACTIONS)
        )
        assertFalse(3.5f in ratingChoicesForMode(ReviewJudgmentMode.STARS))
        assertFalse(3.5f in hideBelowRatingOptions(ReviewJudgmentMode.STARS))
    }
}
