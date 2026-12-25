/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package fr.hnit.babyname

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SavedRunsScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun emptyStateExplainsHowToStartAndUsesItsOwnAction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var started = false
        showScreen(emptyList(), onNewRun = { started = true })

        compose.onNodeWithText(context.getString(R.string.saved_runs_empty)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.saved_runs_empty_description)).assertIsDisplayed()
        val action = context.getString(R.string.saved_runs_new_run)
        compose.onNodeWithText(action).assertIsDisplayed()
        assertEquals(1, compose.onAllNodesWithText(action).fetchSemanticsNodes().size)

        compose.onNodeWithText(action).performClick()
        compose.runOnIdle { assertTrue(started) }
    }

    @Test
    fun existingShortlistKeepsBottomActionWithoutDuplicateMenuAction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val project = BabyNameProject().apply { title = "Sample shortlist" }
        showScreen(listOf(project), onNewRun = {})

        compose.onNodeWithText(context.getString(R.string.saved_runs_new_run)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.saved_runs_empty_description)).assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.saved_runs_app_menu)).performClick()
        assertEquals(
            1,
            compose.onAllNodesWithText(context.getString(R.string.saved_runs_new_run))
                .fetchSemanticsNodes().size
        )
    }

    @Test
    fun loadingStateShowsAccessibleSpinnerInsteadOfLoadingText() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        showScreen(emptyList(), onNewRun = {}, projectsLoaded = false)

        compose.onNodeWithContentDescription(context.getString(R.string.loading)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.loading)).assertDoesNotExist()
    }

    private fun showScreen(
        projects: List<BabyNameProject>,
        onNewRun: () -> Unit,
        projectsLoaded: Boolean = true
    ) {
        compose.setContent {
            SavedRunsScreen(
                projects = projects,
                projectRevision = 0,
                projectsLoaded = projectsLoaded,
                onReviewNames = { _ -> },
                onEditFilters = {},
                onClone = {},
                onResetScores = {},
                onDelete = {},
                onShowTopNames = {},
                onNewRun = onNewRun,
                onSettings = {},
                onDatabase = {},
                onAbout = {}
            )
        }
    }
}
