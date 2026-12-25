/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package fr.hnit.babyname

import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewRemovalStateTest {
    @Test
    fun restoreAllPreservesSavedOrderAndRatings() {
        val nexts = mutableListOf(0, 4)
        val scores = mutableMapOf(0 to 1f, 4 to 7f)
        val removed = linkedMapOf(
            1 to RemovedName(3f, 1),
            2 to RemovedName(null, 2),
            3 to RemovedName(6f, 3)
        )
        val state = ReviewRemovalState(nexts, scores, removed)

        val restored = state.restoreAll(listOf(3, 2, 1, 1, 99))

        assertEquals(3, restored)
        assertEquals(listOf(0, 1, 2, 3, 4), nexts)
        assertEquals(mapOf(0 to 1f, 1 to 3f, 3 to 6f, 4 to 7f), scores)
        assertEquals(emptyMap<Int, RemovedName>(), removed)
    }
}
