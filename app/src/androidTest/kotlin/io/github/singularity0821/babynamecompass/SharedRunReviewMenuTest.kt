/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SharedRunReviewMenuTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun sharedReviewShowsCommonReviewActions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var selectedAction: ReviewMenuAction? = null
        compose.setContent {
            MaterialTheme {
                FlipReviewScreen(
                    title = "Shared run",
                    name = "Avery",
                    details = "",
                    meaning = null,
                    position = 1,
                    total = 1,
                    revision = 0,
                    rating = 0f,
                    judgmentMode = ReviewJudgmentMode.STARS,
                    reaction = null,
                    canGoPrevious = false,
                    canGoNext = false,
                    candidates = listOf(1 to "Avery"),
                    filters = ReviewFilters(),
                    origins = emptyList(),
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onPrevious = {},
                    onNext = {},
                    onFiltersChange = {},
                    onSpeak = {},
                    onSearchWiktionary = {},
                    onRatingChange = {},
                    onReactionChange = {},
                    onMenuAction = { selectedAction = it },
                    viewMode = NameReviewMode.FLIP,
                    onViewModeChange = {},
                    menuActions = sharedRunReviewMenuActions(NameReviewMode.FLIP),
                    allowAddingCandidates = false
                )
            }
        }

        compose.onNodeWithContentDescription(context.getString(R.string.review_more_actions))
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithText(context.getString(R.string.menu_settings)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.saved_runs_top_names))
            .assertIsDisplayed()
            .performClick()
        compose.runOnIdle {
            assertEquals(ReviewMenuAction.TOP_NAMES, selectedAction)
        }
        compose.onNodeWithContentDescription(context.getString(R.string.review_more_actions))
            .performClick()
        compose.onNodeWithText(context.getString(R.string.saved_runs_edit_filters)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.menu_shuffle))
            .assertIsDisplayed()
            .performClick()

        compose.runOnIdle {
            assertEquals(ReviewMenuAction.SHUFFLE, selectedAction)
        }
    }
}
