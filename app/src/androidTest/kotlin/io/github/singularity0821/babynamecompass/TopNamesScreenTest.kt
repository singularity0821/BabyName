/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class TopNamesScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun topNamesUseListRowsAndOpenFullNameDetails() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val item = ReviewListItem(
            id = 91,
            name = "Amina",
            details = "Origin: Arabic",
            score = 5f,
            matchRanges = emptyList(),
            meaning = NameMeaningMatch(
                "Amina",
                "trustworthy",
                NameMeaningMatchType.DIRECT
            ),
            genderIcon = ReviewGenderIcon.FEMALE
        )
        var spokenName: String? = null
        compose.setContent {
            MaterialTheme {
                TopNamesScreen(
                    title = "Family shortlist",
                    names = listOf(TopNameRow(rank = 1, item = item)),
                    onBack = {},
                    onCopy = {},
                    onSpeak = { spokenName = it },
                    onSearchWiktionary = {}
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.top_names_heading))
            .assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.top_title)).assertIsDisplayed()
        compose.onNodeWithTag("topNameRow-91").assertIsDisplayed()
        val ratingNode = compose.onNodeWithTag(
            "topNameRating-91",
            useUnmergedTree = true
        )
        ratingNode.assertIsDisplayed()
        assertFalse(
            ratingNode.fetchSemanticsNode().config.contains(SemanticsActions.OnClick)
        )
        compose.onNodeWithTag("reviewListMeaning-91", useUnmergedTree = true)
            .assertIsDisplayed()
        compose.onNodeWithContentDescription(
            context.getString(R.string.gender_female),
            useUnmergedTree = true
        )
            .assertIsDisplayed()
        compose.onNodeWithTag("topNameSpeak-91", useUnmergedTree = true).performClick()
        compose.runOnIdle { assertEquals("Amina", spokenName) }

        compose.onNodeWithTag("topNameRow-91").performClick()
        compose.onNodeWithTag("reviewDetailMeaning").assertIsDisplayed()
        compose.onNodeWithTag("reviewDetailSpeakButton").assertIsDisplayed()
        compose.onNodeWithTag("reviewDetailJudgmentFooter").assertDoesNotExist()
    }

    @Test
    fun reactionRatingsUseReadOnlyReactionIcons() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val item = ReviewListItem(
            id = 92,
            name = "Noor",
            details = "",
            score = Reaction.LOVE.toRating(),
            matchRanges = emptyList(),
            reaction = Reaction.LOVE
        )
        compose.setContent {
            MaterialTheme {
                TopNamesScreen(
                    title = "Family shortlist",
                    names = listOf(TopNameRow(rank = 1, item = item)),
                    judgmentMode = ReviewJudgmentMode.REACTIONS,
                    onBack = {},
                    onCopy = {},
                    onSpeak = {},
                    onSearchWiktionary = {}
                )
            }
        }

        val ratingNode = compose.onNodeWithTag(
            "topNameRating-92",
            useUnmergedTree = true
        )
        ratingNode.assertIsDisplayed()
        assertFalse(
            ratingNode.fetchSemanticsNode().config.contains(SemanticsActions.OnClick)
        )
        compose.onNodeWithTag("topNameReactionIcon-LOVE", useUnmergedTree = true)
            .assertIsDisplayed()
        compose.onNodeWithTag("topNameReactionIcon-MAYBE").assertDoesNotExist()
        compose.onNodeWithTag("topNameReactionIcon-PASS").assertDoesNotExist()
        compose.onNodeWithContentDescription(
            context.getString(
                R.string.reaction_accessibility,
                context.getString(R.string.reaction_love),
                "Noor"
            ),
            useUnmergedTree = true
        ).assertIsDisplayed()
    }
}
