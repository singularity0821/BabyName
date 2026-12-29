/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.hnit.babyname.ui.theme.BabyNameTheme

internal enum class NameReviewMode {
    SCROLL,
    FLIP
}

private data class SavedRunItem(
    val project: BabyNameProject,
    val summary: SavedRunSummary
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavedRunsScreen(
    projects: List<BabyNameProject>,
    projectRevision: Int,
    projectsLoaded: Boolean,
    onReviewNames: (BabyNameProject) -> Unit,
    onEditFilters: (BabyNameProject) -> Unit,
    onClone: (BabyNameProject) -> Unit,
    onResetScores: (BabyNameProject) -> Unit,
    onDelete: (BabyNameProject) -> Unit,
    onShowTopNames: (BabyNameProject) -> Unit,
    onNewRun: () -> Unit,
    onSettings: () -> Unit,
    onBackup: () -> Unit,
    onAbout: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var selectedFilterName by rememberSaveable { mutableStateOf(SavedRunFilter.ALL.name) }
    var appMenuExpanded by remember { mutableStateOf(false) }
    val selectedFilter = SavedRunFilter.valueOf(selectedFilterName)

    val runs = remember(projectRevision, projectsLoaded, context) {
        projects.map { project ->
            SavedRunItem(project, project.toSavedRunSummary(context))
        }
    }
    val visibleRuns = remember(runs, searchQuery, selectedFilter) {
        runs.filter { it.summary.matches(searchQuery, selectedFilter) }
    }

    BabyNameTheme {
        Scaffold(
            modifier = Modifier.imePadding(),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.saved_runs_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = stringResource(R.string.saved_runs_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        Box {
                            IconButton(
                                onClick = { appMenuExpanded = true },
                                modifier = Modifier.semantics {
                                    contentDescription =
                                        context.getString(R.string.saved_runs_app_menu)
                                }
                            ) {
                                Text(
                                    text = "⋮",
                                    fontSize = 24.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                            DropdownMenu(
                                expanded = appMenuExpanded,
                                onDismissRequest = { appMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_settings)) },
                                    onClick = {
                                        appMenuExpanded = false
                                        onSettings()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_backup_restore)) },
                                    onClick = {
                                        appMenuExpanded = false
                                        onBackup()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_about)) },
                                    onClick = {
                                        appMenuExpanded = false
                                        onAbout()
                                    }
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!projectsLoaded || runs.isNotEmpty()) {
                    Button(
                        onClick = onNewRun,
                        modifier = Modifier
                            .navigationBarsPadding()
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(17.dp)
                    ) {
                        Text(stringResource(R.string.saved_runs_new_run))
                    }
                }
            }
        ) { contentPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(horizontal = 18.dp)
            ) {
                DockedSearchBar(
                    inputField = {
                        SearchBarDefaults.InputField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onSearch = { searchActive = false },
                            expanded = searchActive,
                            onExpandedChange = { searchActive = it },
                            placeholder = {
                                Text(stringResource(R.string.saved_runs_search))
                            },
                            leadingIcon = {
                                Text(
                                    text = "⌕",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 22.sp
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            searchQuery = ""
                                            searchActive = false
                                        }
                                    ) {
                                        Text("×", fontSize = 22.sp)
                                    }
                                }
                            }
                        )
                    },
                    expanded = searchActive,
                    onExpandedChange = { searchActive = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .semantics {
                            contentDescription =
                                context.getString(R.string.saved_runs_search)
                        },
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp
                ) {
                    if (!projectsLoaded) {
                        Box(
                            modifier = Modifier.heightIn(min = 180.dp).fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else if (runs.isEmpty()) {
                        EmptyRunsMessage(
                            message = stringResource(R.string.saved_runs_empty),
                            description = stringResource(R.string.saved_runs_empty_description),
                            actionLabel = stringResource(R.string.saved_runs_new_run),
                            onAction = onNewRun,
                            modifier = Modifier.heightIn(min = 180.dp)
                        )
                    } else if (visibleRuns.isEmpty()) {
                        EmptyRunsMessage(
                            message = stringResource(R.string.saved_runs_no_match),
                            modifier = Modifier.heightIn(min = 180.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            items(visibleRuns, key = { it.project.iD }) { run ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            searchActive = false
                                            onReviewNames(run.project)
                                        }
                                        .testTag("savedRunSearchResult-${run.project.iD}")
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            run.summary.title,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            pluralStringResource(
                                                R.plurals.saved_runs_name_count,
                                                run.summary.totalNames,
                                                run.summary.totalNames
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "›",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (run != visibleRuns.last()) HorizontalDivider()
                            }
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 6.dp)
                ) {
                    SavedRunFilter.entries.forEachIndexed { index, filter ->
                        val count = when (filter) {
                            SavedRunFilter.ALL -> runs.size
                            SavedRunFilter.IN_PROGRESS -> runs.count { !it.summary.isRated }
                            SavedRunFilter.RATED -> runs.count { it.summary.isRated }
                        }
                        SegmentedButton(
                            selected = filter == selectedFilter,
                            onClick = { selectedFilterName = filter.name },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = SavedRunFilter.entries.size
                            ),
                            modifier = Modifier.testTag("savedRunFilter-${filter.name}"),
                            label = {
                                Text(
                                    "${stringResource(filter.labelResource)} $count",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.saved_runs_section_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = pluralStringResource(
                            R.plurals.saved_runs_run_count,
                            visibleRuns.size,
                            visibleRuns.size
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                when {
                    !projectsLoaded -> {
                        val loadingDescription = stringResource(R.string.loading)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.semantics {
                                    contentDescription = loadingDescription
                                }
                            )
                        }
                    }

                    runs.isEmpty() -> {
                        EmptyRunsMessage(
                            message = stringResource(R.string.saved_runs_empty),
                            description = stringResource(R.string.saved_runs_empty_description),
                            actionLabel = stringResource(R.string.saved_runs_new_run),
                            onAction = onNewRun,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    visibleRuns.isEmpty() -> {
                        EmptyRunsMessage(
                            message = stringResource(R.string.saved_runs_no_match),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    else -> {
                        SavedRunList(
                            runs = visibleRuns,
                            onReviewNames = onReviewNames,
                            onEditFilters = onEditFilters,
                            onClone = onClone,
                            onResetScores = onResetScores,
                            onDelete = onDelete,
                            onShowTopNames = onShowTopNames,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedRunList(
    runs: List<SavedRunItem>,
    onReviewNames: (BabyNameProject) -> Unit,
    onEditFilters: (BabyNameProject) -> Unit,
    onClone: (BabyNameProject) -> Unit,
    onResetScores: (BabyNameProject) -> Unit,
    onDelete: (BabyNameProject) -> Unit,
    onShowTopNames: (BabyNameProject) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(runs, key = { it.project.iD }) { run ->
            SavedRunCard(
                run = run,
                onReviewNames = onReviewNames,
                onEditFilters = onEditFilters,
                onClone = onClone,
                onResetScores = onResetScores,
                onDelete = onDelete,
                onShowTopNames = onShowTopNames
            )
        }
    }
}

@Composable
private fun SavedRunCard(
    run: SavedRunItem,
    onReviewNames: (BabyNameProject) -> Unit,
    onEditFilters: (BabyNameProject) -> Unit,
    onClone: (BabyNameProject) -> Unit,
    onResetScores: (BabyNameProject) -> Unit,
    onDelete: (BabyNameProject) -> Unit,
    onShowTopNames: (BabyNameProject) -> Unit
) {
    val context = LocalContext.current
    var runMenuExpanded by remember(run.project.iD) { mutableStateOf(false) }
    val project = run.project
    val summary = run.summary

    AppSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("savedRunCard-${project.iD}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.title,
                        modifier = Modifier.testTag("savedRunTitle-${project.iD}"),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    SavedRunCriteria(
                        criteria = summary.criteria,
                        runId = project.iD,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = { runMenuExpanded = true },
                        modifier = Modifier.semantics {
                            contentDescription = context.getString(
                                R.string.saved_runs_run_menu,
                                summary.title
                            )
                        }
                    ) {
                        Text(
                            text = "⋮",
                            fontSize = 22.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = runMenuExpanded,
                        onDismissRequest = { runMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.saved_runs_top_names)) },
                            onClick = {
                                runMenuExpanded = false
                                onShowTopNames(project)
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.testTag("savedRunTopNamesDivider")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.saved_runs_edit_filters)) },
                            onClick = {
                                runMenuExpanded = false
                                onEditFilters(project)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.saved_runs_clone)) },
                            onClick = {
                                runMenuExpanded = false
                                onClone(project)
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.testTag("savedRunDangerousActionsDivider")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.saved_runs_reset_scores)) },
                            onClick = {
                                runMenuExpanded = false
                                onResetScores(project)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.saved_runs_delete)) },
                            onClick = {
                                runMenuExpanded = false
                                onDelete(project)
                            }
                        )
                    }
                }
            }

            Text(
                text = pluralStringResource(
                    R.plurals.saved_runs_name_count,
                    summary.totalNames,
                    summary.totalNames
                ),
                modifier = Modifier.padding(top = 12.dp, bottom = 7.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            LinearProgressIndicator(
                progress = { summary.ratedPercent / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 6.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant
            )
            Text(
                text = if (summary.isRated) {
                    stringResource(R.string.saved_runs_all_rated)
                } else {
                    stringResource(R.string.saved_runs_rated_percent, summary.ratedPercent)
                },
                modifier = Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (summary.bestName != null) {
                Text(
                    text = stringResource(
                        R.string.saved_runs_best_match,
                        summary.bestName
                    ),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = { onReviewNames(project) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                shape = RoundedCornerShape(13.dp)
            ) {
                Text(stringResource(R.string.saved_runs_review_names))
            }
        }
    }
}

@Composable
private fun SavedRunCriteria(
    criteria: String,
    runId: String,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable(runId, criteria) { mutableStateOf(false) }
    var hasOverflow by remember(runId, criteria) { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = criteria.ifBlank { " " },
            modifier = Modifier
                .weight(1f)
                .testTag("savedRunCriteria-$runId"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 1,
            overflow = if (expanded) TextOverflow.Clip else TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (!expanded && hasOverflow != result.hasVisualOverflow) {
                    hasOverflow = result.hasVisualOverflow
                }
            }
        )
        if (hasOverflow || expanded) {
            TextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
            ) {
                Text(
                    text = stringResource(
                        if (expanded) {
                            R.string.saved_runs_collapse_criteria
                        } else {
                            R.string.saved_runs_expand_criteria
                        }
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun EmptyRunsMessage(
    message: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

private val SavedRunFilter.labelResource: Int
    get() = when (this) {
        SavedRunFilter.ALL -> R.string.saved_runs_filter_all
        SavedRunFilter.IN_PROGRESS -> R.string.saved_runs_filter_in_progress
        SavedRunFilter.RATED -> R.string.saved_runs_filter_rated
    }

private fun BabyNameProject.toSavedRunSummary(context: android.content.Context): SavedRunSummary {
    val title = getDisplayTitle(context)
    val criteria = if (this.title.isNullOrBlank()) {
        ""
    } else {
        BabyNameProject.buildRunTitle(
            context,
            genderSelection,
            originsSelection,
            originsSelectionLogic,
            pattern.toString(),
            includeNeutralNames,
            namePatternFilters ?: NamePatternFilters.fromLegacyPattern(pattern.toString())
        )
    }

    return SavedRunSummary(
        title = title,
        criteria = criteria,
        totalNames = nexts.size,
        ratedNames = reviewedNamesCount(nexts, scores),
        bestName = if (MainActivity.database.isLoaded) getBest(MainActivity.settings.judgmentMode)?.name else null
    )
}
