/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun databaseStaysInSettingsAndBackupRestoreDoesNot() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MaterialTheme {
                SettingsScreen(
                    nextOnRating = false,
                    judgmentMode = ReviewJudgmentMode.STARS,
                    hideBelowRating = 0f,
                    defaultSort = ReviewSort.RANDOM,
                    onJudgmentModeChanged = {},
                    onNextOnRatingChanged = {},
                    onHideBelowRatingChanged = {},
                    onDefaultSortChanged = {},
                    onBack = {},
                    onDatabase = {}
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.menu_database))
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.backup_title))
            .assertDoesNotExist()
    }
}
