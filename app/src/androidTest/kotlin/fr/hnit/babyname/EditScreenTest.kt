/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package fr.hnit.babyname

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import fr.hnit.babyname.ui.theme.BabyNameTheme
import org.junit.Rule
import org.junit.Test

class EditScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun editingShortlistUsesShortlistTitle() {
        val project = BabyNameProject().apply { title = "Sample shortlist" }

        compose.setContent {
            BabyNameTheme {
                EditScreen(
                    project = project,
                    isNewProject = false,
                    origins = emptyList(),
                    existingTitles = emptyList(),
                    existingNexts = emptyList(),
                    onCancel = {},
                    onSave = {}
                )
            }
        }

        compose.onNodeWithText("Edit shortlist").assertIsDisplayed()
    }
}
