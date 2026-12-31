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

class ReviewPresentationTest {
    @Test
    fun genderIndicatorCombinesOriginGendersWithoutInventingUnknownData() {
        fun name(vararg genders: BabyName.Gender) = BabyName(
            1,
            "Alex",
            genders.mapIndexed { index, gender ->
                BabyName.Origin("Origin $index", gender, null)
            }.toTypedArray()
        )

        assertEquals(ReviewGenderIcon.MALE, reviewGenderIcon(name(BabyName.Gender.MOSTLY_MALE)))
        assertEquals(ReviewGenderIcon.FEMALE, reviewGenderIcon(name(BabyName.Gender.FEMALE)))
        assertEquals(
            ReviewGenderIcon.UNISEX,
            reviewGenderIcon(name(BabyName.Gender.MALE, BabyName.Gender.FEMALE))
        )
        assertNull(reviewGenderIcon(name()))
    }

    @Test
    fun filterIndicatorDoesNotTreatSortAsAnActiveFilter() {
        assertFalse(ReviewFilters(sort = ReviewSort.NAME_ASCENDING).hasFilterChanges())
        assertTrue(ReviewFilters(pattern = "Alex", sort = ReviewSort.NAME_ASCENDING).hasFilterChanges())
    }

    @Test
    fun progressCountsSavedRatingsRatherThanVisitedNames() {
        val nameIds = listOf(1, 2, 3, 4)
        val scores = mapOf(2 to 0f, 4 to 5f)

        assertEquals(2, reviewedNamesCount(nameIds, scores))
        assertEquals(50, reviewedPercent(reviewedNamesCount(nameIds, scores), nameIds.size))
        assertEquals(0f, reviewedFraction(0, 0), 0f)
        assertEquals(1f, reviewedFraction(8, 4), 0f)
    }
}
