/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.regex.Pattern
import java.util.UUID

class SavedRunsScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun homeAppBarShowsAppIconAndScreenTitle() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        showScreen(emptyList(), onNewRun = {})

        compose.onNodeWithTag("homeAppIcon").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.app_name)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.saved_runs_title))
            .assertIsDisplayed()
    }

    @Test
    fun emptyStateExplainsHowToStartAndUsesItsOwnAction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var started = false
        showScreen(emptyList(), onNewRun = { started = true })

        compose.onNodeWithText(context.getString(R.string.saved_runs_empty)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.saved_runs_empty_description)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.saved_runs_new_run)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.shared_run_compare)).assertIsDisplayed()
        compose.onNodeWithTag("homeActionNewRun").assertDoesNotExist()
        compose.onNodeWithTag("homeActionSharedRuns").assertDoesNotExist()

        compose.onNodeWithTag("emptyActionNewRun").performClick()
        compose.runOnIdle { assertTrue(started) }
    }

    @Test
    fun existingShortlistKeepsHomeActionsOutsideTheOverflowMenu() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val project = BabyNameProject().apply { title = "Sample shortlist" }
        showScreen(listOf(project), onNewRun = {})

        compose.onNodeWithContentDescription(context.getString(R.string.saved_runs_new_run))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.saved_runs_empty_description)).assertDoesNotExist()
        compose.onNodeWithTag("emptyActionNewRun").assertDoesNotExist()
        compose.onNodeWithTag("emptyActionSharedRuns").assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.saved_runs_app_menu)).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.saved_runs_new_run))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.shared_runs_title)).assertDoesNotExist()
    }

    @Test
    fun homeToolbarPlacesActionsSideBySideAndOpensSharedRuns() {
        val project = BabyNameProject().apply { title = "Sample shortlist" }
        var openedSharedRuns = false
        showScreen(
            listOf(project),
            onNewRun = {},
            onSharedRuns = { openedSharedRuns = true }
        )

        val newRunAction = compose.onNodeWithTag("homeActionNewRun")
        val sharedRunsAction = compose.onNodeWithTag("homeActionSharedRuns")
        newRunAction.assertIsDisplayed()
        sharedRunsAction.assertIsDisplayed()
        val newRunBounds = newRunAction.getUnclippedBoundsInRoot()
        val sharedRunsBounds = sharedRunsAction.getUnclippedBoundsInRoot()
        assertTrue(
            "The shared-run action should sit beside the new-run action",
            sharedRunsBounds.left.value >= newRunBounds.right.value
        )
        assertTrue(
            "The actions should share a horizontal toolbar",
            sharedRunsBounds.top.value < newRunBounds.bottom.value &&
                newRunBounds.top.value < sharedRunsBounds.bottom.value
        )

        sharedRunsAction.performClick()
        compose.runOnIdle { assertTrue(openedSharedRuns) }
    }

    @Test
    fun shortlistSharedRunActionFollowsExploreNamesAndUsesThatShortlist() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val project = BabyNameProject().apply { title = "Sample shortlist" }
        var comparedProject: BabyNameProject? = null
        showScreen(
            listOf(project),
            onNewRun = {},
            onCompareTogether = { comparedProject = it }
        )

        val exploreNames = compose.onNodeWithTag("savedRunReview-${project.iD}")
        val findTogether = compose.onNodeWithTag("savedRunCompare-${project.iD}")
        exploreNames.assertIsDisplayed()
        findTogether.assertIsDisplayed()
        exploreNames.assert(hasContentDescription(context.getString(R.string.saved_runs_review_names)))
        findTogether.assert(hasContentDescription(context.getString(R.string.shared_run_compare)))
        val reviewBounds = exploreNames.getUnclippedBoundsInRoot()
        val togetherBounds = findTogether.getUnclippedBoundsInRoot()
        assertTrue(
            "Find a name together should sit beside Review names",
            togetherBounds.left.value >= reviewBounds.right.value
        )

        findTogether.performClick()
        compose.runOnIdle { assertTrue(comparedProject === project) }
    }

    @Test
    fun emptyStateKeepsSharedRunsAvailableWithoutShortlists() {
        var openedSharedRuns = false
        showScreen(
            emptyList(),
            onNewRun = {},
            onSharedRuns = { openedSharedRuns = true }
        )

        compose.onNodeWithTag("emptyActionSharedRuns")
            .assertIsDisplayed()
            .performClick()
        compose.runOnIdle { assertTrue(openedSharedRuns) }
    }

    @Test
    fun sharedShortlistsJoinTheListAndOfferReviewAndSyncActions() {
        val session = SharedRunSession.create(
            SharedRunManifest(
                id = UUID.randomUUID().toString(),
                title = "Shared shortlist",
                createdAtMillis = 1L,
                owner = SharedRunParticipant(UUID.randomUUID().toString(), "Parent 1"),
                candidates = listOf(
                    SharedRunCandidate(UUID.randomUUID().toString(), "Alex", emptyList())
                )
            )
        )
        var reviewedSession: SharedRunSession? = null
        var openedSession: SharedRunSession? = null
        showScreen(
            projects = emptyList(),
            onNewRun = {},
            sharedRuns = listOf(session),
            onReviewSharedRun = { reviewedSession = it },
            onOpenSharedRun = { openedSession = it }
        )

        compose.onNodeWithTag("sharedRunCard-${session.id}").assertIsDisplayed()
        compose.onNodeWithTag("sharedRunBadge-${session.id}").assertIsDisplayed()
        val reviewAction = compose.onNodeWithTag("sharedRunReview-${session.id}")
        val syncAction = compose.onNodeWithTag("sharedRunSync-${session.id}")
        val reviewBounds = reviewAction.getUnclippedBoundsInRoot()
        val syncBounds = syncAction.getUnclippedBoundsInRoot()
        assertTrue(
            "Shared run actions should sit side by side",
            syncBounds.left.value >= reviewBounds.right.value
        )
        reviewAction
            .assertIsDisplayed()
            .performClick()
        compose.runOnIdle { assertEquals(session.id, reviewedSession?.id) }
        syncAction
            .assertIsDisplayed()
            .performClick()
        compose.runOnIdle { assertEquals(session.id, openedSession?.id) }
    }

    @Test
    fun sourceShortlistAppearsOnlyOnceAndHomeBodyIsScrollable() {
        val source = BabyNameProject().apply { title = "Shared shortlist" }
        val local = BabyNameProject().apply { title = "Local shortlist" }
        val session = SharedRunSession.create(
            SharedRunManifest(
                id = UUID.randomUUID().toString(),
                title = "Shared shortlist",
                createdAtMillis = 1L,
                owner = SharedRunParticipant(UUID.randomUUID().toString(), "Parent 1"),
                candidates = listOf(
                    SharedRunCandidate(UUID.randomUUID().toString(), "Alex", emptyList())
                )
            )
        ).copy(sourceProjectId = source.iD)
        val duplicate = session.copy(
            manifest = session.manifest.copy(id = UUID.randomUUID().toString())
        )

        showScreen(
            projects = listOf(source, local),
            onNewRun = {},
            sharedRuns = listOf(session, duplicate)
        )

        compose.onNodeWithTag("savedRunCard-${source.iD}").assertIsDisplayed()
        compose.onNodeWithTag("savedRunSharedBadge-${source.iD}").assertIsDisplayed()
        compose.onNodeWithTag("sharedRunCard-${duplicate.id}").assertDoesNotExist()
        assertEquals(
            1,
            compose.onAllNodesWithText("Shared shortlist").fetchSemanticsNodes().size
        )
        compose.onNodeWithTag("savedRunSync-${source.iD}").assertIsDisplayed()
        compose.onNodeWithTag("savedRunCard-${local.iD}").assertIsDisplayed()
        compose.onNodeWithTag("homeContent").assert(hasScrollAction())
    }

    @Test
    fun typeFilterSeparatesPersonalAndSharedRunsAndCombinesWithStatusFilter() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val personal = BabyNameProject().apply {
            title = "Personal shortlist"
            nexts = listOf(1)
            scores[1] = 4f
        }
        val linkedProject = BabyNameProject().apply { title = "Linked shortlist" }
        val linkedSession = testSharedSession("Linked shortlist").copy(
            sourceProjectId = linkedProject.iD
        )
        val sharedOnly = testSharedSession("Shared-only shortlist")

        showScreen(
            projects = listOf(personal, linkedProject),
            onNewRun = {},
            sharedRuns = listOf(linkedSession, sharedOnly)
        )

        compose.onNodeWithTag("homeRunTypeFilter").performClick()
        compose.onNodeWithTag("homeRunTypeOption-SHARED").performClick()
        compose.onNodeWithTag("savedRunCard-${personal.iD}").assertDoesNotExist()
        compose.onNodeWithTag("savedRunCard-${linkedProject.iD}").assertIsDisplayed()
        compose.onNodeWithTag("sharedRunCard-${sharedOnly.id}").assertIsDisplayed()

        compose.onNodeWithTag("savedRunFilter-RATED").performClick()
        compose.onNodeWithTag("savedRunCard-${linkedProject.iD}").assertDoesNotExist()
        compose.onNodeWithTag("sharedRunCard-${sharedOnly.id}").assertDoesNotExist()

        compose.onNodeWithTag("homeRunTypeFilter").performClick()
        compose.onNodeWithTag("homeRunTypeOption-PERSONAL").performClick()
        compose.onNodeWithTag("savedRunCard-${personal.iD}").assertIsDisplayed()
        compose.onNodeWithTag("savedRunCard-${linkedProject.iD}").assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.saved_runs_no_match)).assertDoesNotExist()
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

        compose.onNodeWithContentDescription(context.getString(R.string.saved_runs_search))
            .assertIsDisplayed()
        compose.onNodeWithTag("savedRunSearchResult-${matching.iD}").assertIsDisplayed()
        compose.onNodeWithTag("homeContent")
            .performScrollToNode(hasTestTag("savedRunCard-${matching.iD}"))
        compose.onNodeWithTag("savedRunCard-${matching.iD}").assertIsDisplayed()
        compose.onNodeWithTag("savedRunCard-${other.iD}").assertDoesNotExist()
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
    fun sharedSavedRunTopNamesActionPassesItsSession() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val project = BabyNameProject().apply { title = "Linked shortlist" }
        val session = testSharedSession("Linked shortlist").copy(sourceProjectId = project.iD)
        var selectedSession: SharedRunSession? = null
        showScreen(
            projects = listOf(project),
            onNewRun = {},
            sharedRuns = listOf(session),
            onShowTopNames = { _, sharedSession -> selectedSession = sharedSession }
        )

        compose.onNodeWithContentDescription(
            context.getString(R.string.saved_runs_run_menu, "Linked shortlist")
        ).performClick()
        compose.onNodeWithText(context.getString(R.string.saved_runs_top_names)).performClick()

        compose.runOnIdle {
            assertEquals(session.id, selectedSession?.id)
        }
    }

    @Test
    fun loadingStateShowsAccessibleSpinnerInsteadOfLoadingText() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        showScreen(emptyList(), onNewRun = {}, projectsLoaded = false)

        compose.onNodeWithContentDescription(context.getString(R.string.loading)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.loading)).assertDoesNotExist()
        compose.onNodeWithTag("homeActionNewRun").assertDoesNotExist()
        compose.onNodeWithTag("emptyActionNewRun").assertDoesNotExist()
        compose.onNodeWithTag("emptyActionSharedRuns").assertDoesNotExist()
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
    fun ratingPercentageIsRightAlignedAboveProgressBar() {
        val project = BabyNameProject().apply {
            title = "Progress shortlist"
            nexts = listOf(1, 2, 3)
        }
        showScreen(listOf(project), onNewRun = {})

        val nameCountBounds = compose.onNodeWithTag("savedRunNameCount-${project.iD}")
            .getUnclippedBoundsInRoot()
        val progressBounds = compose.onNodeWithTag("savedRunProgress-${project.iD}")
            .getUnclippedBoundsInRoot()
        val progressBarBounds = compose.onNodeWithTag("savedRunProgressBar-${project.iD}")
            .getUnclippedBoundsInRoot()

        assertTrue("The progress label should follow the name count", nameCountBounds.right < progressBounds.left)
        assertTrue(
            "The progress label should sit above the progress bar: $progressBounds vs $progressBarBounds",
            progressBounds.bottom < progressBarBounds.top
        )
        assertEquals(progressBarBounds.right.value, progressBounds.right.value, 1f)
    }

    @Test
    fun criteriaDisclosureExpandsToFormattedDetails() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val selectedOrigins = listOf(
            "Austria",
            "Belarus",
            "Belgium",
            "Bosnia and Herzegovina",
            "Bulgaria",
            "Croatia",
            "Czech Republic",
            "Denmark",
            "Estonia",
            "Finland",
            "France",
            "Germany",
            "Great Britain",
            "Greece",
            "Hungary",
            "Iceland",
            "Ireland",
            "Italy",
            "Kosovo",
            "Latvia",
            "Lithuania",
            "Luxembourg"
        )
        val originSummary = selectedOrigins
            .map { Origins.getLocaleOriginName(context, it) }
            .sorted()
            .joinToString(" ${context.getString(R.string.separator_or)} ")
        val project = BabyNameProject().apply {
            title = "Custom shortlist"
            pattern = Pattern.compile("A".repeat(160))
            originsSelection.addAll(selectedOrigins)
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
        compose.onNodeWithText(originSummary, useUnmergedTree = true).assertIsDisplayed()
        val firstCriteriaItemBounds = compose.onNodeWithTag(
            "savedRunCriteriaItem-${project.iD}-0",
            useUnmergedTree = true
        ).getUnclippedBoundsInRoot()
        val criteriaBounds = criteria.getUnclippedBoundsInRoot()
        val originItemBounds = compose.onNodeWithTag(
            "savedRunCriteriaItem-${project.iD}-1",
            useUnmergedTree = true
        ).getUnclippedBoundsInRoot()
        val originTextBounds = compose.onNodeWithTag(
            "savedRunCriteriaItemText-${project.iD}-1",
            useUnmergedTree = true
        ).getUnclippedBoundsInRoot()
        val toggleTextBounds = compose.onNodeWithTag(
            "savedRunCriteriaToggleText-${project.iD}",
            useUnmergedTree = true
        ).getUnclippedBoundsInRoot()
        val firstCriteriaTextBounds = compose.onNodeWithTag(
            "savedRunCriteriaItemText-${project.iD}-0",
            useUnmergedTree = true
        ).getUnclippedBoundsInRoot()
        val titleBounds = compose.onNodeWithTag(
            "savedRunTitle-${project.iD}",
            useUnmergedTree = true
        ).getUnclippedBoundsInRoot()
        assertEquals(
            "The criteria block should sit 4dp left of the run title",
            titleBounds.left.value - 4f,
            criteriaBounds.left.value,
            1f
        )
        assertEquals(
            "Criteria text should align with the run title",
            titleBounds.left.value,
            toggleTextBounds.left.value,
            1f
        )
        assertEquals(
            "The expander and criteria text should share a left edge",
            firstCriteriaTextBounds.left.value,
            toggleTextBounds.left.value,
            1f
        )
        assertTrue(
            "Long criteria text should retain a readable inset",
            originTextBounds.left.value - originItemBounds.left.value in 3f..5f &&
                originItemBounds.right.value - originTextBounds.right.value in 3f..5f
        )
        assertTrue(
            "Long criteria should wrap on its own row at the available card width",
            originItemBounds.top > firstCriteriaItemBounds.bottom
        )
        assertEquals(
            "Long criteria should fill the available content width",
            (criteriaBounds.right - criteriaBounds.left).value,
            (originItemBounds.right - originItemBounds.left).value,
            1f
        )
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
    fun criteriaDisclosureAppearsForShortCriteriaButNotWhenCriteriaIsEmpty() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val blankCriteria = BabyNameProject()
        val shortCriteria = BabyNameProject().apply {
            title = "Custom shortlist"
            pattern = Pattern.compile("A")
        }
        showScreen(listOf(shortCriteria, blankCriteria), onNewRun = {})

        compose.onNodeWithText(context.getString(R.string.saved_runs_expand_criteria)).assertIsDisplayed()
        compose.onNodeWithTag("savedRunCriteria-${shortCriteria.iD}").assertIsDisplayed()
        compose.onNodeWithTag("savedRunCriteria-${blankCriteria.iD}").assertDoesNotExist()
    }

    private fun testSharedSession(title: String): SharedRunSession =
        SharedRunSession.create(
            SharedRunManifest(
                id = UUID.randomUUID().toString(),
                title = title,
                createdAtMillis = 1L,
                owner = SharedRunParticipant(UUID.randomUUID().toString(), "Parent 1"),
                candidates = listOf(
                    SharedRunCandidate(UUID.randomUUID().toString(), "Alex", emptyList())
                )
            )
        )

    private fun showScreen(
        projects: List<BabyNameProject>,
        onNewRun: () -> Unit,
        projectsLoaded: Boolean = true,
        onBackup: () -> Unit = {},
        onSharedRuns: () -> Unit = {},
        sharedRuns: List<SharedRunSession> = emptyList(),
        onShowTopNames: (BabyNameProject, SharedRunSession?) -> Unit = { _, _ -> },
        onReviewSharedRun: (SharedRunSession) -> Unit = {},
        onOpenSharedRun: (SharedRunSession) -> Unit = {},
        onCompareTogether: (BabyNameProject) -> Unit = {}
    ) {
        compose.setContent {
            SavedRunsScreen(
                projects = projects,
                projectRevision = 0,
                projectsLoaded = projectsLoaded,
                sharedRuns = sharedRuns,
                onReviewNames = { _ -> },
                onEditFilters = {},
                onClone = {},
                onResetScores = {},
                onDelete = {},
                onShowTopNames = onShowTopNames,
                onNewRun = onNewRun,
                onCompareTogether = onCompareTogether,
                onReviewSharedRun = onReviewSharedRun,
                onSharedRuns = onSharedRuns,
                onOpenSharedRun = onOpenSharedRun,
                onSettings = {},
                onBackup = onBackup,
                onAbout = {}
            )
        }

    }
}
