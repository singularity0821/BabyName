/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class ShortlistSortPreferenceTest {
    @Test
    fun sortIsRememberedPerShortlistAndFallsBackToDefault() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = UUID.randomUUID().toString()
        val second = UUID.randomUUID().toString()
        try {
            assertEquals(
                ReviewSort.RELEVANCE,
                ShortlistSortPreference.get(context, first, ReviewSort.RELEVANCE)
            )
            ShortlistSortPreference.set(context, first, ReviewSort.NAME_ASCENDING)
            ShortlistSortPreference.set(context, second, ReviewSort.RATING_DESCENDING)
            assertEquals(
                ReviewSort.NAME_ASCENDING,
                ShortlistSortPreference.get(context, first, ReviewSort.RANDOM)
            )
            assertEquals(
                ReviewSort.RATING_DESCENDING,
                ShortlistSortPreference.get(context, second, ReviewSort.RANDOM)
            )
            ShortlistSortPreference.remove(context, first)
            assertEquals(
                ReviewSort.RELEVANCE,
                ShortlistSortPreference.get(context, first, ReviewSort.RELEVANCE)
            )
        } finally {
            ShortlistSortPreference.remove(context, first)
            ShortlistSortPreference.remove(context, second)
        }
    }

    @Test
    fun savedInstanceSortTakesPrecedenceOverShortlistPreference() {
        val state = Bundle().apply {
            ReviewFilters(sort = ReviewSort.NAME_DESCENDING).putInto(this)
        }
        val restored = reviewFiltersFrom(state, defaultSort = ReviewSort.NAME_ASCENDING)
        assertEquals(ReviewSort.NAME_DESCENDING, restored.sort)
    }

    @Test
    fun filtersAreRememberedPerShortlistAndCanBeRemoved() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = UUID.randomUUID().toString()
        val second = UUID.randomUUID().toString()
        val defaults = ReviewFilters(hideBelowRating = 4f, sort = ReviewSort.NAME_ASCENDING)
        val saved = defaults.copy(pattern = "Al", origins = setOf("France"), includeUnrated = true)
        try {
            assertEquals(defaults, ShortlistFilterPreference.get(context, first, defaults))
            ShortlistFilterPreference.set(context, first, saved)
            assertEquals(saved, ShortlistFilterPreference.get(context, first, defaults))
            assertEquals(defaults, ShortlistFilterPreference.get(context, second, defaults))
            val newSort = defaults.copy(sort = ReviewSort.RATING_ASCENDING)
            assertEquals(saved.copy(sort = newSort.sort), ShortlistFilterPreference.get(context, first, newSort))
            ShortlistFilterPreference.remove(context, first)
            assertEquals(defaults, ShortlistFilterPreference.get(context, first, defaults))
        } finally {
            ShortlistFilterPreference.remove(context, first)
            ShortlistFilterPreference.remove(context, second)
        }
    }
}
