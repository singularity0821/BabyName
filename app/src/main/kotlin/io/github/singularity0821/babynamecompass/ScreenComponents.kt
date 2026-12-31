/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

internal data class MessageDialogRequest(
    val title: String,
    val message: String?,
    val confirmLabel: String,
    val onConfirm: () -> Unit,
    val onDismissRequest: () -> Unit,
    val properties: DialogProperties = DialogProperties()
)

@Composable
internal fun AppSurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        content = content
    )
}

@Composable
internal fun AppDialog(
    title: String,
    message: String? = null,
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: (@Composable ColumnScope.() -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        properties = properties,
        title = { Text(title) },
        text = if (message == null && content == null) null else {
            {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    message?.let { Text(it) }
                    content?.invoke(this)
                }
            }
        },
        confirmButton = confirmButton,
        dismissButton = dismissButton
    )
}

@Composable
internal fun MessageDialog(request: MessageDialogRequest) {
    AppDialog(
        title = request.title,
        message = request.message,
        onDismissRequest = request.onDismissRequest,
        properties = request.properties,
        confirmButton = {
            TextButton(onClick = request.onConfirm) {
                Text(request.confirmLabel)
            }
        }
    )
}

@Composable
internal fun DestructiveConfirmationDialog(
    title: String,
    message: String? = null,
    confirmLabel: String,
    cancelLabel: String? = null,
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
    content: (@Composable ColumnScope.() -> Unit)? = null,
    dismissActions: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties()
) {
    AppDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        message = message,
        properties = properties,
        content = content,
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = confirmEnabled,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            if (dismissActions != null) {
                dismissActions()
            } else if (cancelLabel != null) {
                TextButton(onClick = onDismissRequest) {
                    Text(cancelLabel)
                }
            }
        }
    )
}

@Composable
internal fun AppBarTitle(title: String, maxLines: Int = Int.MAX_VALUE) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppLoadingIndicator(modifier: Modifier = Modifier) {
    val loadingDescription = stringResource(R.string.loading)
    LoadingIndicator(
        modifier = modifier.semantics {
            contentDescription = loadingDescription
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GenderSegmentedButtonRow(
    selection: BabyNameProject.GenderSelection,
    onSelectionChange: (BabyNameProject.GenderSelection) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = listOf(
        BabyNameProject.GenderSelection.ALL to R.string.gender_all,
        BabyNameProject.GenderSelection.MALE to R.string.gender_male,
        BabyNameProject.GenderSelection.FEMALE to R.string.gender_female,
        BabyNameProject.GenderSelection.NEUTRAL to R.string.gender_neutral
    )
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (gender, label) ->
            SegmentedButton(
                selected = selection == gender,
                onClick = { onSelectionChange(gender) },
                shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = options.size
                ),
                modifier = Modifier.weight(1f),
                label = {
                    Text(
                        text = stringResource(label),
                        maxLines = 1,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            )
        }
    }
}
