/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewJudgmentTest {
    @Test
    fun quickReactionsMapToTheirStarRatings() {
        assertEquals(1f, Reaction.PASS.toRating(), 0f)
        assertEquals(4f, Reaction.MAYBE.toRating(), 0f)
        assertEquals(7f, Reaction.LOVE.toRating(), 0f)
        assertEquals(Reaction.PASS, ratingReaction(1f))
        assertEquals(Reaction.MAYBE, ratingReaction(4f))
        assertEquals(Reaction.LOVE, ratingReaction(7f))
        assertNull(ratingReaction(3.5f))
    }

    @Test
    fun starRatingsMapToNearestReactionWithTiesMappedToMaybe() {
        assertEquals(Reaction.PASS, nearestRatingReaction(0f))
        assertEquals(Reaction.PASS, nearestRatingReaction(2f))
        assertEquals(Reaction.MAYBE, nearestRatingReaction(2.5f))
        assertEquals(Reaction.MAYBE, nearestRatingReaction(5f))
        assertEquals(Reaction.MAYBE, nearestRatingReaction(5.5f))
        assertEquals(Reaction.LOVE, nearestRatingReaction(6f))
        assertEquals(Reaction.LOVE, nearestRatingReaction(7f))
    }

    @Test
    fun legacyReactionsMigrateToRatingsWithStarsTakingPrecedence() {
        val project = BabyNameProject().apply {
            scores[1] = 3.5f
            reactions.putAll(mapOf(1 to Reaction.LOVE, 2 to Reaction.MAYBE, 3 to Reaction.PASS))
            removedNames[4] = RemovedName(2.5f, 0, Reaction.LOVE)
            removedNames[5] = RemovedName(null, 1, Reaction.MAYBE)
        }

        assertTrue(project.migrateLegacyRatings())

        assertEquals(mapOf(1 to 3.5f, 2 to 4f, 3 to 1f, 4 to 2.5f, 5 to 4f), project.scores)
        assertEquals(listOf(4, 5), project.nexts)
        assertTrue(project.reactions.isEmpty())
        assertTrue(project.removedNames.isEmpty())
        assertTrue(project.needSaving)
        assertFalse(project.migrateLegacyRatings())
    }
}
