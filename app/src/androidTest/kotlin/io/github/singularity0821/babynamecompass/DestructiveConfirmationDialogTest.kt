/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import io.github.singularity0821.babynamecompass.ui.theme.BabyNameTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DestructiveConfirmationDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun cancelClosesDialogWithoutConfirming() {
        var confirmed = false
        val visible = mutableStateOf(true)
        compose.setContent {
            BabyNameTheme {
                if (visible.value) {
                    DestructiveConfirmationDialog(
                        title = "Delete run?",
                        message = "This cannot be undone.",
                        confirmLabel = "Delete run",
                        cancelLabel = "Cancel",
                        onConfirm = { confirmed = true },
                        onDismissRequest = { visible.value = false }
                    )
                }
            }
        }

        compose.onNodeWithText("Delete run?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle {
            assertFalse(confirmed)
            assertFalse(visible.value)
        }
        assertTrue(compose.onAllNodesWithText("Delete run?").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun confirmInvokesActionAndClosesDialog() {
        var confirmed = false
        val visible = mutableStateOf(true)
        compose.setContent {
            BabyNameTheme {
                if (visible.value) {
                    DestructiveConfirmationDialog(
                        title = "Reset ratings?",
                        message = "Remove all ratings?",
                        confirmLabel = "Reset ratings",
                        cancelLabel = "Cancel",
                        onConfirm = {
                            confirmed = true
                            visible.value = false
                        },
                        onDismissRequest = { visible.value = false }
                    )
                }
            }
        }

        compose.onNodeWithText("Reset ratings").performClick()
        compose.runOnIdle {
            assertTrue(confirmed)
            assertFalse(visible.value)
        }
        assertTrue(compose.onAllNodesWithText("Reset ratings?").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun messageDialogAcknowledgementInvokesItsAction() {
        var acknowledged = false
        val visible = mutableStateOf(true)
        compose.setContent {
            BabyNameTheme {
                if (visible.value) {
                    MessageDialog(
                        MessageDialogRequest(
                            title = "Operation failed",
                            message = "Please try again.",
                            confirmLabel = "OK",
                            onConfirm = {
                                acknowledged = true
                                visible.value = false
                            },
                            onDismissRequest = { visible.value = false }
                        )
                    )
                }
            }
        }

        compose.onNodeWithText("Operation failed").assertIsDisplayed()
        compose.onNodeWithText("OK").performClick()
        compose.runOnIdle {
            assertTrue(acknowledged)
            assertFalse(visible.value)
        }
    }

    @Test
    fun databaseResetRequiresConfirmationAndHonorsBothActions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var resetRequested = false
        compose.setContent {
            BabyNameTheme {
                DatabaseScreen(
                    busy = false,
                    onBack = {},
                    onAdd = {},
                    onReplace = {},
                    onExport = {},
                    onReset = { resetRequested = true }
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.button_reset)).performClick()
        compose.onNodeWithText(context.getString(R.string.database_reset_confirmation_title))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.cancel)).performClick()
        compose.runOnIdle { assertFalse(resetRequested) }

        compose.onNodeWithText(context.getString(R.string.button_reset)).performClick()
        compose.onAllNodesWithText(context.getString(R.string.database_reset_action))[1].performClick()
        compose.runOnIdle { assertTrue(resetRequested) }
    }
}
