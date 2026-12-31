/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import org.junit.Assert.assertEquals
import org.junit.Test

class TopNamesPresentationTest {
    @Test
    fun copyTextKeepsTheExistingNameAndScoreFormat() {
        val result = formatTopNames(
            listOf(
                topName(rank = 1, name = "Amina", score = 4f),
                topName(rank = 2, name = "Noor", score = 7f)
            ),
            emptyMessage = "No names rated"
        )

        assertEquals("Amina: 4.0\nNoor: 7.0\n", result)
    }

    @Test
    fun emptyTopNamesUseTheExistingEmptyMessage() {
        assertEquals(
            "No names rated",
            formatTopNames(emptyList(), emptyMessage = "No names rated")
        )
    }

    @Test
    fun reactionCopyUsesLocalizedLabelsRatherThanScores() {
        val names = listOf(topName(rank = 1, name = "Amina", score = 0f, reaction = Reaction.LOVE))
        assertEquals("Amina: J’adore\n", formatTopNames(names, "Empty") { "J’adore" })
    }

    private fun topName(
        rank: Int,
        name: String,
        score: Float,
        reaction: Reaction? = null
    ) = TopNameRow(
        rank = rank,
        item = ReviewListItem(
            id = rank,
            name = name,
            details = "",
            score = score,
            matchRanges = emptyList(),
            reaction = reaction
        )
    )
}
