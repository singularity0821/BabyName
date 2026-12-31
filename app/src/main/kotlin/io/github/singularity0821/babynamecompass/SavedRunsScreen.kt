/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.singularity0821.babynamecompass.ui.theme.BabyNameTheme

internal enum class NameReviewMode {
    SCROLL,
    FLIP
}

private data class SavedRunItem(
    val project: BabyNameProject,
    val summary: SavedRunSummary
)

private enum class HomeRunType(val labelResource: Int) {
    ALL(R.string.saved_runs_type_all),
    PERSONAL(R.string.saved_runs_type_personal),
    SHARED(R.string.saved_runs_type_shared)
}

private data class HomeRunItem(
    val savedRun: SavedRunItem?,
    val sharedSession: SharedRunSession?
) {
    val key: String
        get() = sharedSession?.id ?: requireNotNull(savedRun).project.iD

    fun matches(
        query: String,
        filter: SavedRunFilter,
        type: HomeRunType
    ): Boolean {
        val matchesType = when (type) {
            HomeRunType.ALL -> true
            HomeRunType.PERSONAL -> sharedSession == null
            HomeRunType.SHARED -> sharedSession != null
        }
        if (!matchesType) return false

        val isRated = sharedSession?.localState?.finished
            ?: savedRun?.summary?.isRated
            ?: false
        val matchesFilter = when (filter) {
            SavedRunFilter.ALL -> true
            SavedRunFilter.IN_PROGRESS -> !isRated
            SavedRunFilter.RATED -> isRated
        }
        if (!matchesFilter) return false

        val normalizedQuery = query.trim().lowercase()
        if (normalizedQuery.isEmpty()) return true
        val searchableText = sharedSession?.manifest?.title
            ?: savedRun?.summary?.let { "${it.title} ${it.criteria} ${it.bestName.orEmpty()}" }
            .orEmpty()
        return normalizedQuery in searchableText.lowercase()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavedRunsScreen(
    projects: List<BabyNameProject>,
    projectRevision: Int,
    projectsLoaded: Boolean,
    sharedRuns: List<SharedRunSession>,
    onReviewNames: (BabyNameProject) -> Unit,
    onEditFilters: (BabyNameProject) -> Unit,
    onClone: (BabyNameProject) -> Unit,
    onResetScores: (BabyNameProject) -> Unit,
    onDelete: (BabyNameProject) -> Unit,
    onShowTopNames: (BabyNameProject, SharedRunSession?) -> Unit,
    onCompareTogether: (BabyNameProject) -> Unit,
    onReviewSharedRun: (SharedRunSession) -> Unit,
    onSharedRuns: () -> Unit,
    onOpenSharedRun: (SharedRunSession) -> Unit,
    onNewRun: () -> Unit,
    onSettings: () -> Unit,
    onBackup: () -> Unit,
    onAbout: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var selectedFilterName by rememberSaveable { mutableStateOf(SavedRunFilter.ALL.name) }
    var selectedTypeName by rememberSaveable { mutableStateOf(HomeRunType.ALL.name) }
    var typeMenuExpanded by remember { mutableStateOf(false) }
    var appMenuExpanded by remember { mutableStateOf(false) }
    val selectedFilter = SavedRunFilter.valueOf(selectedFilterName)
    val selectedType = HomeRunType.valueOf(selectedTypeName)

    val homeRuns = remember(projectRevision, projectsLoaded, context, sharedRuns) {
        val savedRunsById = projects.associate { project ->
            project.iD to SavedRunItem(project, project.toSavedRunSummary(context))
        }
        val sharedProjectIds = sharedRuns.mapNotNull { it.sourceProjectId }.toSet()
        buildList {
            sharedRuns.sortedByDescending { it.manifest.createdAtMillis }
                .distinctBy { it.sourceProjectId ?: it.id }
                .forEach { session ->
                add(HomeRunItem(savedRunsById[session.sourceProjectId], session))
            }
            savedRunsById.values
                .filterNot { it.project.iD in sharedProjectIds }
                .forEach { add(HomeRunItem(it, null)) }
        }
    }
    val visibleRuns = remember(homeRuns, searchQuery, selectedFilter, selectedType) {
        homeRuns.filter { it.matches(searchQuery, selectedFilter, selectedType) }
    }

    BabyNameTheme {
        Scaffold(
            modifier = Modifier.imePadding(),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(40.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = colorResource(R.color.launcher_icon_background)
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_foreground),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize().testTag("homeAppIcon")
                                )
                            }
                            Column {
                                AppBarTitle(stringResource(R.string.app_name), maxLines = 1)
                                Text(
                                    text = stringResource(R.string.saved_runs_title),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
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
            floatingActionButtonPosition = FabPosition.End,
            floatingActionButton = {
                if (projectsLoaded && homeRuns.isNotEmpty()) {
                    HomeActionToolbar(
                        onNewRun = onNewRun,
                        onSharedRuns = onSharedRuns
                    )
                }
            }
        ) { contentPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(horizontal = 18.dp)
                    .testTag("homeContent"),
                contentPadding = PaddingValues(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "home-search") {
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
                            }
                            .testTag("homeSearch"),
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
                        } else if (homeRuns.isEmpty()) {
                            EmptyRunsMessage(
                                message = stringResource(R.string.saved_runs_empty),
                                description = stringResource(R.string.saved_runs_empty_description),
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
                                items(visibleRuns, key = { it.key }) { run ->
                                    val title = run.sharedSession?.manifest?.title
                                        ?: requireNotNull(run.savedRun).summary.title
                                    val totalNames = run.sharedSession?.manifest?.candidates?.size
                                        ?: requireNotNull(run.savedRun).summary.totalNames
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                searchActive = false
                                                run.sharedSession?.let(onReviewSharedRun)
                                                    ?: run.savedRun?.let { onReviewNames(it.project) }
                                            }
                                            .testTag("savedRunSearchResult-${run.key}")
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                title,
                                                style = MaterialTheme.typography.bodyLarge
                                            )
                                            if (run.sharedSession != null) {
                                                SharedRunMarker(
                                                    Modifier.testTag("savedRunSearchSharedBadge-${run.key}")
                                                )
                                            }
                                            Text(
                                                pluralStringResource(
                                                    R.plurals.saved_runs_name_count,
                                                    totalNames,
                                                    totalNames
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
                }

                if (homeRuns.isNotEmpty() || sharedRuns.isEmpty()) {
                    item(key = "home-local-filters") {
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 6.dp)
                        ) {
                            SavedRunFilter.entries.forEachIndexed { index, filter ->
                                val count = homeRuns.count { it.matches("", filter, selectedType) }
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
                    }

                    item(key = "home-local-heading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.saved_runs_section_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (homeRuns.isNotEmpty()) {
                                    Box {
                                        TextButton(
                                            onClick = { typeMenuExpanded = true },
                                            modifier = Modifier
                                                .testTag("homeRunTypeFilter")
                                                .semantics {
                                                    contentDescription = context.getString(
                                                        R.string.saved_runs_type_filter,
                                                        context.getString(selectedType.labelResource)
                                                    )
                                                },
                                            contentPadding = PaddingValues(
                                                horizontal = 6.dp,
                                                vertical = 0.dp
                                            )
                                        ) {
                                            Text(
                                                stringResource(selectedType.labelResource),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.width(1.dp))
                                            Text("▾", style = MaterialTheme.typography.labelLarge)
                                        }
                                        DropdownMenu(
                                            expanded = typeMenuExpanded,
                                            onDismissRequest = { typeMenuExpanded = false }
                                        ) {
                                            HomeRunType.entries.forEach { type ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(stringResource(type.labelResource))
                                                    },
                                                    modifier = Modifier.testTag(
                                                        "homeRunTypeOption-${type.name}"
                                                    ),
                                                    onClick = {
                                                        selectedTypeName = type.name
                                                        typeMenuExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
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
                        }
                    }

                    when {
                        !projectsLoaded -> item(key = "home-local-loading") {
                            val loadingDescription = stringResource(R.string.loading)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 180.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.semantics {
                                        contentDescription = loadingDescription
                                    }
                                )
                            }
                        }

                        homeRuns.isEmpty() -> item(key = "home-local-empty") {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                EmptyRunsMessage(
                                    message = stringResource(R.string.saved_runs_empty),
                                    description = stringResource(R.string.saved_runs_empty_description),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp)
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = onNewRun,
                                        modifier = Modifier.fillMaxWidth().testTag("emptyActionNewRun")
                                    ) {
                                        Text(stringResource(R.string.saved_runs_new_run))
                                    }
                                    FilledTonalButton(
                                        onClick = onSharedRuns,
                                        modifier = Modifier.fillMaxWidth().testTag("emptyActionSharedRuns")
                                    ) {
                                        Text(stringResource(R.string.shared_run_compare))
                                    }
                                }
                            }
                        }

                        visibleRuns.isEmpty() -> item(key = "home-local-no-match") {
                            EmptyRunsMessage(
                                message = stringResource(R.string.saved_runs_no_match),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp)
                            )
                        }

                        else -> items(visibleRuns, key = { it.key }) { entry ->
                            val session = entry.sharedSession
                            val savedRun = entry.savedRun
                            when {
                                session != null && savedRun != null -> SavedRunCard(
                                    run = savedRun,
                                    sharedSession = session,
                                    onReviewNames = onReviewNames,
                                    onReviewSharedRun = onReviewSharedRun,
                                    onOpenSharedRun = onOpenSharedRun,
                                    onEditFilters = onEditFilters,
                                    onClone = onClone,
                                    onResetScores = onResetScores,
                                    onDelete = onDelete,
                                    onShowTopNames = onShowTopNames,
                                    onCompareTogether = onCompareTogether,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                session != null -> SharedRunCard(
                                    session = session,
                                    onReviewSharedRun = onReviewSharedRun,
                                    onOpenSharedRun = onOpenSharedRun
                                )

                                savedRun != null -> SavedRunCard(
                                    run = savedRun,
                                    onReviewNames = onReviewNames,
                                    onReviewSharedRun = onReviewSharedRun,
                                    onOpenSharedRun = onOpenSharedRun,
                                    onEditFilters = onEditFilters,
                                    onClone = onClone,
                                    onResetScores = onResetScores,
                                    onDelete = onDelete,
                                    onShowTopNames = onShowTopNames,
                                    onCompareTogether = onCompareTogether,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedRunCard(
    session: SharedRunSession,
    onReviewSharedRun: (SharedRunSession) -> Unit,
    onOpenSharedRun: (SharedRunSession) -> Unit
) {
    val (rated, total) = session.progress(session.localParticipantId)
    val status = sharedRunStatus(session)
    val secondaryLabel = if (session.partnerState == null) {
        R.string.shared_runs_home_invite_partner
    } else {
        R.string.shared_runs_home_sync_partner
    }
    val secondaryShortLabel = if (session.partnerState == null) {
        R.string.shared_runs_home_invite_partner_compact
    } else {
        R.string.shared_runs_home_sync_partner_compact
    }

    AppSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sharedRunCard-${session.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                session.manifest.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            SharedRunMarker(
                Modifier
                    .padding(top = 2.dp)
                    .testTag("sharedRunBadge-${session.id}")
            )
            RunProgressSummary(
                nameCount = total,
                progressLabel = stringResource(R.string.shared_run_progress, rated, total),
                nameCountTag = "sharedRunNameCount-${session.id}",
                progressTag = "sharedRunProgress-${session.id}"
            )
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else rated.toFloat() / total },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 6.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant
            )
            status?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            RunCardActions(
                reviewTag = "sharedRunReview-${session.id}",
                secondaryTag = "sharedRunSync-${session.id}",
                secondaryIsSync = session.partnerState != null,
                secondaryLabel = secondaryShortLabel,
                secondaryDescription = secondaryLabel,
                onReview = { onReviewSharedRun(session) },
                onSecondary = { onOpenSharedRun(session) },
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun sharedRunStatus(session: SharedRunSession): String? {
    val partnerState = session.partnerState
    return when {
        partnerState == null -> null
        session.readyForResults() -> stringResource(R.string.shared_runs_home_ready)
        session.localState.finished -> stringResource(R.string.shared_runs_home_waiting_partner)
        partnerState.finished -> stringResource(R.string.shared_runs_home_partner_finished)
        else -> stringResource(R.string.shared_runs_home_continue_rating)
    }
}

@Composable
private fun RunProgressSummary(
    nameCount: Int,
    progressLabel: String,
    nameCountTag: String,
    progressTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = pluralStringResource(R.plurals.saved_runs_name_count, nameCount, nameCount),
            modifier = Modifier.testTag(nameCountTag),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = progressLabel,
            modifier = Modifier.testTag(progressTag),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun RunCardActions(
    reviewTag: String,
    secondaryTag: String,
    secondaryIsSync: Boolean,
    secondaryLabel: Int,
    secondaryDescription: Int,
    onReview: () -> Unit,
    onSecondary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reviewDescription = stringResource(R.string.saved_runs_review_names)
    val secondaryDescriptionText = stringResource(secondaryDescription)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onReview,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag(reviewTag),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
            shape = RoundedCornerShape(13.dp)
        ) {
            Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.saved_runs_review_names_compact),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics {
                    contentDescription = reviewDescription
                }
            )
        }
        FilledTonalButton(
            onClick = onSecondary,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag(secondaryTag),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
            shape = RoundedCornerShape(13.dp)
        ) {
            if (secondaryIsSync) {
                Icon(
                    painterResource(R.drawable.ic_sync),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp).testTag("$secondaryTag-icon")
                )
            } else {
                Icon(
                    Icons.Filled.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp).testTag("$secondaryTag-icon")
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(secondaryLabel),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics {
                    contentDescription = secondaryDescriptionText
                }
            )
        }
    }
}

@Composable
private fun SharedRunMarker(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Share,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            stringResource(R.string.saved_runs_shared_badge),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun HomeActionToolbar(
    onNewRun: () -> Unit,
    onSharedRuns: () -> Unit
) {
    val newRunDescription = stringResource(R.string.saved_runs_new_run)
    val sharedRunDescription = stringResource(R.string.shared_run_compare)
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FloatingActionButton(
            onClick = onNewRun,
            modifier = Modifier
                .testTag("homeActionNewRun")
                .semantics { contentDescription = newRunDescription }
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
        }
        IconButton(
            onClick = onSharedRuns,
            modifier = Modifier
                .size(56.dp)
                .testTag("homeActionSharedRuns")
                .semantics { contentDescription = sharedRunDescription }
        ) {
            Icon(Icons.Filled.Share, contentDescription = null)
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
    onShowTopNames: (BabyNameProject, SharedRunSession?) -> Unit,
    onCompareTogether: (BabyNameProject) -> Unit,
    sharedSession: SharedRunSession? = null,
    onReviewSharedRun: (SharedRunSession) -> Unit = {},
    onOpenSharedRun: (SharedRunSession) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var runMenuExpanded by remember(run.project.iD) { mutableStateOf(false) }
    val project = run.project
    val summary = run.summary
    val nameCount = sharedSession?.manifest?.candidates?.size ?: summary.totalNames
    val ratedCount = sharedSession?.localState?.ratedCount ?: summary.ratedNames
    val ratedPercent = if (nameCount == 0) 0 else (ratedCount * 100) / nameCount
    val progressLabel = if (sharedSession != null) {
        stringResource(R.string.shared_run_progress, ratedCount, nameCount)
    } else if (summary.isRated) {
        stringResource(R.string.saved_runs_all_rated)
    } else {
        stringResource(R.string.saved_runs_rated_percent, ratedPercent)
    }
    val sharedStatus = if (sharedSession == null) null else sharedRunStatus(sharedSession)
    val sharedSecondaryLabel = if (sharedSession?.partnerState == null) {
        R.string.shared_runs_home_invite_partner
    } else {
        R.string.shared_runs_home_sync_partner
    }
    val sharedSecondaryShortLabel = if (sharedSession?.partnerState == null) {
        R.string.shared_runs_home_invite_partner_compact
    } else {
        R.string.shared_runs_home_sync_partner_compact
    }

    AppSurfaceCard(
        modifier = modifier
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
                    if (sharedSession != null) {
                        SharedRunMarker(
                            Modifier
                                .padding(top = 2.dp)
                                .testTag("savedRunSharedBadge-${project.iD}")
                        )
                    }
                    SavedRunCriteria(
                        criteria = summary.criteriaItems,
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
                                onShowTopNames(project, sharedSession)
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

            RunProgressSummary(
                nameCount = nameCount,
                progressLabel = progressLabel,
                nameCountTag = "savedRunNameCount-${project.iD}",
                progressTag = "savedRunProgress-${project.iD}",
                modifier = Modifier.padding(top = 12.dp, bottom = 10.dp)
            )
            LinearProgressIndicator(
                progress = { ratedPercent / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 6.dp)
                    .testTag("savedRunProgressBar-${project.iD}"),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant
            )
            sharedStatus?.let {
                Text(
                    text = it,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (sharedSession == null && summary.bestName != null) {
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

            RunCardActions(
                reviewTag = "savedRunReview-${project.iD}",
                secondaryTag = if (sharedSession == null) {
                    "savedRunCompare-${project.iD}"
                } else {
                    "savedRunSync-${project.iD}"
                },
                secondaryIsSync = sharedSession?.partnerState != null,
                secondaryLabel = if (sharedSession == null) {
                    R.string.shared_run_compare_compact
                } else {
                    sharedSecondaryShortLabel
                },
                secondaryDescription = if (sharedSession == null) {
                    R.string.shared_run_compare
                } else {
                    sharedSecondaryLabel
                },
                onReview = {
                    if (sharedSession == null) onReviewNames(project)
                    else onReviewSharedRun(sharedSession)
                },
                onSecondary = {
                    if (sharedSession == null) onCompareTogether(project)
                    else onOpenSharedRun(sharedSession)
                },
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun SavedRunCriteria(
    criteria: List<String>,
    runId: String,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable(runId, criteria) { mutableStateOf(false) }
    if (criteria.isEmpty()) return
    val criteriaContentInset = 4.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .offset(x = -criteriaContentInset)
            .testTag("savedRunCriteria-$runId")
    ) {
        TextButton(
            onClick = { expanded = !expanded },
            contentPadding = PaddingValues(horizontal = criteriaContentInset, vertical = 0.dp)
        ) {
            Text(
                text = stringResource(
                    if (expanded) {
                        R.string.saved_runs_collapse_criteria
                    } else {
                        R.string.saved_runs_expand_criteria
                    }
                ),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                modifier = Modifier.testTag("savedRunCriteriaToggleText-$runId")
            )
        }
        if (expanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                criteria.forEachIndexed { index, item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("savedRunCriteriaItem-$runId-$index")
                    ) {
                        Text(
                            text = item,
                            modifier = Modifier
                                .padding(horizontal = criteriaContentInset, vertical = 6.dp)
                                .fillMaxWidth()
                                .testTag("savedRunCriteriaItemText-$runId-$index"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyRunsMessage(
    message: String,
    modifier: Modifier = Modifier,
    description: String? = null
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
    val criteriaItems = if (this.title.isNullOrBlank()) {
        emptyList()
    } else {
        BabyNameProject.buildRunTitleParts(
            context,
            genderSelection,
            originsSelection,
            originsSelectionLogic,
            pattern.toString(),
            includeNeutralNames,
            namePatternFilters ?: NamePatternFilters.fromLegacyPattern(pattern.toString())
        )
    }
    val criteria = criteriaItems.joinToString(" · ")

    return SavedRunSummary(
        title = title,
        criteria = criteria,
        totalNames = nexts.size,
        ratedNames = reviewedNamesCount(nexts, scores),
        bestName = if (MainActivity.database.isLoaded) getBest(MainActivity.settings.judgmentMode)?.name else null,
        criteriaItems = criteriaItems
    )
}
