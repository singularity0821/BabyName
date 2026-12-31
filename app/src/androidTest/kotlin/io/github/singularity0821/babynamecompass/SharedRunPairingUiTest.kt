/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

class SharedRunPairingUiTest {
    @get:Rule val compose = createComposeRule()

    private val invite = SharedRunInvite(
        sessionId = "00000000-0000-0000-0000-000000000001",
        secret = "0".repeat(64)
    )

    @Test
    fun hostShowsLoadingIndicatorWhileConnecting() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MaterialTheme {
                PairingPanel(
                    invite = invite,
                    listening = true,
                    working = true,
                    hasPartner = true,
                    readyForResults = true,
                    syncCompleted = false,
                    onStartPairing = {},
                    onSyncAgain = {}
                )
            }
        }

        compose.onNodeWithTag("shared-run-loading-indicator").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.shared_run_host_working)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.shared_run_qr_description))
            .assertDoesNotExist()
    }

    @Test
    fun completedSyncHidesQrUntilSyncAgainIsSelected() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MaterialTheme {
                val syncCompleted = remember { mutableStateOf(true) }
                PairingPanel(
                    invite = invite,
                    listening = true,
                    working = false,
                    hasPartner = true,
                    readyForResults = true,
                    syncCompleted = syncCompleted.value,
                    onStartPairing = {},
                    onSyncAgain = { syncCompleted.value = false }
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.shared_run_sync_success)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.shared_run_qr_description))
            .assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.shared_run_sync_again)).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.shared_run_qr_description))
            .assertIsDisplayed()
    }

    @Test
    fun hostShowsSyncPromptAfterBothFinish() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MaterialTheme {
                PairingPanel(
                    invite = invite,
                    listening = true,
                    working = false,
                    hasPartner = true,
                    readyForResults = true,
                    syncCompleted = false,
                    onStartPairing = {},
                    onSyncAgain = {}
                )
            }
        }

        compose.onNodeWithContentDescription(context.getString(R.string.shared_run_qr_description))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.shared_run_host_ready_to_sync)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.shared_run_partner_joined)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.shared_run_host_pairing_instructions))
            .assertDoesNotExist()
    }

    @Test
    fun resultStatusChangesAfterSyncCompletes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val syncCompleted = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                SharedRunResultsStatus(syncCompleted.value)
            }
        }

        compose.onNodeWithText(context.getString(R.string.shared_run_partner_finished)).assertIsDisplayed()
        compose.runOnIdle { syncCompleted.value = true }
        compose.onNodeWithText(context.getString(R.string.shared_run_results_ready)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.shared_run_partner_finished)).assertDoesNotExist()
    }

    @Test
    fun retryDismissesTheCurrentErrorSnackbar() {
        compose.setContent {
            MaterialTheme {
                val message = remember { mutableStateOf<String?>("Connection failed") }
                Column {
                    TextButton(onClick = { message.value = null }) { Text("Retry") }
                    SharedRunSnackbar(
                        message = message.value,
                        onDismissMessage = { message.value = null },
                        modifier = Modifier
                    )
                }
            }
        }

        compose.onNodeWithText("Connection failed").assertIsDisplayed()
        compose.onNodeWithText("Retry").performClick()
        compose.onNodeWithText("Connection failed").assertDoesNotExist()
    }
}
