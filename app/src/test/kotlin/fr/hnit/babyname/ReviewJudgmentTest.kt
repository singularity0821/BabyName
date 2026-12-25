/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package fr.hnit.babyname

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
    fun legacyReactionsMigrateToRatingsWithStarsTakingPrecedence() {
        val project = BabyNameProject().apply {
            scores[1] = 3.5f
            reactions.putAll(mapOf(1 to Reaction.LOVE, 2 to Reaction.MAYBE, 3 to Reaction.PASS))
            removedNames[4] = RemovedName(2.5f, 0, Reaction.LOVE)
            removedNames[5] = RemovedName(null, 1, Reaction.MAYBE)
        }

        assertTrue(project.migrateLegacyRatings())

        assertEquals(mapOf(1 to 3.5f, 2 to 4f, 3 to 1f), project.scores)
        assertTrue(project.reactions.isEmpty())
        assertEquals(RemovedName(2.5f, 0), project.removedNames[4])
        assertEquals(RemovedName(4f, 1), project.removedNames[5])
        assertTrue(project.needSaving)
        assertFalse(project.migrateLegacyRatings())
    }
}
