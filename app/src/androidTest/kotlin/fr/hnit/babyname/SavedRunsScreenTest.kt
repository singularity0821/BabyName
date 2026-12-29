/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package fr.hnit.babyname

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.regex.Pattern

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
    fun appMenuOffersBackupRestoreInsteadOfDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var openedBackup = false
        showScreen(emptyList(), onNewRun = {}, onBackup = { openedBackup = true })

        compose.onNodeWithContentDescription(context.getString(R.string.saved_runs_app_menu))
            .performClick()
        compose.onNodeWithText(context.getString(R.string.menu_database)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.menu_backup_restore))
            .assertIsDisplayed()
            .performClick()
        compose.runOnIdle { assertTrue(openedBackup) }
    }

    @Test
    fun segmentedFiltersSeparateUnfinishedAndFullyRatedShortlists() {
        val unfinished = BabyNameProject().apply {
            title = "Still exploring"
            nexts = listOf(1, 2)
            scores[1] = 7f
        }
        val rated = BabyNameProject().apply {
            title = "Fully rated"
            nexts = listOf(3)
            scores[3] = 4f
        }
        showScreen(listOf(unfinished, rated), onNewRun = {})

        compose.onNodeWithTag("savedRunFilter-RATED").performClick()
        compose.onNodeWithTag("savedRunCard-${rated.iD}").assertIsDisplayed()
        compose.onNodeWithTag("savedRunCard-${unfinished.iD}").assertDoesNotExist()

        compose.onNodeWithTag("savedRunFilter-IN_PROGRESS").performClick()
        compose.onNodeWithTag("savedRunCard-${unfinished.iD}").assertIsDisplayed()
        compose.onNodeWithTag("savedRunCard-${rated.iD}").assertDoesNotExist()

        compose.onNodeWithTag("savedRunFilter-ALL").performClick()
        compose.onNodeWithTag("savedRunCard-${unfinished.iD}").assertIsDisplayed()
        compose.onNodeWithTag("savedRunCard-${rated.iD}").assertIsDisplayed()
    }

    @Test
    fun materialSearchFiltersShortlistsAndShowsMatchingResults() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val matching = BabyNameProject().apply { title = "Alpha shortlist" }
        val other = BabyNameProject().apply { title = "Beta shortlist" }
        showScreen(listOf(matching, other), onNewRun = {})

        compose.onNode(hasSetTextAction()).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("alpha")

        compose.onNodeWithTag("savedRunCard-${matching.iD}").assertIsDisplayed()
        compose.onNodeWithTag("savedRunSearchResult-${matching.iD}").assertIsDisplayed()
        compose.onNodeWithTag("savedRunCard-${other.iD}").assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.saved_runs_search))
            .assertIsDisplayed()
    }

    @Test
    fun shortlistMenuNamesActionsAndSeparatesDestructiveChoices() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val project = BabyNameProject().apply { title = "Menu shortlist" }
        showScreen(listOf(project), onNewRun = {})

        compose.onNodeWithContentDescription(
            context.getString(R.string.saved_runs_run_menu, "Menu shortlist")
        ).performClick()

        compose.onNodeWithText(context.getString(R.string.saved_runs_edit_filters)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.saved_runs_clone)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.saved_runs_reset_scores)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.saved_runs_delete)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.saved_runs_top_names)).assertIsDisplayed()
        compose.onNodeWithTag("savedRunTopNamesDivider").assertIsDisplayed()
        compose.onNodeWithTag("savedRunDangerousActionsDivider").assertIsDisplayed()
    }

    @Test
    fun loadingStateShowsAccessibleSpinnerInsteadOfLoadingText() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        showScreen(emptyList(), onNewRun = {}, projectsLoaded = false)

        compose.onNodeWithContentDescription(context.getString(R.string.loading)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.loading)).assertDoesNotExist()
    }

    @Test
    fun longCardTitleUsesTheSameSingleLineHeightAsShortTitle() {
        val shortTitle = BabyNameProject().apply {
            title = "Short"
        }
        val longTitle = BabyNameProject().apply {
            title = "A".repeat(200)
        }
        showScreen(listOf(shortTitle, longTitle), onNewRun = {})

        val shortTitleBounds = compose
            .onNodeWithTag("savedRunTitle-${shortTitle.iD}")
            .getUnclippedBoundsInRoot()
        val longTitleBounds = compose
            .onNodeWithTag("savedRunTitle-${longTitle.iD}")
            .getUnclippedBoundsInRoot()

        assertEquals(
            shortTitleBounds.bottom.value - shortTitleBounds.top.value,
            longTitleBounds.bottom.value - longTitleBounds.top.value,
            0.1f
        )
    }

    @Test
    fun criteriaStartsOnOneLineAndExpandsToTheFullText() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val project = BabyNameProject().apply {
            title = "Custom shortlist"
            pattern = Pattern.compile("A".repeat(160))
        }
        showScreen(listOf(project), onNewRun = {})

        val criteria = compose.onNodeWithTag("savedRunCriteria-${project.iD}")
        val collapsedBounds = criteria.getUnclippedBoundsInRoot()
        val collapsedHeight = collapsedBounds.bottom.value - collapsedBounds.top.value
        val expandLabel = context.getString(R.string.saved_runs_expand_criteria)
        val collapseLabel = context.getString(R.string.saved_runs_collapse_criteria)
        compose.onNodeWithText(expandLabel).assertIsDisplayed()

        compose.onNodeWithText(expandLabel).performClick()
        compose.onNodeWithText(collapseLabel).assertIsDisplayed()
        val expandedBounds = criteria.getUnclippedBoundsInRoot()
        val expandedHeight = expandedBounds.bottom.value - expandedBounds.top.value
        assertTrue("Expanded criteria should show more than the collapsed line", expandedHeight > collapsedHeight)

        compose.onNodeWithText(collapseLabel).performClick()
        compose.onNodeWithText(expandLabel).assertIsDisplayed()
        val collapsedAgainBounds = criteria.getUnclippedBoundsInRoot()
        assertEquals(
            collapsedHeight,
            collapsedAgainBounds.bottom.value - collapsedAgainBounds.top.value,
            0.1f
        )
    }

    @Test
    fun collapsedCriteriaAreaKeepsCardsTheSameHeightWhenCriteriaIsBlank() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val generatedTitle = BabyNameProject.buildRunTitle(
            context,
            BabyNameProject.GenderSelection.ALL,
            emptyList(),
            BabyNameProject.OriginsLogic.OR,
            ".*"
        )
        val blankCriteria = BabyNameProject()
        val longCriteria = BabyNameProject().apply {
            title = generatedTitle
            pattern = Pattern.compile("B".repeat(160))
        }
        showScreen(listOf(longCriteria, blankCriteria), onNewRun = {})

        compose.onNodeWithText(context.getString(R.string.saved_runs_expand_criteria)).assertIsDisplayed()
        val longCardHeight = compose
            .onNodeWithTag("savedRunCard-${longCriteria.iD}")
            .getUnclippedBoundsInRoot()
            .let { it.bottom.value - it.top.value }
        val blankCardHeight = compose
            .onNodeWithTag("savedRunCard-${blankCriteria.iD}")
            .getUnclippedBoundsInRoot()
            .let { it.bottom.value - it.top.value }

        assertEquals(longCardHeight, blankCardHeight, 0.1f)
    }

    private fun showScreen(
        projects: List<BabyNameProject>,
        onNewRun: () -> Unit,
        projectsLoaded: Boolean = true,
        onBackup: () -> Unit = {}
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
                onBackup = onBackup,
                onAbout = {}
            )
        }
    }
}
