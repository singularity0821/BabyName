/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import io.github.singularity0821.babynamecompass.ui.theme.BabyNameTheme

class SettingsHubActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        supportActionBar?.hide()

        setContent {
            BabyNameTheme {
                SettingsHubScreen(
                    onNavigate = { destination ->
                        val target = when (destination) {
                            ManagementDestination.GENERAL -> SettingsActivity::class.java
                            ManagementDestination.BACKUP -> BackupActivity::class.java
                            ManagementDestination.DATABASE -> DatabaseActivity::class.java
                        }
                        startActivity(Intent(this, target))
                    },
                    onBack = { finish() }
                )
            }
        }
    }
}
