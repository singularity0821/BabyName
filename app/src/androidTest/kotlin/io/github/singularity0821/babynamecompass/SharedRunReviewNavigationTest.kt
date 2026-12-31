/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class SharedRunReviewNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun topNamesEntryShowsLocalRatingsForFullyRatedRun() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val previousJudgmentMode = MainActivity.settings.judgmentMode
        val previousNextOnRating = MainActivity.settings.nextOnRating
        val previousViewMode = ReviewModePreference.get(context)
        val candidate = SharedRunCandidate(UUID.randomUUID().toString(), "Avery", emptyList())
        val manifest = SharedRunManifest(
            id = UUID.randomUUID().toString(),
            title = "Shared run",
            createdAtMillis = 1L,
            owner = SharedRunParticipant(UUID.randomUUID().toString(), "Parent"),
            candidates = listOf(candidate)
        )
        val locallyRated = SharedRunSession.create(manifest)
            .rate(candidate.id, 5f)
            .markFinished()
        val partner = SharedRunParticipant(UUID.randomUUID().toString(), "Partner")
        val session = locallyRated.copy(
            participantStates = locallyRated.participantStates + (
                partner.id to SharedRunParticipantState(
                    participant = partner,
                    revision = 2,
                    finished = true,
                    ratings = mapOf(
                        candidate.id to SharedRunRating(7f, Reaction.LOVE, revision = 1)
                    )
                )
                )
        )

        MainActivity.settings.judgmentMode = ReviewJudgmentMode.STARS
        MainActivity.settings.nextOnRating = false
        ReviewModePreference.set(context, NameReviewMode.FLIP)
        try {
            compose.setContent {
                MaterialTheme {
                    SharedRunActivityContent(
                        loading = false,
                        sessions = listOf(session),
                        session = session,
                        startInReview = false,
                        startInTopNames = true,
                        invite = null,
                        listening = false,
                        syncCompleted = false,
                        working = false,
                        pendingInvitation = null,
                        message = null,
                        judgmentMode = ReviewJudgmentMode.STARS,
                        onOpenSession = {},
                        onCreateShortlist = {},
                        onDeleteSession = {},
                        onScanQr = {},
                        onReadNfc = {},
                        onStartPairing = {},
                        onSyncAgain = {},
                        onJoinInvitation = {},
                        onDismissInvitation = {},
                        onRate = { _, _, _ -> true },
                        onFinishRatings = { true },
                        onEditRatings = { true },
                        onSpeak = {},
                        onCopyTopNames = {},
                        onSearchWiktionary = {},
                        onDismissMessage = {},
                        onClose = {}
                    )
                }
            }

            compose.onNodeWithText(context.getString(R.string.top_title)).assertIsDisplayed()
            compose.onNodeWithText("Avery").assertIsDisplayed()
        } finally {
            MainActivity.settings.judgmentMode = previousJudgmentMode
            MainActivity.settings.nextOnRating = previousNextOnRating
            ReviewModePreference.set(context, previousViewMode)
        }
    }

    @Test
    fun topNamesMenuShowsTheLocalParticipantRatings() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val previousJudgmentMode = MainActivity.settings.judgmentMode
        val previousNextOnRating = MainActivity.settings.nextOnRating
        val previousViewMode = ReviewModePreference.get(context)
        val candidate = SharedRunCandidate(UUID.randomUUID().toString(), "Avery", emptyList())
        val manifest = SharedRunManifest(
            id = UUID.randomUUID().toString(),
            title = "Shared run",
            createdAtMillis = 1L,
            owner = SharedRunParticipant(UUID.randomUUID().toString(), "Parent"),
            candidates = listOf(candidate)
        )
        val locallyRated = SharedRunSession.create(manifest)
            .rate(candidate.id, 5f)
            .markFinished()
        val partner = SharedRunParticipant(UUID.randomUUID().toString(), "Partner")
        val session = locallyRated.copy(
            participantStates = locallyRated.participantStates + (
                partner.id to SharedRunParticipantState(
                    participant = partner,
                    revision = 2,
                    finished = true,
                    ratings = mapOf(
                        candidate.id to SharedRunRating(7f, Reaction.LOVE, revision = 1)
                    )
                )
                )
        )

        MainActivity.settings.judgmentMode = ReviewJudgmentMode.STARS
        MainActivity.settings.nextOnRating = false
        ReviewModePreference.set(context, NameReviewMode.FLIP)
        try {
            compose.setContent {
                MaterialTheme {
                    SharedRunActivityContent(
                        loading = false,
                        sessions = listOf(session),
                        session = session,
                        startInReview = true,
                        invite = null,
                        listening = false,
                        syncCompleted = false,
                        working = false,
                        pendingInvitation = null,
                        message = null,
                        judgmentMode = ReviewJudgmentMode.STARS,
                        onOpenSession = {},
                        onCreateShortlist = {},
                        onDeleteSession = {},
                        onScanQr = {},
                        onReadNfc = {},
                        onStartPairing = {},
                        onSyncAgain = {},
                        onJoinInvitation = {},
                        onDismissInvitation = {},
                        onRate = { _, _, _ -> true },
                        onFinishRatings = { true },
                        onEditRatings = { true },
                        onSpeak = {},
                        onCopyTopNames = {},
                        onSearchWiktionary = {},
                        onDismissMessage = {},
                        onClose = {}
                    )
                }
            }

            compose.onNodeWithContentDescription(context.getString(R.string.review_more_actions))
                .performClick()
            compose.onNodeWithText(context.getString(R.string.saved_runs_top_names))
                .performClick()

            compose.onNodeWithText(context.getString(R.string.top_title)).assertIsDisplayed()
            compose.onNodeWithText("Avery").assertIsDisplayed()
        } finally {
            MainActivity.settings.judgmentMode = previousJudgmentMode
            MainActivity.settings.nextOnRating = previousNextOnRating
            ReviewModePreference.set(context, previousViewMode)
        }
    }

    @Test
    fun listReviewScrollsToNextNameAfterRating() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val previousJudgmentMode = MainActivity.settings.judgmentMode
        val previousNextOnRating = MainActivity.settings.nextOnRating
        val previousViewMode = ReviewModePreference.get(context)
        val participants = SharedRunParticipant(UUID.randomUUID().toString(), "Parent")
        val manifest = SharedRunManifest(
            id = UUID.randomUUID().toString(),
            title = "Shared run",
            createdAtMillis = 1L,
            owner = participants,
            candidates = listOf("Avery", "Bea").map { name ->
                SharedRunCandidate(UUID.randomUUID().toString(), name, emptyList())
            }
        )
        var session by mutableStateOf(SharedRunSession.create(manifest))

        MainActivity.settings.judgmentMode = ReviewJudgmentMode.STARS
        MainActivity.settings.nextOnRating = true
        ReviewModePreference.set(context, NameReviewMode.SCROLL)
        try {
            compose.setContent {
                MaterialTheme {
                    Box(Modifier.height(480.dp)) {
                        SharedRunReviewContent(
                            session = session,
                            working = false,
                            onRate = { candidateId, value, reaction ->
                                session = session.rate(candidateId, value, reaction)
                                true
                            },
                            onFinishRatings = { true },
                            onBack = {},
                            onSpeak = {},
                            onShowTopNames = {},
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            val currentIndex = manifest.candidates.indices.first { index ->
                compose.onAllNodesWithText(manifest.candidates[index].name)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            val nextIndex = 1 - currentIndex
            val currentName = manifest.candidates[currentIndex].name
            val nextName = manifest.candidates[nextIndex].name

            compose.onNodeWithContentDescription(
                context.getString(R.string.review_rating_accessibility, currentName)
            ).performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
                assertTrue(setProgress(4f))
            }
            compose.waitForIdle()

            compose.onNodeWithText(nextName).assertIsDisplayed()
        } finally {
            MainActivity.settings.judgmentMode = previousJudgmentMode
            MainActivity.settings.nextOnRating = previousNextOnRating
            ReviewModePreference.set(context, previousViewMode)
        }
    }
}
