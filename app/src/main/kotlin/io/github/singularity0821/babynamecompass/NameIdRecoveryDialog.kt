/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

internal data class NameIdRecoveryLayoutChoice(
    val activity: AppCompatActivity,
    val filename: String,
    val project: BabyNameProject,
    val beforeReload: List<String>,
    val afterReload: List<String>,
    val target: List<String>,
    val originalSha256: String,
    val onFinished: (BabyNameProject?) -> Unit
)

internal data class NameIdRecoveryConfirmation(
    val activity: AppCompatActivity,
    val filename: String,
    val project: BabyNameProject,
    val source: List<String>,
    val target: List<String>,
    val before: List<String>,
    val legacy: List<String>,
    val selectedLayout: String,
    val originalSha256: String,
    val onFinished: (BabyNameProject?) -> Unit,
    val onChooseAgain: () -> Unit
)

@Composable
internal fun NameIdRecoveryLayoutDialog(
    choice: NameIdRecoveryLayoutChoice,
    onPreview: (NameIdRecoveryConfirmation) -> Unit,
    onChooseAgain: () -> Unit,
    onFinished: (BabyNameProject?) -> Unit
) {
    val title = stringResource(
        R.string.recovery_title,
        choice.project.getDisplayTitle(choice.activity)
    )

    fun preview(source: List<String>, selectedLayout: String) {
        onPreview(
            NameIdRecoveryConfirmation(
                choice.activity,
                choice.filename,
                choice.project,
                source,
                choice.target,
                choice.beforeReload,
                choice.afterReload,
                selectedLayout,
                choice.originalSha256,
                choice.onFinished,
                onChooseAgain
            )
        )
    }

    AppDialog(
        title = title,
        message = stringResource(R.string.recovery_choose_layout),
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = { preview(choice.beforeReload, "beforeReload") }) {
                    Text(stringResource(R.string.recovery_before_reload))
                }
                TextButton(onClick = { preview(choice.afterReload, "afterReload") }) {
                    Text(stringResource(R.string.recovery_after_reload))
                }
                TextButton(onClick = { onFinished(null) }) {
                    Text(stringResource(R.string.recovery_defer))
                }
            }
        }
    )
}

@Composable
internal fun NameIdRecoveryPreviewDialog(
    request: NameIdRecoveryConfirmation,
    onChooseAgain: () -> Unit,
    onFinished: (BabyNameProject?) -> Unit
) {
    val context = LocalContext.current
    val preview = remember(request) {
        previewNameIdRecovery(
            request.project,
            request.source,
            request.target,
            unknownName = { context.getString(R.string.recovery_unknown_id, it) },
            candidateRow = { id, name, score ->
                context.getString(R.string.recovery_candidate, id, name, score)
            }
        )
    }

    DestructiveConfirmationDialog(
        title = stringResource(R.string.recovery_preview_title),
        confirmLabel = stringResource(R.string.recovery_confirm),
        confirmEnabled = preview.canRecover,
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        onConfirm = {
            val recovered = try {
                saveRecoveredProject(
                    request.activity,
                    request.filename,
                    request.project,
                    request.source,
                    request.before,
                    request.legacy,
                    request.selectedLayout,
                    request.target,
                    request.originalSha256
                )
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    context.getString(R.string.recovery_save_failed, e.localizedMessage),
                    Toast.LENGTH_LONG
                ).show()
                return@DestructiveConfirmationDialog
            }
            onFinished(recovered)
        },
        dismissActions = {
            Row {
                TextButton(onClick = onChooseAgain) {
                    Text(stringResource(R.string.recovery_choose_again))
                }
                TextButton(onClick = { onFinished(null) }) {
                    Text(stringResource(R.string.recovery_defer))
                }
            }
        },
        content = {
            Text(
                stringResource(
                    if (preview.canRecover) R.string.recovery_preview_intro else R.string.recovery_invalid
                )
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)
            ) {
                items(preview.rows) { row ->
                    Text(
                        text = row,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    )
                }
            }
        }
    )
}
