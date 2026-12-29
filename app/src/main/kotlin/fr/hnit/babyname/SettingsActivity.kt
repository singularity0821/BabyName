/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.window.DialogProperties
import fr.hnit.babyname.ui.theme.BabyNameTheme

class SettingsActivity : AppCompatActivity() {
    private val nextOnRating = mutableStateOf(false)
    private val judgmentMode = mutableStateOf(ReviewJudgmentMode.REACTIONS)
    private val hideBelowRating = mutableStateOf(DEFAULT_HIDE_BELOW_RATING)
    private val defaultSort = mutableStateOf(ReviewSort.RANDOM)
    private val messageDialog = mutableStateOf<MessageDialogRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        supportActionBar?.hide()
        if (!MainActivity.settings.isLoaded) {
            Toast.makeText(this, R.string.settings_load_failed, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        nextOnRating.value = MainActivity.settings.nextOnRating
        judgmentMode.value = MainActivity.settings.judgmentMode
        hideBelowRating.value = MainActivity.settings.hideBelowRating
        defaultSort.value = MainActivity.settings.defaultSort

        setContent {
            BabyNameTheme {
                SettingsScreen(
                    nextOnRating = nextOnRating.value,
                    judgmentMode = judgmentMode.value,
                    hideBelowRating = hideBelowRating.value,
                    defaultSort = defaultSort.value,
                    onJudgmentModeChanged = { mode ->
                        val old = MainActivity.settings.judgmentMode
                        MainActivity.settings.judgmentMode = mode
                        if (MainActivity.settings.save(applicationContext)) {
                            judgmentMode.value = mode
                        } else {
                            MainActivity.settings.judgmentMode = old
                            Toast.makeText(this, R.string.settings_save_failed, Toast.LENGTH_LONG).show()
                        }
                    },
                    onNextOnRatingChanged = { isChecked ->
                        val old = MainActivity.settings.nextOnRating
                        MainActivity.settings.nextOnRating = isChecked
                        if (MainActivity.settings.save(applicationContext)) {
                            nextOnRating.value = isChecked
                        } else {
                            MainActivity.settings.nextOnRating = old
                            Toast.makeText(this, R.string.settings_save_failed, Toast.LENGTH_LONG).show()
                        }
                    },
                    onHideBelowRatingChanged = { cutoff ->
                        val old = MainActivity.settings.hideBelowRating
                        MainActivity.settings.hideBelowRating = cutoff
                        if (MainActivity.settings.save(applicationContext)) {
                            hideBelowRating.value = cutoff
                        } else {
                            MainActivity.settings.hideBelowRating = old
                            Toast.makeText(this, R.string.settings_save_failed, Toast.LENGTH_LONG).show()
                        }
                    },
                    onDefaultSortChanged = { sort ->
                        val old = MainActivity.settings.defaultSort
                        MainActivity.settings.defaultSort = sort
                        if (MainActivity.settings.save(applicationContext)) {
                            defaultSort.value = sort
                        } else {
                            MainActivity.settings.defaultSort = old
                            Toast.makeText(this, R.string.settings_save_failed, Toast.LENGTH_LONG).show()
                        }
                    },
                    onBack = { finish() },
                    onDatabase = {
                        startActivity(Intent(this, DatabaseActivity::class.java))
                    },
                    onBackup = {
                        startActivity(Intent(this, BackupActivity::class.java))
                    }
                )
                messageDialog.value?.let { MessageDialog(it) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (MainActivity.restoreNeedsReload.value && !MainActivity.restoreInProgress.value) {
            try {
                MainActivity.reloadData(applicationContext)
                MainActivity.restoreNeedsReload.value = false
            } catch (e: Exception) {
                messageDialog.value = MessageDialogRequest(
                    title = getString(R.string.backup_error_title),
                    message = e.localizedMessage,
                    confirmLabel = getString(android.R.string.ok),
                    onConfirm = { finish() },
                    onDismissRequest = { finish() },
                    properties = DialogProperties(
                        dismissOnBackPress = false,
                        dismissOnClickOutside = false
                    )
                )
                return
            }
        }
        nextOnRating.value = MainActivity.settings.nextOnRating
        judgmentMode.value = MainActivity.settings.judgmentMode
        hideBelowRating.value = MainActivity.settings.hideBelowRating
        defaultSort.value = MainActivity.settings.defaultSort
    }
}
