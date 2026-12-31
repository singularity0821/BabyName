/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

internal data class EditFormState(
    val title: String,
    val genderSelection: BabyNameProject.GenderSelection,
    val includeNeutralNames: Boolean,
    val selectedOrigins: List<String>,
    val originsLogic: BabyNameProject.OriginsLogic,
    val pattern: String,
    val namePatternFilters: NamePatternFilters?,
    val keepExistingNames: Boolean
)

private data class PatternInput(
    val pattern: Pattern?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditScreen(
    project: BabyNameProject,
    isNewProject: Boolean,
    origins: List<String>,
    existingTitles: List<String>,
    existingNexts: List<Int>,
    onCancel: () -> Unit,
    onSave: (EditFormState) -> Unit
) {
    val context = LocalContext.current
    val titleDateMillis = remember(project.iD) { System.currentTimeMillis() }
    var title by remember(project.iD) {
        mutableStateOf(
            if (isNewProject) {
                BabyNameProject.buildAutomaticRunTitle(
                    context,
                    project.genderSelection,
                    project.includeNeutralNames,
                    existingTitles,
                    titleDateMillis
                )
            } else {
                project.getDisplayTitle(context)
            }
        )
    }
    var hasCustomTitle by remember(project.iD) { mutableStateOf(!project.title.isNullOrBlank()) }
    var genderSelection by remember(project.iD) { mutableStateOf(project.genderSelection) }
    var includeNeutralNames by remember(project.iD) { mutableStateOf(project.includeNeutralNames) }
    var selectedOrigins by remember(project.iD) { mutableStateOf(project.originsSelection.toSet()) }
    var originsLogic by remember(project.iD) { mutableStateOf(project.originsSelectionLogic) }
    var patternText by remember(project.iD) { mutableStateOf(project.pattern.toString()) }
    var namePatternFilters by remember(project.iD) {
        mutableStateOf(
            project.namePatternFilters ?: NamePatternFilters.fromLegacyPattern(project.pattern.toString())
        )
    }
    var patternValid by remember(project.iD) { mutableStateOf(true) }
    var keepExistingNames by remember(project.iD) { mutableStateOf(true) }

    fun refreshGeneratedTitle() {
        if (!hasCustomTitle) {
            title = BabyNameProject.buildAutomaticRunTitle(
                context,
                genderSelection,
                includeNeutralNames,
                existingTitles,
                titleDateMillis
            )
        }
    }

    val patternInput = remember(patternText, patternValid) {
        if (!patternValid) {
            PatternInput(null)
        } else {
            try {
                PatternInput(Pattern.compile(patternText.trim()))
            } catch (_: PatternSyntaxException) {
                PatternInput(null)
            }
        }
    }
    val matchingNameIds = remember(
        genderSelection,
        includeNeutralNames,
        selectedOrigins,
        originsLogic,
        patternInput.pattern
    ) {
        patternInput.pattern?.let {
            findMatchingNameIds(
                genderSelection,
                includeNeutralNames,
                selectedOrigins,
                originsLogic,
                it
            )
        }
    }
    val matchingCount = matchingNameIds?.distinct()?.size

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    AppBarTitle(
                        stringResource(
                            if (isNewProject) R.string.create_run_title
                            else R.string.edit_run_title
                        )
                    )
                },
                navigationIcon = { BackButton(onClick = onCancel) }
            )
        },
        bottomBar = {
            Surface(shadowElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                    Button(
                        onClick = {
                            onSave(
                                EditFormState(
                                    title = title,
                                    genderSelection = genderSelection,
                                    includeNeutralNames = includeNeutralNames,
                                    selectedOrigins = origins.filter { it in selectedOrigins },
                                    originsLogic = originsLogic,
                                    pattern = patternText,
                                    namePatternFilters = namePatternFilters,
                                    keepExistingNames = keepExistingNames
                                )
                            )
                        },
                        enabled = title.isNotBlank() && patternValid,
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Text(stringResource(R.string.save_changes))
                    }
                }
            }
        }
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                stringResource(
                    if (isNewProject) R.string.create_run_intro
                    else R.string.edit_run_intro
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        hasCustomTitle = true
                    },
                    label = { Text(stringResource(R.string.run_name)) },
                    singleLine = true,
                    isError = title.isBlank(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (title.isBlank()) {
                    Text(
                        stringResource(R.string.run_name_required),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    matchingCount?.let { context.getString(R.string.names_counter, it) }
                        ?: stringResource(R.string.name_filter_results_unavailable),
                    style = MaterialTheme.typography.labelLarge,
                color = if (matchingCount != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(stringResource(R.string.genre))
                GenderSegmentedButtonRow(
                    selection = genderSelection,
                    onSelectionChange = { selection ->
                        genderSelection = selection
                        if (selection == BabyNameProject.GenderSelection.ALL ||
                            selection == BabyNameProject.GenderSelection.NEUTRAL
                        ) {
                            includeNeutralNames = false
                        }
                        refreshGeneratedTitle()
                    }
                )
                if (genderSelection == BabyNameProject.GenderSelection.MALE ||
                    genderSelection == BabyNameProject.GenderSelection.FEMALE
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = includeNeutralNames,
                                role = Role.Checkbox,
                                onValueChange = {
                                    includeNeutralNames = it
                                    refreshGeneratedTitle()
                                }
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = includeNeutralNames, onCheckedChange = null)
                        Column(modifier = Modifier.padding(start = 8.dp)) {
                            Text(
                                stringResource(R.string.include_neutral_names),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                stringResource(R.string.include_neutral_names_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(stringResource(R.string.origins))
                Text(
                    stringResource(R.string.origins_logic_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    OriginLogicChoice(
                        label = stringResource(R.string.separator_or).uppercase(),
                        selected = originsLogic == BabyNameProject.OriginsLogic.OR,
                        onClick = {
                            originsLogic = BabyNameProject.OriginsLogic.OR
                            refreshGeneratedTitle()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    OriginLogicChoice(
                        label = stringResource(R.string.separator_and).uppercase(),
                        selected = originsLogic == BabyNameProject.OriginsLogic.AND,
                        onClick = {
                            originsLogic = BabyNameProject.OriginsLogic.AND
                            refreshGeneratedTitle()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                OriginTreePicker(
                    origins = origins,
                    selectedOrigins = selectedOrigins,
                    onSelectedOriginsChange = {
                        selectedOrigins = it
                        refreshGeneratedTitle()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            RoundedCornerShape(12.dp)
                        )
                )
            }

            NamePatternEditor(
                stateKey = project.iD,
                initialPattern = patternText,
                initialFilters = namePatternFilters,
                onPatternChanged = { pattern, filters, valid ->
                    patternText = pattern
                    namePatternFilters = filters
                    patternValid = valid
                    if (valid) refreshGeneratedTitle()
                }
            )

            if (existingNexts.isNotEmpty()) {
                KeepNamesChoice(
                    existingCount = existingNexts.size,
                    keepExistingNames = keepExistingNames,
                    onCheckedChange = { keepExistingNames = it }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NamePatternEditor(
    stateKey: String,
    initialPattern: String,
    initialFilters: NamePatternFilters?,
    onPatternChanged: (String, NamePatternFilters?, Boolean) -> Unit
) {
    val context = LocalContext.current
    var editorOpen by remember(stateKey) { mutableStateOf(false) }
    var conditions by remember(stateKey) {
        mutableStateOf(initialFilters?.conditionsForEditing().orEmpty())
    }
    var logic by remember(stateKey) {
        mutableStateOf(initialFilters?.conditionLogic() ?: NamePatternConditionLogic.ALL)
    }
    var minimumLettersText by remember(stateKey) {
        mutableStateOf(initialFilters?.minimumLetters?.toString().orEmpty())
    }
    var maximumLettersText by remember(stateKey) {
        mutableStateOf(initialFilters?.maximumLetters?.toString().orEmpty())
    }
    var ignoreCase by remember(stateKey) { mutableStateOf(initialFilters?.ignoreCase ?: true) }
    var filters by remember(stateKey) { mutableStateOf(initialFilters ?: NamePatternFilters()) }
    var appliedFilters by remember(stateKey) { mutableStateOf(initialFilters) }
    var customRegexActive by remember(stateKey) { mutableStateOf(initialFilters == null) }
    var advanced by remember(stateKey) { mutableStateOf(initialFilters == null) }
    var appliedRegex by remember(stateKey) { mutableStateOf(initialPattern) }
    var regexDraft by remember(stateKey) { mutableStateOf(initialPattern) }
    var sampleName by remember(stateKey) { mutableStateOf("Alexandra") }

    fun publishVisualFilters(
        nextConditions: List<NamePatternCondition>,
        nextLogic: NamePatternConditionLogic,
        nextMinimumLettersText: String,
        nextMaximumLettersText: String,
        nextIgnoreCase: Boolean
    ) {
        conditions = nextConditions
        logic = nextLogic
        minimumLettersText = nextMinimumLettersText
        maximumLettersText = nextMaximumLettersText
        ignoreCase = nextIgnoreCase
        val minimum = nextMinimumLettersText.toIntOrNull()
        val maximum = nextMaximumLettersText.toIntOrNull()
        val updatedFilters = NamePatternFilters(
            minimumLetters = minimum,
            maximumLetters = maximum,
            ignoreCase = nextIgnoreCase,
            conditions = nextConditions,
            logic = nextLogic
        )
        filters = updatedFilters
        if (customRegexActive) return
        val invalidNumber = (nextMinimumLettersText.isNotBlank() && minimum == null) ||
            (nextMaximumLettersText.isNotBlank() && maximum == null)
        val generatedRegex = if (invalidNumber) null else updatedFilters.toRegexString()
        if (generatedRegex == null) {
            onPatternChanged(appliedRegex, updatedFilters, false)
        } else {
            val regexDraftWasApplied = regexDraft.trim() == appliedRegex.trim()
            appliedRegex = generatedRegex
            if (regexDraftWasApplied) regexDraft = generatedRegex
            appliedFilters = updatedFilters
            onPatternChanged(generatedRegex, updatedFilters, true)
        }
    }

    val minimumInvalid = minimumLettersText.isNotBlank() && minimumLettersText.toIntOrNull() == null
    val maximumInvalid = maximumLettersText.isNotBlank() && maximumLettersText.toIntOrNull() == null
    val filterError = filters.validationError()
    val generatedVisualRegex = filters.toRegexString()
    val regexError = remember(regexDraft) {
        try {
            Pattern.compile(regexDraft.trim())
            null
        } catch (e: PatternSyntaxException) {
            e.description
        }
    }
    val sampleMatches = remember(appliedRegex, sampleName) {
        try {
            Pattern.compile(appliedRegex.trim()).matcher(sampleName).matches()
        } catch (_: PatternSyntaxException) {
            null
        }
    }

    val summary = if (customRegexActive) {
        stringResource(R.string.name_filter_custom_active)
    } else {
        BabyNameProject.buildNamePatternSummary(context, filters)
            ?: stringResource(R.string.name_filter_summary_any)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.name_filter_title))
        Text(
            stringResource(R.string.name_filter_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(summary, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = { editorOpen = true }) {
            Text(stringResource(R.string.name_filter_edit_rules))
        }
    }

    if (editorOpen) {
        ModalBottomSheet(onDismissRequest = { editorOpen = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    stringResource(R.string.name_filter_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    stringResource(R.string.name_filter_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    stringResource(R.string.name_filter_group_logic),
                    style = MaterialTheme.typography.titleMedium
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val options = listOf(
                        NamePatternConditionLogic.ALL to R.string.name_filter_group_all,
                        NamePatternConditionLogic.ANY to R.string.name_filter_group_any
                    )
                    options.forEachIndexed { index, (option, label) ->
                        SegmentedButton(
                            selected = logic == option,
                            onClick = {
                                publishVisualFilters(
                                    conditions,
                                    option,
                                    minimumLettersText,
                                    maximumLettersText,
                                    ignoreCase
                                )
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = options.size
                            ),
                            modifier = Modifier.weight(1f),
                            label = { Text(stringResource(label), maxLines = 1) }
                        )
                    }
                }
                Text(
                    stringResource(R.string.name_filter_group_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (conditions.isEmpty()) {
                    Text(
                        stringResource(R.string.name_filter_no_conditions),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                conditions.forEachIndexed { index, condition ->
                    NamePatternConditionEditor(
                        condition = condition,
                        onConditionChange = { updated ->
                            val nextConditions = conditions.toMutableList()
                            nextConditions[index] = updated
                            publishVisualFilters(
                                nextConditions,
                                logic,
                                minimumLettersText,
                                maximumLettersText,
                                ignoreCase
                            )
                        },
                        onRemove = {
                            publishVisualFilters(
                                conditions.toMutableList().also { it.removeAt(index) },
                                logic,
                                minimumLettersText,
                                maximumLettersText,
                                ignoreCase
                            )
                        }
                    )
                }
                OutlinedButton(
                    onClick = {
                        publishVisualFilters(
                            conditions + NamePatternCondition(
                                NamePatternConditionType.STARTS_WITH,
                                ""
                            ),
                            logic,
                            minimumLettersText,
                            maximumLettersText,
                            ignoreCase
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.name_filter_add_condition))
                }

                Text(
                    stringResource(R.string.name_filter_length_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    stringResource(R.string.name_filter_length_group_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minimumLettersText,
                        onValueChange = {
                            publishVisualFilters(conditions, logic, it, maximumLettersText, ignoreCase)
                        },
                        label = { Text(stringResource(R.string.name_filter_minimum)) },
                        placeholder = { Text(stringResource(R.string.name_filter_any_placeholder)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = minimumInvalid || filterError == NamePatternFilterError.MINIMUM ||
                            filterError == NamePatternFilterError.RANGE,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maximumLettersText,
                        onValueChange = {
                            publishVisualFilters(conditions, logic, minimumLettersText, it, ignoreCase)
                        },
                        label = { Text(stringResource(R.string.name_filter_maximum)) },
                        placeholder = { Text(stringResource(R.string.name_filter_any_placeholder)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = maximumInvalid || filterError == NamePatternFilterError.MAXIMUM ||
                            filterError == NamePatternFilterError.RANGE,
                        modifier = Modifier.weight(1f)
                    )
                }
                val filterErrorResource = when {
                    minimumInvalid || filterError == NamePatternFilterError.MINIMUM ->
                        R.string.name_filter_invalid_minimum
                    maximumInvalid || filterError == NamePatternFilterError.MAXIMUM ->
                        R.string.name_filter_invalid_maximum
                    filterError == NamePatternFilterError.RANGE -> R.string.name_filter_invalid_range
                    else -> null
                }
                if (filterErrorResource != null) {
                    Text(
                        stringResource(filterErrorResource),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Text(
                        stringResource(R.string.name_filter_length_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = ignoreCase,
                            role = Role.Checkbox,
                            onValueChange = {
                                publishVisualFilters(
                                    conditions,
                                    logic,
                                    minimumLettersText,
                                    maximumLettersText,
                                    it
                                )
                            }
                        )
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = ignoreCase, onCheckedChange = null)
                    Text(
                        stringResource(R.string.name_filter_ignore_case),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                val sampleStatus = when {
                    sampleName.isBlank() -> R.string.name_filter_sample_empty
                    !customRegexActive &&
                        (filterError != null || minimumInvalid || maximumInvalid) -> null
                    sampleMatches == true -> R.string.name_filter_sample_matches
                    else -> R.string.name_filter_sample_not_matches
                }
                val sampleStatusColor = when (sampleStatus) {
                    R.string.name_filter_sample_matches -> MaterialTheme.colorScheme.primary
                    R.string.name_filter_sample_not_matches -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.name_filter_sample_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            sampleStatus?.let {
                                Text(
                                    stringResource(it),
                                    color = sampleStatusColor,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        OutlinedTextField(
                            value = sampleName,
                            onValueChange = { sampleName = it },
                            label = { Text(stringResource(R.string.name_filter_sample_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { advanced = !advanced }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(
                            if (advanced) R.string.name_filter_advanced_hide
                            else R.string.name_filter_advanced_edit
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (advanced) {
                    if (customRegexActive) {
                        Text(
                            stringResource(R.string.name_filter_custom_active),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = regexDraft,
                        onValueChange = {
                            regexDraft = it
                            val validAndApplied = it.trim() == appliedRegex.trim()
                            onPatternChanged(appliedRegex, appliedFilters, validAndApplied)
                        },
                        label = { Text(stringResource(R.string.name_filter_regex_label)) },
                        minLines = 3,
                        maxLines = 5,
                        isError = regexError != null,
                        supportingText = regexError?.let { description ->
                            {
                                Text(
                                    stringResource(R.string.name_pattern_malformed, description),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val nextRegex = regexDraft.trim()
                                val retainedFilters = when {
                                    nextRegex == appliedRegex -> appliedFilters
                                    nextRegex == generatedVisualRegex -> filters
                                    else -> null
                                }
                                appliedRegex = nextRegex
                                regexDraft = nextRegex
                                appliedFilters = retainedFilters
                                customRegexActive = retainedFilters == null
                                onPatternChanged(nextRegex, retainedFilters, true)
                            },
                            enabled = regexError == null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.name_filter_apply_regex))
                        }
                        OutlinedButton(
                            onClick = {
                                val visualRegex = checkNotNull(generatedVisualRegex)
                                customRegexActive = false
                                appliedFilters = filters
                                appliedRegex = visualRegex
                                regexDraft = visualRegex
                                onPatternChanged(visualRegex, filters, true)
                            },
                            enabled = generatedVisualRegex != null &&
                                !minimumInvalid && !maximumInvalid,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.name_filter_use_visual))
                        }
                    }
                }

                Button(
                    onClick = { editorOpen = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.name_filter_sheet_done))
                }
            }
        }
    }
}

@Composable
private fun NamePatternConditionEditor(
    condition: NamePatternCondition,
    onConditionChange: (NamePatternCondition) -> Unit,
    onRemove: () -> Unit
) {
    var menuExpanded by remember(condition) { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            stringResource(condition.labelResource()),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        NamePatternConditionType.entries.forEach { type ->
                            listOf(false, true).forEach { negated ->
                                val option = condition.copy(type = type, negated = negated)
                                DropdownMenuItem(
                                    text = { Text(stringResource(option.labelResource())) },
                                    onClick = {
                                        onConditionChange(option)
                                        menuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.name_filter_remove_condition)
                    )
                }
            }
            OutlinedTextField(
                value = condition.value,
                onValueChange = { onConditionChange(condition.copy(value = it)) },
                label = { Text(stringResource(R.string.name_filter_condition_value)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun NamePatternCondition.labelResource(): Int = when (type) {
    NamePatternConditionType.IS -> if (negated) {
        R.string.name_filter_condition_is_not
    } else {
        R.string.name_filter_condition_is
    }
    NamePatternConditionType.STARTS_WITH -> if (negated) {
        R.string.name_filter_condition_not_starts
    } else {
        R.string.name_filter_starts_with
    }
    NamePatternConditionType.CONTAINS -> if (negated) {
        R.string.name_filter_condition_not_contains
    } else {
        R.string.name_filter_contains
    }
    NamePatternConditionType.ENDS_WITH -> if (negated) {
        R.string.name_filter_condition_not_ends
    } else {
        R.string.name_filter_ends_with
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun OriginLogicChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 16.dp))
    }
}

@Composable
private fun KeepNamesChoice(
    existingCount: Int,
    keepExistingNames: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = keepExistingNames,
                    role = Role.Checkbox,
                    onValueChange = onCheckedChange
                )
                .padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    stringResource(R.string.keep_existing_names, existingCount),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.keep_existing_names_description),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    stringResource(
                        if (keepExistingNames) R.string.keep_existing_names_status
                        else R.string.reset_existing_names_status
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium
                )
            }
            Checkbox(checked = keepExistingNames, onCheckedChange = null)
        }
    }
}

private fun findMatchingNameIds(
    genderSelection: BabyNameProject.GenderSelection,
    includeNeutralNames: Boolean,
    selectedOrigins: Set<String>,
    originsLogic: BabyNameProject.OriginsLogic,
    pattern: Pattern
): List<Int> {
    val filters = BabyNameProject().apply {
        this.genderSelection = genderSelection
        this.includeNeutralNames = includeNeutralNames
        this.originsSelection = ArrayList(selectedOrigins)
        this.originsSelectionLogic = originsLogic
        this.pattern = pattern
    }
    return buildList {
        for (i in 0 until MainActivity.database.size()) {
            if (filters.isNameValid(MainActivity.database.getName(i))) {
                add(i)
            }
        }
    }
}
