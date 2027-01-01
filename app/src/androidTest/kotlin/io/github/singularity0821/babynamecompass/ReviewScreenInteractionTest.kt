/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReviewScreenInteractionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun reviewViewSelectorSwitchesModeAndTracksTheVisibleName() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val activeNameId = mutableStateOf<Int?>(null)
        var selectedMode = NameReviewMode.SCROLL
        compose.setContent {
            MaterialTheme {
                ListReviewScreen(
                    title = "Review",
                    filters = ReviewFilters(),
                    origins = emptyList(),
                    matchCount = 1,
                    total = 1,
                    sortRevision = 0,
                    items = listOf(7),
                    itemForId = { ReviewListItem(it, "Alex", "", 0f, emptyList()) },
                    judgmentMode = ReviewJudgmentMode.STARS,
                    candidates = emptyList(),
                    scrollTarget = null,
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onFiltersChange = {},
                    onRatingChange = { _, _ -> },
                    onReactionChange = { _, _ -> },
                    onSpeak = {},
                    onMenuAction = {},
                    viewMode = NameReviewMode.SCROLL,
                    onViewModeChange = { selectedMode = it },
                    onActiveNameChange = { activeNameId.value = it }
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.review_view_list)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.review_view_flip)).performClick()
        compose.runOnIdle {
            assertEquals(NameReviewMode.FLIP, selectedMode)
            assertEquals(7, activeNameId.value)
        }
    }

    @Test
    fun listShowsNamePositionAndShownVersusTotalSubtitle() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MaterialTheme {
                ListReviewScreen(
                    title = "Review",
                    filters = ReviewFilters(),
                    origins = emptyList(),
                    matchCount = 20,
                    total = 25,
                    ratedCount = 1,
                    sortRevision = 0,
                    items = (1..20).toList(),
                    itemForId = { ReviewListItem(it, "Name$it", "", 0f, emptyList()) },
                    judgmentMode = ReviewJudgmentMode.STARS,
                    candidates = emptyList(),
                    scrollTarget = 9 to 1,
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onFiltersChange = {},
                    onRatingChange = { _, _ -> },
                    onReactionChange = { _, _ -> },
                    onSpeak = {},
                    onMenuAction = {}
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.review_name_progress, 9, 20))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.review_visible_count, 20, 25))
            .assertIsDisplayed()
    }

    @Test
    fun fixedManifestReviewKeepsStandardViewSwitchAndShowsOneFinishAction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var finished = false
        val viewMode = mutableStateOf(NameReviewMode.SCROLL)
        compose.setContent {
            MaterialTheme {
                ListReviewScreen(
                    title = "Shared run",
                    filters = ReviewFilters(),
                    origins = emptyList(),
                    matchCount = 2,
                    total = 2,
                    ratedCount = 0,
                    sortRevision = 0,
                    items = listOf(1, 2),
                    itemForId = { ReviewListItem(it, "Name$it", "", 0f, emptyList()) },
                    judgmentMode = ReviewJudgmentMode.STARS,
                    candidates = listOf(1 to "Name1", 2 to "Name2"),
                    scrollTarget = null,
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onFiltersChange = {},
                    onRatingChange = { _, _ -> },
                    onReactionChange = { _, _ -> },
                    onSpeak = {},
                    onMenuAction = {},
                    viewMode = viewMode.value,
                    onViewModeChange = { viewMode.value = it },
                    menuActions = emptyList(),
                    allowAddingCandidates = false,
                    onFinish = { finished = true }
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.review_view_list)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.review_view_flip)).performClick()
        compose.runOnIdle { assertEquals(NameReviewMode.FLIP, viewMode.value) }
        compose.onNodeWithText(context.getString(R.string.review_view_list)).performClick()
        compose.onNodeWithText(context.getString(R.string.shared_run_finish)).assertIsDisplayed()
        assertEquals(
            1,
            compose.onAllNodesWithText(context.getString(R.string.shared_run_finish))
                .fetchSemanticsNodes().size
        )
        compose.onNodeWithContentDescription(
            context.getString(R.string.review_search_action)
        ).performClick()
        compose.onNodeWithTag("reviewSearchInput").assertIsDisplayed()
        compose.onNodeWithTag("reviewSearchInput").performTextInput("New name")
        compose.onNodeWithText(context.getString(R.string.review_add_name)).assertDoesNotExist()
        compose.onNodeWithTag("reviewSearchInput").performImeAction()
        compose.onNodeWithText(context.getString(R.string.shared_run_finish)).performClick()
        compose.runOnIdle { assertTrue(finished) }
    }

    @Test
    fun filterAndSortUseSeparateControls() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val filters = mutableStateOf(ReviewFilters(hideBelowRating = 4f))
        compose.setContent {
            MaterialTheme {
                ListReviewScreen(
                    title = "Review",
                    filters = filters.value,
                    origins = emptyList(),
                    matchCount = 1,
                    total = 1,
                    sortRevision = 0,
                    items = listOf(1),
                    itemForId = { ReviewListItem(it, "Alex", "", 0f, emptyList()) },
                    judgmentMode = ReviewJudgmentMode.REACTIONS,
                    candidates = emptyList(),
                    scrollTarget = null,
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onFiltersChange = { filters.value = it },
                    onRatingChange = { _, _ -> },
                    onReactionChange = { _, _ -> },
                    onSpeak = {},
                    onMenuAction = {}
                )
            }
        }

        compose.onNodeWithText(context.getString(
                R.string.review_sort_button,
                context.getString(R.string.review_sort_random)
        )).performClick()
        compose.onNodeWithText(context.getString(R.string.review_sort_name_ascending)).performClick()
        compose.onNodeWithText(context.getString(
                R.string.review_sort_button,
                context.getString(R.string.review_sort_name_ascending)
        )).assertIsDisplayed()

        compose.onNodeWithText(context.getString(R.string.review_filters_active)).performClick()
        compose.onNodeWithText(context.getString(R.string.review_filter_hide_below_title))
            .assertExists()
        compose.onNodeWithTag("reviewHideBelowCutoffButton")
            .performScrollTo()
            .performClick()
        compose.onNodeWithTag("reviewHideBelowCutoffOption-0.0").performClick()
        compose.runOnIdle { assertEquals(0f, filters.value.hideBelowRating) }
        compose.onNodeWithTag("reviewHideBelowCutoffButton")
            .assert(hasText(context.getString(
                R.string.review_filter_hide_below_current,
                context.getString(R.string.review_filter_hide_below_off)
            )))
        compose.onNodeWithTag("reviewHideBelowCutoffButton").performClick()
        compose.onNodeWithTag("reviewHideBelowCutoffOption-4.0").performClick()
        compose.runOnIdle { assertEquals(4f, filters.value.hideBelowRating) }
        assertTrue(
            compose.onAllNodesWithText(context.getString(R.string.ok))
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun reactionFiltersShowIndividuallyRemovableAppliedChips() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val filters = mutableStateOf(ReviewFilters(
            ratingLevels = setOf(1f, 4f),
            includeUnrated = true
        ))
        compose.setContent {
            MaterialTheme {
                ListReviewScreen(
                    title = "Review",
                    filters = filters.value,
                    origins = emptyList(),
                    matchCount = 1,
                    total = 1,
                    sortRevision = 0,
                    items = listOf(1),
                    itemForId = { ReviewListItem(it, "Alex", "", 0f, emptyList()) },
                    judgmentMode = ReviewJudgmentMode.REACTIONS,
                    candidates = emptyList(),
                    scrollTarget = null,
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onFiltersChange = { filters.value = it },
                    onRatingChange = { _, _ -> },
                    onReactionChange = { _, _ -> },
                    onSpeak = {},
                    onMenuAction = {}
                )
            }
        }

        compose.onNodeWithTag("reviewAppliedReactionFilter-PASS").assertIsDisplayed()
        compose.onNodeWithTag("reviewAppliedReactionFilter-MAYBE").assertIsDisplayed()
        compose.onNodeWithTag("reviewAppliedUnratedFilter").assertIsDisplayed()
        assertTrue(
            compose.onAllNodesWithText(context.getString(R.string.review_filter_ratings_active, 3))
                .fetchSemanticsNodes().isEmpty()
        )

        compose.onNodeWithTag("reviewAppliedUnratedFilter").performClick()
        compose.runOnIdle { assertEquals(false, filters.value.includeUnrated) }
        compose.onNodeWithTag("reviewAppliedReactionFilter-PASS").performClick()
        compose.runOnIdle { assertEquals(setOf(4f), filters.value.ratingLevels) }
        compose.onNodeWithTag("reviewAppliedReactionFilter-MAYBE").performClick()
        compose.runOnIdle {
            assertEquals(emptySet<Float>(), filters.value.ratingLevels)
            assertEquals(false, filters.value.includeUnrated)
        }
    }

    @Test
    fun unifiedSearchResetsWithFiltersButResetFiltersKeepsThePattern() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val filters = mutableStateOf(ReviewFilters(pattern = "Alex", hideBelowRating = 4f))
        compose.setContent {
            MaterialTheme {
                ListReviewScreen(
                    title = "Review",
                    filters = filters.value,
                    origins = emptyList(),
                    matchCount = 1,
                    total = 1,
                    sortRevision = 0,
                    items = listOf(1),
                    itemForId = { ReviewListItem(it, "Alex", "", 0f, emptyList()) },
                    judgmentMode = ReviewJudgmentMode.STARS,
                    candidates = emptyList(),
                    scrollTarget = null,
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onFiltersChange = { filters.value = it },
                    onRatingChange = { _, _ -> },
                    onReactionChange = { _, _ -> },
                    onSpeak = {},
                    onMenuAction = {}
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.review_filters_active)).performClick()
        compose.onNodeWithText(context.getString(R.string.review_clear_filters)).performClick()
        compose.runOnIdle {
            assertEquals("Alex", filters.value.pattern)
            assertEquals(0f, filters.value.hideBelowRating)
        }
        androidx.test.espresso.Espresso.pressBack()
        compose.waitForIdle()

        compose.onNodeWithTag("reviewSearchAction").performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.review_search_clear)).performClick()
        compose.runOnIdle { assertEquals("", filters.value.pattern) }
    }

    @Test
    fun unifiedSearchQueryDrivesMatchingAndShowsNameSuggestions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val filters = mutableStateOf(ReviewFilters())
        compose.setContent {
            MaterialTheme {
                ListReviewScreen(
                    title = "Review",
                    filters = filters.value,
                    origins = emptyList(),
                    matchCount = 1,
                    total = 1,
                    sortRevision = 0,
                    items = listOf(1),
                    itemForId = { ReviewListItem(it, "Alex", "", 0f, emptyList()) },
                    judgmentMode = ReviewJudgmentMode.STARS,
                    candidates = listOf(1 to "Alex"),
                    scrollTarget = null,
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onFiltersChange = { filters.value = it },
                    onRatingChange = { _, _ -> },
                    onReactionChange = { _, _ -> },
                    onSpeak = {},
                    onMenuAction = {}
                )
            }
        }

        compose.onNodeWithTag("reviewSearchAction").performClick()
        val initialSearchBounds =
            compose.onNodeWithTag("reviewSearchContainer").getUnclippedBoundsInRoot()
        assertTrue(initialSearchBounds.bottom - initialSearchBounds.top >= 280.dp)
        compose.onNodeWithTag("reviewSearchInput").assertIsFocused().performTextInput("Al")
        compose.runOnIdle { assertEquals("Al", filters.value.pattern) }
        compose.onNodeWithTag("reviewSearchCandidate-1").assertIsDisplayed()
        compose.onNodeWithTag("reviewSearchClose").performClick()
        compose.onNodeWithTag("reviewSearchContainer").assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.review_filters_active)).performClick()
        compose.onNodeWithText(context.getString(R.string.gender_male))
            .performTouchInput { click() }
        compose.runOnIdle { assertEquals(BabyNameProject.GenderSelection.MALE, filters.value.gender) }
        androidx.test.espresso.Espresso.pressBack()
        compose.onNodeWithTag("reviewSearchAction").performClick()
        compose.onNodeWithTag("reviewSearchInput").assert(hasText("Al"))
        compose.onNodeWithTag("reviewSearchInput").performImeAction()
        compose.onNodeWithTag("reviewSearchContainer").assertDoesNotExist()
        compose.onNodeWithTag("reviewSearchAction").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.review_filters_active)).performClick()
        compose.onNodeWithText(context.getString(R.string.gender_female))
            .performTouchInput { click() }
        compose.runOnIdle { assertEquals(BabyNameProject.GenderSelection.FEMALE, filters.value.gender) }
    }

    @Test
    fun searchingShortlistOpensOverlayForFilteredOutNameAndAllowsRating() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val filters = mutableStateOf(ReviewFilters())
        var ratedName: Pair<Int, Float>? = null
        compose.setContent {
            MaterialTheme {
                ListReviewScreen(
                    title = "Review",
                    filters = filters.value,
                    origins = emptyList(),
                    matchCount = 0,
                    total = 2,
                    sortRevision = 0,
                    items = listOf(1),
                    itemForId = {
                        ReviewListItem(it, if (it == 1) "Alex" else "Bea", "", 0f, emptyList())
                    },
                    judgmentMode = ReviewJudgmentMode.STARS,
                    candidates = listOf(1 to "Alex", 2 to "Bea"),
                    scrollTarget = null,
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onFiltersChange = { filters.value = it },
                    onRatingChange = { id, rating -> ratedName = id to rating },
                    onReactionChange = { _, _ -> },
                    onSpeak = {},
                    onMenuAction = {}
                )
            }
        }

        compose.onNodeWithTag("reviewSearchAction").performClick()
        compose.onNodeWithTag("reviewSearchInput").performClick().performTextInput("Bea")
        compose.onNodeWithTag("reviewSearchCandidate-2").performClick()
        compose.onNodeWithTag("reviewListItemCard-2").assertDoesNotExist()
        compose.onNodeWithTag("reviewDetailOverlayCard").assertIsDisplayed()
        compose.onNodeWithTag("reviewDetailName").assert(hasText("Bea"))
        compose.onNodeWithContentDescription(
            context.getString(R.string.review_rating_accessibility, "Bea")
        ).performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(5f) }
        compose.runOnIdle { assertEquals(2 to 5f, ratedName) }
    }

    @Test
    fun listRowsKeepMeaningAndGenderIconButHideOriginDetails() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val saved = mutableListOf<Float>()
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(280.dp)) {
                    ListReviewScreen(
                        title = "Review",
                        filters = ReviewFilters(),
                        origins = emptyList(),
                        matchCount = 1,
                        total = 1,
                        sortRevision = 0,
                        items = listOf(1),
                        itemForId = {
                            ReviewListItem(
                                id = it, name = "Alex",
                                details = "Country: Male (1:100)", score = 3.5f,
                                matchRanges = emptyList(),
                                meaning = NameMeaningMatch("Alex", "Defender", NameMeaningMatchType.DIRECT),
                                genderIcon = ReviewGenderIcon.MALE
                            )
                        },
                        judgmentMode = ReviewJudgmentMode.STARS,
                        candidates = emptyList(),
                        scrollTarget = null,
                        onSelectCandidate = {},
                        onAddCandidate = { false },
                        onBack = {},
                        onFiltersChange = {},
                        onRatingChange = { _, value -> saved.add(value) },
                        onReactionChange = { _, _ -> },
                        onSpeak = {},
                        onMenuAction = {}
                    )
                }
            }
        }
        val meaning = compose.onNodeWithText("Defender")
        val origin = compose.onNodeWithText("Origin")
        val details = compose.onNodeWithText("Country: Male (1:100)")
        meaning.assertIsDisplayed()
        origin.assertDoesNotExist()
        details.assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.review_rating_value, 3.5f))
            .assertDoesNotExist()
        val nameBounds = compose.onNodeWithText(
            "Alex",
            useUnmergedTree = true
        ).getUnclippedBoundsInRoot()
        val genderBounds = compose.onNodeWithContentDescription(
            context.getString(R.string.gender_male),
            useUnmergedTree = true
        ).getUnclippedBoundsInRoot()
        assertTrue(
            "Name bounds $nameBounds overlap gender bounds $genderBounds",
            genderBounds.left >= nameBounds.right
        )
        assertEquals(
            2f,
            (nameBounds.top + nameBounds.bottom).value / 2f -
                (genderBounds.top + genderBounds.bottom).value / 2f,
            0.1f
        )
        compose.onNodeWithText(context.getString(R.string.review_percent_complete, 0)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.review_name_progress, 1, 1))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.review_title)).assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.review_rating_accessibility, "Alex"))
            .performTouchInput {
                down(Offset(width * 0.8f, height / 2f))
                moveTo(Offset(width * 0.25f, height / 2f))
                up()
            }
        compose.runOnIdle {
            assertEquals(listOf(2f), saved)
        }

        compose.onNodeWithTag("reviewListItemCard-1").performTouchInput {
            val backgroundPoint = Offset(width * 0.05f, height / 2f)
            down(backgroundPoint)
            up()
        }
        compose.onNodeWithTag("reviewDetailOverlayCard").assertIsDisplayed()
        compose.onNodeWithTag("reviewDetailContentScroll").assert(hasScrollAction())
        val overlayDetails = compose.onNodeWithText("Country: Male (1:100)")
        val originToggle = compose.onNodeWithTag("reviewDetailOriginDetailsToggle")
        overlayDetails.assertDoesNotExist()
        originToggle.assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.review_details_show)).performClick()
        overlayDetails.assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.review_details_hide)).performClick()
        overlayDetails.assertDoesNotExist()
        compose.onNodeWithTag("flipPreviousSideButton").assertDoesNotExist()
        compose.onNodeWithTag("flipNextSideButton").assertDoesNotExist()
        val overlayBounds = compose.onNodeWithTag("reviewDetailOverlayCard").getUnclippedBoundsInRoot()
        val overlayFooterBounds = compose.onNodeWithTag("reviewDetailJudgmentFooter").getUnclippedBoundsInRoot()
        assertTrue(overlayBounds.bottom - overlayBounds.top > 200.dp)
        assertTrue(overlayBounds.bottom - overlayBounds.top < 560.dp)
        assertTrue(
            kotlin.math.abs((overlayBounds.bottom - overlayFooterBounds.bottom).value - 8f) <= 1f
        )
    }

    @Test
    fun listRowsReserveOneMeaningLineAndOpenTheFullMeaningInDetails() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val longMeaning = "A remarkably extensive meaning that must remain available in full detail. ".repeat(12)
        val fullMeaningText = longMeaning
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(360.dp)) {
                    ListReviewScreen(
                        title = "Review",
                        filters = ReviewFilters(),
                        origins = emptyList(),
                        matchCount = 2,
                        total = 2,
                        sortRevision = 0,
                        items = listOf(1, 2),
                        itemForId = { id ->
                            if (id == 1) {
                                ReviewListItem(
                                    id = id,
                                    name = "Alexandria-Cassandra-Penelope-With-A-Very-Long-Name",
                                    details = "Country: Female (1:100)",
                                    score = 0f,
                                    matchRanges = emptyList(),
                                    meaning = NameMeaningMatch(
                                        "Alexandra",
                                        longMeaning,
                                        NameMeaningMatchType.DIRECT
                                    ),
                                    genderIcon = ReviewGenderIcon.FEMALE
                                )
                            } else {
                                ReviewListItem(
                                    id = id,
                                    name = "Bo",
                                    details = "",
                                    score = 0f,
                                    matchRanges = emptyList(),
                                    meaning = null,
                                    genderIcon = null
                                )
                            }
                        },
                        judgmentMode = ReviewJudgmentMode.STARS,
                        candidates = emptyList(),
                        scrollTarget = null,
                        onSelectCandidate = {},
                        onAddCandidate = { false },
                        onBack = {},
                        onFiltersChange = {},
                        onRatingChange = { _, _ -> },
                        onReactionChange = { _, _ -> },
                        onSpeak = {},
                        onMenuAction = {}
                    )
                }
            }
        }

        val longMeaningBounds = compose.onNodeWithTag(
            "reviewListMeaning-1",
            useUnmergedTree = true
        ).getUnclippedBoundsInRoot()
        val missingMeaningBounds = compose.onNodeWithTag(
            "reviewListMeaning-2",
            useUnmergedTree = true
        ).getUnclippedBoundsInRoot()
        assertEquals(
            (longMeaningBounds.bottom - longMeaningBounds.top).value,
            (missingMeaningBounds.bottom - missingMeaningBounds.top).value,
            1f
        )

        val firstCardBounds = compose.onNodeWithTag("reviewListItemCard-1").getUnclippedBoundsInRoot()
        val secondCardBounds = compose.onNodeWithTag("reviewListItemCard-2").getUnclippedBoundsInRoot()
        assertEquals(
            (firstCardBounds.bottom - firstCardBounds.top).value,
            (secondCardBounds.bottom - secondCardBounds.top).value,
            1f
        )

        compose.onNodeWithTag("reviewListItemCard-1").performClick()
        compose.onNodeWithTag("reviewDetailMeaning")
            .assert(hasText(fullMeaningText))
        val fullDetailBounds = compose.onNodeWithTag("reviewDetailMeaning").getUnclippedBoundsInRoot()
        assertTrue(
            fullDetailBounds.bottom - fullDetailBounds.top >
                longMeaningBounds.bottom - longMeaningBounds.top
        )
    }

    @Test
    fun listDetailsOfferWikipediaAboveWiktionaryWhenMeaningIsUnavailable() {
        var searchedName: String? = null
        var wikipediaName: String? = null
        compose.setContent {
            MaterialTheme {
                ListReviewScreen(
                    title = "Review",
                    filters = ReviewFilters(),
                    origins = emptyList(),
                    matchCount = 1,
                    total = 1,
                    sortRevision = 0,
                    items = listOf(42),
                    itemForId = {
                        ReviewListItem(
                            id = 42,
                            name = "Bo",
                            details = "Origin details",
                            score = 0f,
                            matchRanges = emptyList()
                        )
                    },
                    judgmentMode = ReviewJudgmentMode.STARS,
                    candidates = emptyList(),
                    scrollTarget = null,
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onFiltersChange = {},
                    onRatingChange = { _, _ -> },
                    onReactionChange = { _, _ -> },
                    onSpeak = {},
                    onMenuAction = {},
                    onSearchWiktionary = { searchedName = it },
                    onSearchWikipedia = { wikipediaName = it }
                )
            }
        }

        compose.onNodeWithTag("reviewListItemCard-42").performClick()
        val wikipedia = compose.onNodeWithTag("reviewDetailWikipediaButton")
            .assertIsDisplayed()
        val wiktionary = compose.onNodeWithTag("reviewDetailWiktionaryButton")
            .assertIsDisplayed()
        assertTrue(
            wikipedia.fetchSemanticsNode().boundsInRoot.bottom <=
                wiktionary.fetchSemanticsNode().boundsInRoot.top
        )
        wikipedia.performClick()
        wiktionary.performClick()
        compose.runOnIdle {
            assertEquals("Bo", wikipediaName)
            assertEquals("Bo", searchedName)
        }
    }

    @Test
    fun flipShowsShownVersusTotalCountAndCollapsesOriginDetails() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MaterialTheme {
                FlipReviewScreen(
                    title = "A very long review title that should not overlap the action icons",
                    name = "Alex",
                    details = "Country: Male (1:100)",
                    meaning = NameMeaningMatch("Alex", "Defender", NameMeaningMatchType.DIRECT),
                    position = 1, total = 4, candidateCount = 10,
                    ratedCount = 2, revision = 0, rating = 0f,
                    judgmentMode = ReviewJudgmentMode.REACTIONS, reaction = null,
                    canGoPrevious = false, canGoNext = true,
                    candidates = emptyList(), onSelectCandidate = {}, onAddCandidate = { false },
                    filters = ReviewFilters(), origins = emptyList(), onFiltersChange = {},
                    onBack = {}, onPrevious = {}, onNext = {},
                    onSpeak = {}, onSearchWiktionary = {}, onRatingChange = {},
                    onReactionChange = {}, onMenuAction = {},
                    genderIcon = ReviewGenderIcon.UNISEX
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.review_visible_count, 4, 10))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.review_percent_complete, 20)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_reactions)).assertDoesNotExist()
        val details = compose.onNodeWithText("Country: Male (1:100)")
        val origins = compose.onNodeWithText("Origin")
        details.assertDoesNotExist()
        origins.assertDoesNotExist()
        val nameBounds = compose.onNodeWithText("Alex").getUnclippedBoundsInRoot()
        val genderBounds = compose.onNodeWithContentDescription(
            context.getString(R.string.gender_unisex)
        ).getUnclippedBoundsInRoot()
        val speakerBounds = compose.onNodeWithTag("flipSpeakButton").getUnclippedBoundsInRoot()
        assertTrue(genderBounds.top >= nameBounds.bottom)
        assertTrue(speakerBounds.top >= nameBounds.bottom)
        val actionsBounds = compose.onNodeWithTag("flipHeaderActions").getUnclippedBoundsInRoot()
        val actionCenter = (actionsBounds.left.value + actionsBounds.right.value) / 2f
        val cardCenter = (nameBounds.left.value + nameBounds.right.value) / 2f
        assertTrue(kotlin.math.abs(actionCenter - cardCenter) <= 1f)
        val genderCenterY = (genderBounds.top.value + genderBounds.bottom.value) / 2f
        val speakerCenterY = (speakerBounds.top.value + speakerBounds.bottom.value) / 2f
        assertTrue(kotlin.math.abs(genderCenterY - speakerCenterY) <= 1f)
        val showToggleBounds = compose.onNodeWithTag("flipOriginDetailsToggle").getUnclippedBoundsInRoot()
        val meaningBounds = compose.onNodeWithTag("flipMeaningScroll").getUnclippedBoundsInRoot()
        assertTrue(showToggleBounds.top >= meaningBounds.bottom)
        compose.onNodeWithText(context.getString(R.string.review_details_show)).performClick()
        details.assertIsDisplayed()
        val hideToggleBounds = compose.onNodeWithTag("flipOriginDetailsToggle").getUnclippedBoundsInRoot()
        val expandedDetailsBounds = compose.onNodeWithTag("flipOriginDetails").getUnclippedBoundsInRoot()
        assertTrue(hideToggleBounds.top >= meaningBounds.bottom)
        assertTrue(hideToggleBounds.bottom <= expandedDetailsBounds.top)
        origins.assertDoesNotExist()
        compose.onNodeWithTag("reviewSearchAction").performClick()
        compose.onNodeWithTag("reviewSearchInput").assertIsDisplayed()
    }

    @Test
    fun cardKeepsLongNameAndCentersSideNavigationInFullHeightLayout() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "Alexandria-Marguerite-Beatrice-Catherine-Dominique"
        compose.setContent {
            MaterialTheme {
                FlipReviewScreen(
                    title = "Review",
                    name = name,
                    details = "Origin: Greek",
                    meaning = NameMeaningMatch(
                        name,
                        "A very long meaning that continues across many lines to remain readable " +
                            "without taking space away from the name or navigation controls. ".repeat(5),
                        NameMeaningMatchType.DIRECT
                    ),
                    position = 1,
                    total = 1,
                    revision = 0,
                    rating = 0f,
                    judgmentMode = ReviewJudgmentMode.STARS,
                    reaction = null,
                    canGoPrevious = false,
                    canGoNext = true,
                    candidates = emptyList(),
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
                    onMenuAction = {},
                    genderIcon = ReviewGenderIcon.MALE
                )
            }
        }

        compose.onNodeWithText(name).assertIsDisplayed()
        val ratingDescription = context.getString(R.string.review_rating_accessibility, name)
        compose.onNodeWithContentDescription(ratingDescription).assertIsDisplayed()
        val cardBounds = compose.onNodeWithTag("flipNavigationCard").getUnclippedBoundsInRoot()
        val footerBounds = compose.onNodeWithTag("flipJudgmentFooter").getUnclippedBoundsInRoot()
        val ratingBounds = compose.onNodeWithContentDescription(ratingDescription).getUnclippedBoundsInRoot()
        val nameBounds = compose.onNodeWithTag("flipCardName").getUnclippedBoundsInRoot()
        assertTrue(cardBounds.bottom - cardBounds.top > 300.dp)
        assertTrue(
            nameBounds.right - nameBounds.left >
                (cardBounds.right - cardBounds.left) * 0.8f
        )
        assertTrue(
            footerBounds.right - footerBounds.left >
                (cardBounds.right - cardBounds.left) * 0.8f
        )
        assertTrue(
            ratingBounds.right - ratingBounds.left >
                (cardBounds.right - cardBounds.left) * 0.8f
        )
        assertTrue(footerBounds.left >= cardBounds.left)
        assertTrue(footerBounds.right <= cardBounds.right)
        assertTrue(kotlin.math.abs((cardBounds.bottom - footerBounds.bottom).value - 8f) <= 1f)
        assertTrue(nameBounds.bottom - nameBounds.top > 48.dp)
        compose.onNodeWithTag("flipMeaningOriginScroll").assert(hasScrollAction())
        val uncappedMeaningBounds = compose.onNodeWithTag("flipMeaningScroll").getUnclippedBoundsInRoot()
        assertTrue(uncappedMeaningBounds.bottom - uncappedMeaningBounds.top > 96.dp)
        val genderBounds = compose.onNodeWithContentDescription(
            context.getString(R.string.gender_male)
        ).getUnclippedBoundsInRoot()
        val actionGroupBounds = compose.onNodeWithTag("flipHeaderActionGroup").getUnclippedBoundsInRoot()
        assertTrue(genderBounds.top >= nameBounds.bottom)
        val headerBounds = compose.onNodeWithTag("flipCardHeader").getUnclippedBoundsInRoot()
        val speakerBounds = compose.onNodeWithTag("flipSpeakButton").getUnclippedBoundsInRoot()
        assertTrue(speakerBounds.top >= nameBounds.bottom)
        assertTrue(genderBounds.left < speakerBounds.left)
        val cardCenter = (cardBounds.left.value + cardBounds.right.value) / 2f
        val genderCenterX = (genderBounds.left.value + genderBounds.right.value) / 2f
        val speakerCenterX = (speakerBounds.left.value + speakerBounds.right.value) / 2f
        assertTrue(kotlin.math.abs((genderCenterX + speakerCenterX) / 2f - cardCenter) <= 1f)
        assertTrue(kotlin.math.abs((speakerCenterX - genderCenterX) - 48f) <= 1.5f)
        val genderCenterY = (genderBounds.top.value + genderBounds.bottom.value) / 2f
        val speakerCenterY = (speakerBounds.top.value + speakerBounds.bottom.value) / 2f
        assertTrue(kotlin.math.abs(genderCenterY - speakerCenterY) <= 1.5f)
        val actionGroupCenter = (actionGroupBounds.left.value + actionGroupBounds.right.value) / 2f
        assertTrue(kotlin.math.abs(actionGroupCenter - cardCenter) <= 1f)
        assertTrue(headerBounds.left >= cardBounds.left)
        assertTrue(headerBounds.right <= cardBounds.right)

        compose.onNodeWithText(context.getString(R.string.review_details_show)).performClick()
        compose.onNodeWithText("Origin: Greek").assertIsDisplayed()
        val expandedCardBounds = compose.onNodeWithTag("flipNavigationCard").getUnclippedBoundsInRoot()
        val navigationBounds = compose.onNodeWithTag("flipNavigationArea").getUnclippedBoundsInRoot()
        val previousBounds = compose.onNodeWithTag("flipPreviousSideButton").getUnclippedBoundsInRoot()
        val nextBounds = compose.onNodeWithTag("flipNextSideButton").getUnclippedBoundsInRoot()
        val previousIconBounds = compose.onNodeWithTag(
            "flipPreviousSideButtonIcon",
            useUnmergedTree = true
        ).getUnclippedBoundsInRoot()
        val nextIconBounds = compose.onNodeWithTag(
            "flipNextSideButtonIcon",
            useUnmergedTree = true
        ).getUnclippedBoundsInRoot()
        val meaningBounds = compose.onNodeWithTag("flipMeaningScroll").getUnclippedBoundsInRoot()
        val toggleBounds = compose.onNodeWithTag("flipOriginDetailsToggle").getUnclippedBoundsInRoot()
        val detailsBounds = compose.onNodeWithTag("flipOriginDetails").getUnclippedBoundsInRoot()
        val detailsTextBounds = compose.onNodeWithTag("flipOriginDetailsText").getUnclippedBoundsInRoot()
        val navigationCenterY = (navigationBounds.top.value + navigationBounds.bottom.value) / 2f
        val cardCenterY = (expandedCardBounds.top.value + expandedCardBounds.bottom.value) / 2f
        assertTrue(kotlin.math.abs(navigationCenterY - cardCenterY) <= 1f)
        assertTrue(
            kotlin.math.abs(
                (previousBounds.top.value + previousBounds.bottom.value) / 2f -
                    cardCenterY
            ) <= 1f
        )
        assertTrue(
            kotlin.math.abs(
                (nextBounds.top.value + nextBounds.bottom.value) / 2f -
                    cardCenterY
            ) <= 1f
        )
        assertTrue(
            kotlin.math.abs(
                (previousIconBounds.top.value + previousIconBounds.bottom.value) / 2f -
                    navigationCenterY
            ) <= 1f
        )
        assertTrue(
            kotlin.math.abs(
                (nextIconBounds.top.value + nextIconBounds.bottom.value) / 2f -
                    navigationCenterY
            ) <= 1f
        )
        assertTrue(toggleBounds.left >= previousBounds.right)
        assertTrue(toggleBounds.right <= nextBounds.left)
        assertTrue(detailsBounds.left >= previousBounds.right)
        assertTrue(detailsBounds.right <= nextBounds.left)
        assertTrue(meaningBounds.top > navigationBounds.top)
        assertTrue(meaningBounds.bottom <= toggleBounds.top)
        assertTrue(toggleBounds.bottom <= detailsBounds.top)
        assertTrue(detailsTextBounds.top >= detailsBounds.top)
        assertTrue((detailsTextBounds.top - detailsBounds.top).value <= 20f)
        assertTrue(detailsTextBounds.top < (detailsBounds.top + detailsBounds.bottom) / 2f)
    }

    @Test
    fun flipCardKeepsRatingVisibleWhileDetailsScroll() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "Alex"
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(360.dp).height(800.dp)) {
                    FlipReviewScreen(
                        title = "Review",
                        name = name,
                        details = "Origin details. ".repeat(40),
                        meaning = NameMeaningMatch(
                            name,
                            "A long meaning that must remain reachable on a compact screen. ".repeat(12),
                            NameMeaningMatchType.DIRECT
                        ),
                        position = 1,
                        total = 1,
                        revision = 0,
                        rating = 3.5f,
                        judgmentMode = ReviewJudgmentMode.STARS,
                        reaction = null,
                        canGoPrevious = true,
                        canGoNext = true,
                        candidates = emptyList(),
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
                        onMenuAction = {}
                    )
                }
            }
        }

        val headerBoundsBefore = compose.onNodeWithTag("flipCardHeader").getUnclippedBoundsInRoot()
        val footerBoundsBefore = compose.onNodeWithTag("flipJudgmentFooter").getUnclippedBoundsInRoot()
        val meaningOriginScroll = compose.onNodeWithTag("flipMeaningOriginScroll")
        meaningOriginScroll.assert(hasScrollAction())
        val meaningOriginScrollBounds = meaningOriginScroll.getUnclippedBoundsInRoot()
        assertTrue(
            "The meaning/details scroll area has no height: $meaningOriginScrollBounds",
            meaningOriginScrollBounds.bottom > meaningOriginScrollBounds.top
        )
        val detailsToggle = compose.onNodeWithTag("flipOriginDetailsToggle")
        val toggleTopBeforeScroll = detailsToggle.getUnclippedBoundsInRoot().top.value
        meaningOriginScroll.performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy ->
            scrollBy(0f, 1000f)
        }
        val toggleBoundsAfterScroll = detailsToggle.getUnclippedBoundsInRoot()
        assertTrue(
            "The details toggle did not scroll into view: area=$meaningOriginScrollBounds, " +
                "before=$toggleTopBeforeScroll, after=$toggleBoundsAfterScroll",
            toggleBoundsAfterScroll.top.value < toggleTopBeforeScroll
        )
        detailsToggle.assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.review_details_show)).performClick()
        meaningOriginScroll.performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy ->
            scrollBy(0f, 1000f)
        }
        compose.onNodeWithTag("flipOriginDetailsText").assertIsDisplayed()
        val headerBoundsAfter = compose.onNodeWithTag("flipCardHeader").getUnclippedBoundsInRoot()
        val footerBoundsAfter = compose.onNodeWithTag("flipJudgmentFooter").getUnclippedBoundsInRoot()
        assertEquals(headerBoundsBefore.top.value, headerBoundsAfter.top.value, 1f)
        assertEquals(headerBoundsBefore.bottom.value, headerBoundsAfter.bottom.value, 1f)
        assertEquals(footerBoundsBefore.top.value, footerBoundsAfter.top.value, 1f)
        assertEquals(footerBoundsBefore.bottom.value, footerBoundsAfter.bottom.value, 1f)
        compose.onNodeWithContentDescription(
            context.getString(R.string.review_rating_accessibility, name)
        ).assertIsDisplayed()
        val cardBounds = compose.onNodeWithTag("flipNavigationCard").getUnclippedBoundsInRoot()
        val footerBounds = compose.onNodeWithTag("flipJudgmentFooter").getUnclippedBoundsInRoot()
        val previousBounds = compose.onNodeWithTag("flipPreviousSideButton").getUnclippedBoundsInRoot()
        val cardCenterY = (cardBounds.top.value + cardBounds.bottom.value) / 2f
        val previousCenterY = (previousBounds.top.value + previousBounds.bottom.value) / 2f
        assertTrue(kotlin.math.abs(previousCenterY - cardCenterY) <= 1f)
        assertTrue(footerBounds.bottom <= cardBounds.bottom)
        assertTrue(footerBounds.top > previousBounds.bottom)
    }

    @Test
    fun cardUsesChevronButtonsAndSwipeToNavigate() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = mutableStateOf("Alex")
        val direction = mutableStateOf(1)
        compose.setContent {
            MaterialTheme {
                FlipReviewScreen(
                    title = "Review",
                    name = name.value,
                    details = "Country: Male (1:100)",
                    meaning = null,
                    position = if (name.value == "Alex") 1 else 2,
                    total = 2,
                    revision = if (name.value == "Alex") 1 else 2,
                    rating = 0f,
                    judgmentMode = ReviewJudgmentMode.STARS,
                    reaction = null,
                    canGoPrevious = name.value == "Bea",
                    canGoNext = name.value == "Alex",
                    candidates = emptyList(),
                    filters = ReviewFilters(),
                    origins = emptyList(),
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onPrevious = { direction.value = -1; name.value = "Alex" },
                    onNext = { direction.value = 1; name.value = "Bea" },
                    onFiltersChange = {},
                    onSpeak = {},
                    onSearchWiktionary = {},
                    onRatingChange = {},
                    onReactionChange = {},
                    onMenuAction = {},
                    navigationDirection = direction.value
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.review_details_show)).performClick()
        compose.onNodeWithText("Country: Male (1:100)").assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.review_next_name)).performClick()
        compose.onNodeWithText("Bea").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.review_details_hide)).assertIsDisplayed()
        compose.onNodeWithTag("flipNavigationCard").performTouchInput {
            down(Offset(width * 0.2f, height / 2f))
            moveTo(Offset(width * 0.8f, height / 2f))
            up()
        }
        compose.onNodeWithText("Alex").assertIsDisplayed()
    }

    @Test
    fun reactionSwipesSelectLoveAndPass() {
        val reactions = mutableListOf<Reaction>()
        compose.setContent {
            MaterialTheme {
                ListReviewScreen(
                    title = "Review", filters = ReviewFilters(), origins = emptyList(),
                    matchCount = 1, total = 1, sortRevision = 0,
                    items = listOf(1),
                    itemForId = { ReviewListItem(it, "Alex", "", 0f, emptyList()) },
                    judgmentMode = ReviewJudgmentMode.REACTIONS,
                    candidates = emptyList(), scrollTarget = null,
                    onSelectCandidate = {}, onAddCandidate = { false }, onBack = {},
                    onFiltersChange = {}, onRatingChange = { _, _ -> },
                    onReactionChange = { _, reaction -> reactions.add(reaction) },
                    onSpeak = {}, onMenuAction = {}
                )
            }
        }
        val card = compose.onNodeWithTag("reactionSwipe")
        card.performTouchInput {
            down(Offset(width * 0.1f, height * 0.5f))
            moveTo(Offset(width * 0.55f, height * 0.5f))
            up()
        }
        card.performTouchInput {
            down(Offset(width * 0.9f, height * 0.5f))
            moveTo(Offset(width * 0.45f, height * 0.5f))
            up()
        }
        compose.runOnIdle {
            assertEquals(listOf(Reaction.LOVE, Reaction.PASS), reactions)
        }
    }

    @Test
    fun flipReactionModeUsesLikeAndDislikeGestures() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val reactions = mutableListOf<Reaction>()
        var navigationCount = 0
        compose.setContent {
            MaterialTheme {
                FlipReviewScreen(
                    title = "Review",
                    name = "Alex",
                    details = "",
                    meaning = null,
                    position = 1,
                    total = 1,
                    revision = 0,
                    rating = 0f,
                    judgmentMode = ReviewJudgmentMode.REACTIONS,
                    reaction = null,
                    canGoPrevious = true,
                    canGoNext = true,
                    candidates = emptyList(),
                    filters = ReviewFilters(),
                    origins = emptyList(),
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onPrevious = { navigationCount++ },
                    onNext = { navigationCount++ },
                    onFiltersChange = {},
                    onSpeak = {},
                    onSearchWiktionary = {},
                    onRatingChange = {},
                    onReactionChange = { reactions.add(it) },
                    onMenuAction = {}
                )
            }
        }

        val love = compose.onNodeWithContentDescription(
            context.getString(
                R.string.reaction_accessibility,
                context.getString(R.string.reaction_love),
                "Alex"
            )
        ).getUnclippedBoundsInRoot()
        val pass = compose.onNodeWithContentDescription(
            context.getString(
                R.string.reaction_accessibility,
                context.getString(R.string.reaction_pass),
                "Alex"
            )
        ).getUnclippedBoundsInRoot()
        assertTrue(love.left < pass.left)

        val card = compose.onNodeWithTag("flipReactionSwipe")
        card.performTouchInput {
            down(Offset(width * 0.1f, height * 0.5f))
            moveTo(Offset(width * 0.55f, height * 0.5f))
            up()
        }
        card.performTouchInput {
            down(Offset(width * 0.9f, height * 0.5f))
            moveTo(Offset(width * 0.45f, height * 0.5f))
            up()
        }
        compose.runOnIdle {
            assertEquals(listOf(Reaction.LOVE, Reaction.PASS), reactions)
            assertEquals(0, navigationCount)
        }
    }

    @Test
    fun reactionSwipesExitInGestureDirectionBeforeAdvancing() {
        val name = mutableStateOf("Alex")
        val swipes = mutableListOf<Pair<Reaction, Int>>()
        compose.setContent {
            MaterialTheme {
                FlipReviewScreen(
                    title = "Review",
                    name = name.value,
                    details = "",
                    meaning = null,
                    position = 1,
                    total = 3,
                    revision = 0,
                    rating = 0f,
                    judgmentMode = ReviewJudgmentMode.REACTIONS,
                    reaction = null,
                    canGoPrevious = true,
                    canGoNext = true,
                    candidates = emptyList(),
                    filters = ReviewFilters(),
                    origins = emptyList(),
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onFiltersChange = {},
                    onBack = {},
                    onPrevious = {},
                    onNext = {},
                    onSpeak = {},
                    onSearchWiktionary = {},
                    onRatingChange = {},
                    onReactionChange = {},
                    onMenuAction = {},
                    autoAdvanceOnRating = true,
                    onReactionSwipe = { reaction, direction ->
                        swipes.add(reaction to direction)
                        name.value = if (name.value == "Alex") "Bea" else "Cam"
                    }
                )
            }
        }

        compose.onNodeWithTag("flipReactionSwipe").performTouchInput {
            down(Offset(width * 0.1f, height * 0.5f))
            moveTo(Offset(width * 0.55f, height * 0.5f))
            up()
        }
        compose.onNodeWithText("Bea").assertIsDisplayed()
        compose.onNodeWithTag("flipReactionSwipe").performTouchInput {
            down(Offset(width * 0.9f, height * 0.5f))
            moveTo(Offset(width * 0.45f, height * 0.5f))
            up()
        }
        compose.onNodeWithText("Cam").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(
                listOf(Reaction.LOVE to 1, Reaction.PASS to -1),
                swipes
            )
        }
    }

    @Test
    fun reactionSwipeDoesNotAdvanceWhenAutoAdvanceIsDisabled() {
        val reactions = mutableListOf<Reaction>()
        var swipeAdvanced = false
        compose.setContent {
            MaterialTheme {
                FlipReviewScreen(
                    title = "Review",
                    name = "Alex",
                    details = "",
                    meaning = null,
                    position = 1,
                    total = 2,
                    revision = 0,
                    rating = 0f,
                    judgmentMode = ReviewJudgmentMode.REACTIONS,
                    reaction = null,
                    canGoPrevious = false,
                    canGoNext = true,
                    candidates = emptyList(),
                    filters = ReviewFilters(),
                    origins = emptyList(),
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onFiltersChange = {},
                    onBack = {},
                    onPrevious = {},
                    onNext = {},
                    onSpeak = {},
                    onSearchWiktionary = {},
                    onRatingChange = {},
                    onReactionChange = { reactions.add(it) },
                    onMenuAction = {},
                    autoAdvanceOnRating = false,
                    onReactionSwipe = { _, _ -> swipeAdvanced = true }
                )
            }
        }

        compose.onNodeWithTag("flipReactionSwipe").performTouchInput {
            down(Offset(width * 0.1f, height * 0.5f))
            moveTo(Offset(width * 0.55f, height * 0.5f))
            up()
        }
        compose.onNodeWithText("Alex").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(listOf(Reaction.LOVE), reactions)
            assertEquals(false, swipeAdvanced)
        }
    }

    @Test
    fun reactionSwipeKeepsChosenFeedbackDuringExitAnimation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = mutableStateOf("Alex")
        var advanced = false
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme {
                FlipReviewScreen(
                    title = "Review",
                    name = name.value,
                    details = "",
                    meaning = null,
                    position = 1,
                    total = 2,
                    revision = 0,
                    rating = 0f,
                    judgmentMode = ReviewJudgmentMode.REACTIONS,
                    reaction = null,
                    canGoPrevious = false,
                    canGoNext = true,
                    candidates = emptyList(),
                    filters = ReviewFilters(),
                    origins = emptyList(),
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onFiltersChange = {},
                    onBack = {},
                    onPrevious = {},
                    onNext = {},
                    onSpeak = {},
                    onSearchWiktionary = {},
                    onRatingChange = {},
                    onReactionChange = {},
                    onMenuAction = {},
                    autoAdvanceOnRating = true,
                    onReactionSwipe = { _, _ ->
                        advanced = true
                        name.value = "Bea"
                    }
                )
            }
        }

        compose.onNodeWithTag("flipReactionSwipe").performTouchInput {
            down(Offset(width * 0.1f, height * 0.5f))
            moveTo(Offset(width * 0.55f, height * 0.5f))
            up()
        }
        compose.mainClock.advanceTimeBy(120)
        compose.onNodeWithContentDescription(context.getString(R.string.reaction_love))
            .assertIsDisplayed()
        compose.runOnIdle { assertEquals(false, advanced) }

        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { assertEquals(true, advanced) }
    }

    @Test
    fun scrollTargetUsesCurrentSortedItems() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val items = mutableStateOf((1..12).toList())
        val itemForId = { id: Int ->
            ReviewListItem(id, "Name $id", "", 0f, emptyList())
        }
        val target = mutableStateOf<Pair<Int, Int>?>(null)
        compose.setContent {
            MaterialTheme {
                ListReviewScreen(
                    title = "Review", filters = ReviewFilters(), origins = emptyList(),
                    matchCount = 12, total = 12, sortRevision = 0,
                    items = items.value,
                    itemForId = itemForId, judgmentMode = ReviewJudgmentMode.REACTIONS,
                    candidates = emptyList(), scrollTarget = target.value,
                    onSelectCandidate = {}, onAddCandidate = { false }, onBack = {},
                    onFiltersChange = {}, onRatingChange = { _, _ -> },
                    onReactionChange = { _, _ -> },
                    onSpeak = {}, onMenuAction = {}
                )
            }
        }
        compose.runOnIdle {
            items.value = items.value.reversed()
            target.value = 6 to 1
        }
        compose.onNodeWithText("Name 6").assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.review_go_to_top)).performClick()
        compose.onNodeWithText("Name 12").assertIsDisplayed()
    }

    @Test
    fun createsReviewModelsOnlyForLazilyComposedRows() {
        val ids = (1..200).toList()
        val createdIds = mutableSetOf<Int>()
        compose.setContent {
            MaterialTheme {
                ListReviewScreen(
                    title = "Review",
                    filters = ReviewFilters(),
                    origins = emptyList(),
                    matchCount = ids.size,
                    total = ids.size,
                    sortRevision = 0,
                    items = ids,
                    itemForId = { id ->
                        createdIds.add(id)
                        ReviewListItem(id, "Name $id", "", 0f, emptyList())
                    },
                    judgmentMode = ReviewJudgmentMode.STARS,
                    candidates = emptyList(),
                    scrollTarget = null,
                    onSelectCandidate = {},
                    onAddCandidate = { false },
                    onBack = {},
                    onFiltersChange = {},
                    onRatingChange = { _, _ -> },
                    onReactionChange = { _, _ -> },
                    onSpeak = {},
                    onMenuAction = {}
                )
            }
        }

        compose.waitForIdle()
        compose.runOnIdle {
            assertTrue(createdIds.isNotEmpty())
            assertTrue(createdIds.size < ids.size)
        }
    }
}
