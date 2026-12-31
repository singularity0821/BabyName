/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun OriginTreePicker(
    origins: List<String>,
    selectedOrigins: Set<String>,
    onSelectedOriginsChange: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 280.dp
) {
    val context = LocalContext.current
    val groups = remember(origins) { buildOriginGroups(origins) }
    var expandedGroups by remember(groups) { mutableStateOf(emptySet<OriginGroupKey>()) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .verticalScroll(rememberScrollState())
    ) {
        groups.forEach { group ->
            if (group.origins.size == 1 && group.key != OriginGroupKey.NORTH_AMERICA) {
                val origin = group.origins.single()
                OriginItemRow(
                    label = Origins.getLocaleOriginName(context, origin),
                    checked = origin in selectedOrigins,
                    startIndent = 0.dp,
                    labelStartPadding = 0.dp,
                    onCheckedChange = { selected ->
                        onSelectedOriginsChange(
                            if (selected) selectedOrigins + origin
                            else selectedOrigins - origin
                        )
                    }
                )
            } else {
                val state = when (originGroupCheckState(selectedOrigins, group.origins)) {
                    OriginGroupCheckState.UNCHECKED -> ToggleableState.Off
                    OriginGroupCheckState.INDETERMINATE -> ToggleableState.Indeterminate
                    OriginGroupCheckState.CHECKED -> ToggleableState.On
                }
                val expanded = group.key in expandedGroups
                val label = stringResource(group.key.labelRes)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TriStateCheckbox(
                        state = state,
                        onClick = {
                            onSelectedOriginsChange(toggleOriginGroup(selectedOrigins, group.origins))
                        },
                        modifier = Modifier.semantics {
                            contentDescription = label
                        }
                    )
                    Text(
                        text = label,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(role = Role.Checkbox) {
                                onSelectedOriginsChange(toggleOriginGroup(selectedOrigins, group.origins))
                            },
                        style = MaterialTheme.typography.titleSmall
                    )
                    val expandDescription = stringResource(
                        if (expanded) R.string.origin_group_collapse else R.string.origin_group_expand,
                        label
                    )
                    IconButton(
                        onClick = {
                            expandedGroups = if (expanded) {
                                expandedGroups - group.key
                            } else {
                                expandedGroups + group.key
                            }
                        },
                        modifier = Modifier.semantics {
                            contentDescription = expandDescription
                        }
                    ) {
                        Text(
                            text = "›",
                            modifier = Modifier.rotate(if (expanded) 90f else 0f),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                if (expanded) {
                    group.origins.forEach { origin ->
                        OriginItemRow(
                            label = Origins.getLocaleOriginName(context, origin),
                            checked = origin in selectedOrigins,
                            startIndent = 20.dp,
                            labelStartPadding = 8.dp,
                            onCheckedChange = { selected ->
                                onSelectedOriginsChange(
                                    if (selected) selectedOrigins + origin
                                    else selectedOrigins - origin
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OriginItemRow(
    label: String,
    checked: Boolean,
    startIndent: Dp,
    labelStartPadding: Dp,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = startIndent)
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = onCheckedChange
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(
            text = label,
            modifier = Modifier.padding(start = labelStartPadding),
            style = MaterialTheme.typography.bodyLarge
        )
    }
}
