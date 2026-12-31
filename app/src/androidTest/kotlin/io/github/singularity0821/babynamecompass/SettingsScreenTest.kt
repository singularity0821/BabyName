/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun settingsHubProvidesGeneralBackupAndDatabaseDestinations() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var destination: ManagementDestination? = null
        compose.setContent {
            MaterialTheme {
                SettingsHubScreen(
                    onNavigate = { destination = it },
                    onBack = {}
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.menu_settings)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_general)).performClick()
        compose.runOnIdle { assertEquals(ManagementDestination.GENERAL, destination) }
        compose.onNodeWithText(context.getString(R.string.menu_backup_restore)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.menu_database)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.menu_backup_restore)).performClick()
        compose.runOnIdle { assertEquals(ManagementDestination.BACKUP, destination) }
        compose.onNodeWithText(context.getString(R.string.menu_database)).performClick()
        compose.runOnIdle { assertEquals(ManagementDestination.DATABASE, destination) }
    }

    @Test
    fun generalSettingsShowsDescriptionWithoutOnOffStatusText() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MaterialTheme {
                SettingsScreen(
                    nextOnRating = true,
                    judgmentMode = ReviewJudgmentMode.STARS,
                    hideBelowRating = 0f,
                    defaultSort = ReviewSort.RANDOM,
                    onJudgmentModeChanged = {},
                    onNextOnRatingChanged = {},
                    onHideBelowRatingChanged = {},
                    onDefaultSortChanged = {},
                    onBack = {}
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.settings_general)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_next_on_rating)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_next_on_rating_summary)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.enabled)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.disabled)).assertDoesNotExist()
        compose.runOnIdle { assertTrue(BabyNameSettings().nextOnRating) }
    }

    @Test
    fun databasePageShowsItsDescriptionInTheAppBar() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MaterialTheme {
                DatabaseScreen(
                    busy = false,
                    onBack = {},
                    onAdd = {},
                    onReplace = {},
                    onExport = {},
                    onReset = {}
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.menu_database)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.database_summary_description)).assertIsDisplayed()
    }

    @Test
    fun backupDescriptionCanBeDisplayedAsAnAppBarSubtitle() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MaterialTheme {
                ManagementPageScaffold(
                    title = context.getString(R.string.backup_title),
                    subtitle = context.getString(R.string.backup_description),
                    onBack = {}
                ) {}
            }
        }

        compose.onNodeWithText(context.getString(R.string.backup_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.backup_description)).assertIsDisplayed()
    }
}
