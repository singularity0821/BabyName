/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class SharedRunResultsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun showsQuickReactionRatingsAsStarsWhenCurrentModeIsStars() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val candidate = SharedRunCandidate("candidate-1", "Avery", emptyList())
        val match = SharedRunMatch(
            candidate = candidate,
            localRating = SharedRunRating(7f, Reaction.LOVE, revision = 1),
            partnerRating = SharedRunRating(4f, Reaction.MAYBE, revision = 1),
            category = SharedMatchCategory.MUTUAL_LIKE
        )

        compose.setContent {
            MaterialTheme {
                SharedRunResultsContent(
                    matches = listOf(match),
                    judgmentMode = ReviewJudgmentMode.STARS,
                    onSpeak = {},
                    onSearchWiktionary = {}
                )
            }
        }

        compose.onNodeWithText("Avery").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.shared_run_you)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.shared_run_partner)).assertIsDisplayed()
        compose.onNodeWithTag("sharedRunRating-stars-you").assertIsDisplayed()
        compose.onNodeWithTag("sharedRunRating-stars-partner").assertIsDisplayed()
    }

    @Test
    fun reactionModeShowsNearestIconsForNonstandardStarScores() {
        val candidate = SharedRunCandidate("candidate-2", "Riley", emptyList())
        val match = SharedRunMatch(
            candidate = candidate,
            localRating = SharedRunRating(5.5f, null, revision = 1),
            partnerRating = SharedRunRating(7f, Reaction.LOVE, revision = 1),
            category = SharedMatchCategory.MUTUAL_LIKE
        )

        compose.setContent {
            MaterialTheme {
                SharedRunResultsContent(
                    matches = listOf(match),
                    judgmentMode = ReviewJudgmentMode.REACTIONS,
                    onSpeak = {},
                    onSearchWiktionary = {}
                )
            }
        }

        compose.onNodeWithTag("sharedRunRating-reaction-you").assertIsDisplayed()
        compose.onNodeWithTag("sharedRunRating-reaction-partner").assertIsDisplayed()
    }

    @Test
    fun segmentedCategoryPickerFiltersTheResults() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val loveCandidate = SharedRunCandidate("candidate-love", "Avery", emptyList())
        val maybeCandidate = SharedRunCandidate("candidate-maybe", "Riley", emptyList())
        val matches = listOf(
            SharedRunMatch(
                candidate = loveCandidate,
                localRating = SharedRunRating(7f, Reaction.LOVE, revision = 1),
                partnerRating = SharedRunRating(7f, Reaction.LOVE, revision = 1),
                category = SharedMatchCategory.MUTUAL_LIKE
            ),
            SharedRunMatch(
                candidate = maybeCandidate,
                localRating = SharedRunRating(4f, Reaction.MAYBE, revision = 1),
                partnerRating = SharedRunRating(4f, Reaction.MAYBE, revision = 1),
                category = SharedMatchCategory.MUTUAL_MAYBE
            )
        )

        compose.setContent {
            MaterialTheme {
                SharedRunResultsContent(
                    matches = matches,
                    judgmentMode = ReviewJudgmentMode.REACTIONS,
                    onSpeak = {},
                    onSearchWiktionary = {}
                )
            }
        }

        compose.onNodeWithTag("sharedRunCategory-MUTUAL_LIKE").assertIsSelected()
        compose.onNodeWithTag("sharedRunCategory-MUTUAL_MAYBE")
            .performClick()
            .assertIsSelected()
        compose.onNodeWithText(context.getString(R.string.shared_run_mutual_maybe)).assertIsDisplayed()
        compose.onNodeWithText("Riley").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Avery").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun tappingAResultCardOpensTheTopNameDetailOverlay() {
        val candidate = SharedRunCandidate("candidate-detail", "Avery", emptyList())
        val match = SharedRunMatch(
            candidate = candidate,
            localRating = SharedRunRating(7f, Reaction.LOVE, revision = 1),
            partnerRating = SharedRunRating(7f, Reaction.LOVE, revision = 1),
            category = SharedMatchCategory.MUTUAL_LIKE
        )

        compose.setContent {
            MaterialTheme {
                SharedRunResultsContent(
                    matches = listOf(match),
                    judgmentMode = ReviewJudgmentMode.STARS,
                    onSpeak = {},
                    onSearchWiktionary = {}
                )
            }
        }

        compose.onNodeWithTag("sharedMatch-candidate-detail").performClick()
        compose.onNodeWithTag("reviewDetailOverlayCard").assertIsDisplayed()
        compose.onNodeWithTag("reviewDetailName").assertIsDisplayed()
    }

    @Test
    fun sharedTopNamesIncludesLocalNonstandardStarScoresInReactionMode() {
        val candidate = SharedRunCandidate(UUID.randomUUID().toString(), "Avery", emptyList())
        val manifest = SharedRunManifest(
            id = UUID.randomUUID().toString(),
            title = "Shared run",
            createdAtMillis = 1L,
            owner = SharedRunParticipant(UUID.randomUUID().toString(), "Parent"),
            candidates = listOf(candidate)
        )
        val session = SharedRunSession.create(manifest)
            .rate(candidate.id, 5f)

        compose.setContent {
            MaterialTheme {
                SharedRunTopNamesContent(
                    session = session,
                    judgmentMode = ReviewJudgmentMode.REACTIONS,
                    onBack = {},
                    onCopy = {},
                    onSpeak = {},
                    onSearchWiktionary = {}
                )
            }
        }

        compose.onNodeWithText("Avery").assertIsDisplayed()
    }
}
