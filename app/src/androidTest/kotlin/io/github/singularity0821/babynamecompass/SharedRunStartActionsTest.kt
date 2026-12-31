/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SharedRunStartActionsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun offersCreateAndJoinPaths() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var createClicked = false
        var qrClicked = false
        var nfcClicked = false
        compose.setContent {
            MaterialTheme {
                SharedRunStartActions(
                    working = false,
                    onCreateShortlist = { createClicked = true },
                    onScanQr = { qrClicked = true },
                    onReadNfc = { nfcClicked = true }
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.shared_run_create_shortlist))
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithText(context.getString(R.string.shared_run_scan_qr))
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithText(context.getString(R.string.shared_run_scan_nfc))
            .assertIsDisplayed()
            .performClick()

        compose.runOnIdle {
            assertTrue(createClicked)
            assertTrue(qrClicked)
            assertTrue(nfcClicked)
        }
    }

    @Test
    fun showsLoadingIndicatorWhileFindingAndSyncing() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MaterialTheme {
                SharedRunStartActions(
                    working = true,
                    onCreateShortlist = {},
                    onScanQr = {},
                    onReadNfc = {}
                )
            }
        }

        compose.onNodeWithTag("shared-run-loading-indicator").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.shared_run_working)).assertIsDisplayed()
    }
}
