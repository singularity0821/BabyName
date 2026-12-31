/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.content.Context
import android.text.format.DateFormat
import android.util.AtomicFile
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable
import java.util.Date
import java.util.UUID
import java.util.regex.Pattern
import kotlin.math.min

import io.github.singularity0821.babynamecompass.BabyName.Gender

class BabyNameProject() : Serializable {
    var needSaving = false
    var iD: String = UUID.randomUUID().toString()
    var title: String? = null
    var genderSelection = GenderSelection.ALL
    var includeNeutralNames = false
    var originsSelection = ArrayList<String>()
    var originsSelectionLogic = OriginsLogic.OR
    // A regular expression.
    var pattern = Pattern.compile(".*")
    // Missing in older serialized projects.
    internal var namePatternFilters: NamePatternFilters? = null
    // Scores are retained even when a name is not in the current candidate set.
    var scores = HashMap<Int, Float>()
    // List of indexes into the database
    var nexts = listOf<Int>()
    // Index into nexts, may be -1 .. (nexts.size - 1)
    var nextsIndex = -1
    // Absent in older serialized projects, where JVM deserialization supplies zero.
    internal var nameIdLayoutVersion = CURRENT_NAME_ID_LAYOUT_VERSION
    // Missing reference fields deserialize as null in projects saved before this field existed.
    private var removedNamesData: HashMap<Int, RemovedName>? = HashMap()
    // Kept for Java serialization compatibility; legacy values are migrated on read.
    private var reactionsData: HashMap<Int, Reaction>? = HashMap()

    private fun readObject(input: ObjectInputStream) {
        input.defaultReadObject()
        migrateLegacyRatings()
    }

    internal var removedNames: HashMap<Int, RemovedName>
        get() = removedNamesData ?: HashMap<Int, RemovedName>().also { removedNamesData = it }
        set(value) { removedNamesData = value }

    internal var reactions: HashMap<Int, Reaction>
        get() = reactionsData ?: HashMap<Int, Reaction>().also { reactionsData = it }
        set(value) { reactionsData = value }

    internal fun migrateLegacyRatings(): Boolean {
        var changed = false
        reactions.toMap().forEach { (id, reaction) ->
            if (id !in scores) scores[id] = reaction.toRating()
            changed = true
        }
        reactions.clear()
        val selectedId = nexts.getOrNull(nextsIndex)
        val migratedNexts = nexts.toMutableList()
        for ((id, removed) in removedNames.entries.sortedWith(
            compareBy({ it.value.position }, { it.key })
        )) {
            if (id !in scores) {
                scores[id] = removed.score ?: removed.reaction?.toRating() ?: 1f
            }
            if (id !in migratedNexts) {
                migratedNexts.add(removed.position.coerceIn(0, migratedNexts.size), id)
            }
            changed = true
        }
        nexts = migratedNexts
        if (selectedId != null && selectedId in migratedNexts) {
            nextsIndex = migratedNexts.indexOf(selectedId)
        }
        removedNames.clear()
        if (changed) needSaving = true
        return changed
    }

    fun getDisplayTitle(context: Context): String {
        return resolveRunTitle(title) {
            buildRunTitle(
                context,
                genderSelection,
                originsSelection,
                originsSelectionLogic,
                pattern.toString(),
                includeNeutralNames,
                namePatternFilters ?: NamePatternFilters.fromLegacyPattern(pattern.toString())
            )
        }
    }

    enum class OriginsLogic {
        OR,
        AND
    }

    // gender selection
    enum class GenderSelection {
        ALL,
        MALE,
        FEMALE,
        NEUTRAL
    }

    fun cloneProject(): BabyNameProject {
        migrateLegacyRatings()
        val project = BabyNameProject()
        project.genderSelection = genderSelection
        project.includeNeutralNames = includeNeutralNames
        project.title = title
        project.originsSelection = ArrayList(originsSelection)
        project.originsSelectionLogic = originsSelectionLogic
        project.pattern = pattern
        project.namePatternFilters = namePatternFilters
        project.scores = HashMap(scores)
        project.reactions = HashMap(reactions)
        project.nexts = nexts.toMutableList()
        project.nextsIndex = nextsIndex
        project.nameIdLayoutVersion = nameIdLayoutVersion
        return project
    }

    fun resetScores() {
        migrateLegacyRatings()
        scores.clear()
        reactions.clear()
    }

    internal fun resetReactions() {
        resetScores()
    }

    internal fun getBest(mode: ReviewJudgmentMode = ReviewJudgmentMode.STARS): BabyName? {
        migrateLegacyRatings()
        if (mode == ReviewJudgmentMode.REACTIONS) {
            return getTop10(mode).firstOrNull()?.let { MainActivity.database.getName(it) }
        }
        var bestScoreIndex = -1
        var bestScoreValue = 0f
        val activeIds = nexts.toHashSet()

        for (entry in scores.iterator()) {
            if (entry.key in activeIds && entry.value > bestScoreValue) {
                bestScoreIndex = entry.key
                bestScoreValue = entry.value
            }
        }

        if (bestScoreIndex == -1) {
            return null
        } else {
            return MainActivity.database.getName(bestScoreIndex)
        }
    }

    // fix name ids when the database changes
    fun updateIDs(changeMap: HashMap<Int, Int>) {
        migrateLegacyRatings()
        val newNexts = ArrayList<Int>()
        for (next in nexts) {
            val newIndex = changeMap.get(next)
            if (newIndex != null) {
                if (newIndex >= 0) {
                    // new index
                    newNexts.add(newIndex)
                } else {
                    // name deleted
                }

                // invalidate
                nextsIndex = -1
                needSaving = true
            } else {
                // no change
                newNexts.add(next)
            }
        }
        nexts = newNexts

        val newScores = hashMapOf<Int, Float>()
        for ((id, score) in scores) {
            val newIndex = changeMap.get(id)
            if (newIndex != null) {
                if (newIndex >= 0) {
                    // new index
                    newScores[newIndex] = score
                } else {
                    // name deleted
                }
                needSaving = true
            } else {
                newScores[id] = score
            }
        }
        scores = newScores
        reactions.clear()
    }

    fun getLongOriginsString(context: Context, name: BabyName): String {
        return buildString {
            for (origin in name.origins) {
                append(Origins.getLocaleOriginName(context, origin.name))
                append(": ")
                append(Origins.getLocaleOriginGender(context, origin.gender))
                if (origin.frequency != null) {
                    append(" (")
                    append(BabyName.getFrequencyApproximation(origin.frequency))
                    append(")")
                }
                append("\n")
            }
        }
    }

    /*
    * Show a simplified origin information.
    * - Only origins that were used as match (4 at most).
    * - Show genders only as Male/Female/Unisex.
    * - No frequency.
    */
    fun getShortOriginsString(context: Context, name: BabyName): String {
        if (name.origins.isEmpty()) return ""
        fun showGender(gender: Gender): Boolean {
            return when (genderSelection) {
                GenderSelection.ALL -> gender == Gender.MALE || gender == Gender.FEMALE || gender == Gender.UNISEX
                GenderSelection.MALE -> gender == Gender.MALE ||
                    (includeNeutralNames && gender == Gender.UNISEX)
                GenderSelection.FEMALE -> gender == Gender.FEMALE ||
                    (includeNeutralNames && gender == Gender.UNISEX)
                GenderSelection.NEUTRAL -> gender == Gender.UNISEX
            }
        }

        fun simplifyGender(gender: Gender): Gender {
            return when (gender) {
                Gender.MALE, Gender.MOSTLY_MALE, -> Gender.MALE
                Gender.FEMALE, Gender.MOSTLY_FEMALE -> Gender.FEMALE
                Gender.UNISEX, Gender.SOMEWHAT_MALE, Gender.SOMEWHAT_FEMALE -> Gender.UNISEX
            }
        }

        val matchedOrigins = if (originsSelection.isNotEmpty()) {
            name.origins.filter { it.name in originsSelection }.ifEmpty {
                // can happen after we edit the project
                name.origins.toList()
            }
        } else {
            name.origins.toList()
        }
        matchedOrigins.sortedBy { it.frequency }

        val showNames = matchedOrigins.map { it.name }.distinct().take(4)
        val matchedOriginGenders = matchedOrigins.map { it.gender }.distinct()
        val showGenders = matchedOriginGenders.map { simplifyGender(it) }.filter { showGender(it) }.distinct()

        showGenders.sortedBy { it.ordinal }

        // Translate to native strings.
        val showGendersPrint = showGenders.map { Origins.getLocaleOriginGender(context, it) }.toMutableList()
        val showNamesPrint = showNames.map { Origins.getLocaleOriginName(context, it) }.toMutableList()

        if (name.origins.map { it.name }.distinct().size != showNames.size) {
            showNamesPrint.add("...")
        }

        if (name.origins.map { it.gender }.distinct().size != showGenders.size) {
            showGendersPrint.add("...")
        }

        return "$showGendersPrint $showNamesPrint"
    }

    // check if a name matches
    fun isNameValid(name: BabyName?): Boolean {
        if (name == null) {
            return false
        }

        if (!name.origins.any { matchGender(genderSelection, it.gender, includeNeutralNames) }) {
            return false
        }

        if (originsSelection.isNotEmpty()) {
            if (originsSelectionLogic == OriginsLogic.OR) {
                var originMatches = false
                for (originName in originsSelection) {
                    if (name.origins.any {
                            it -> it.name == originName && matchGender(genderSelection, it.gender, includeNeutralNames)
                        }) {
                        originMatches = true
                        break
                    }
                }

                if (!originMatches) {
                    return false
                }
            }

            if (originsSelectionLogic == OriginsLogic.AND) {
                for (origin in originsSelection) {
                    if (!name.origins.any {
                            it -> it.name == origin && matchGender(genderSelection, it.gender, includeNeutralNames)
                        }) {
                        return false
                    }
                }
            }
        }

        if (pattern.toString() != ".*") {
            return pattern.matcher(name.name).matches()
        }

        return true
    }

    internal fun getTop10(mode: ReviewJudgmentMode = ReviewJudgmentMode.STARS): List<Int> {
        migrateLegacyRatings()
        val activeScores = scores
        val activeIds = nexts.toHashSet()
        val names = activeScores.keys.filter {
            it in activeIds && (mode != ReviewJudgmentMode.REACTIONS ||
                nearestRatingReaction(activeScores[it] ?: 0f) in setOf(Reaction.MAYBE, Reaction.LOVE))
        }.toMutableList()

        //Log.d("names before sort: "+names+" scores: "+scores);
        names.sortWith { b1: Int, b2: Int -> (activeScores[b2] ?: 0f).compareTo(activeScores[b1] ?: 0f) }

        //Log.d("names after sort: "+names);
        val min = min(10, names.size)
        return names.subList(0, min)
    }

    companion object {
        internal const val CURRENT_NAME_ID_LAYOUT_VERSION = 1
        private const val serialVersionUID = -8303271013051883667L

        private fun matchGender(
            genderSelection: GenderSelection,
            gender: Gender,
            includeNeutralNames: Boolean
        ): Boolean {
            val matchesSelection = when (genderSelection) {
                GenderSelection.ALL -> true
                GenderSelection.MALE -> when (gender) {
                    Gender.MALE, Gender.MOSTLY_MALE, Gender.SOMEWHAT_MALE -> true
                    else -> false
                }
                GenderSelection.FEMALE -> when (gender) {
                    Gender.FEMALE, Gender.MOSTLY_FEMALE, Gender.SOMEWHAT_FEMALE -> true
                    else -> false
                }
                GenderSelection.NEUTRAL -> when (gender) {
                    Gender.UNISEX, Gender.SOMEWHAT_MALE, Gender.SOMEWHAT_FEMALE -> true
                    else -> false
                }
            }
            val matchesNeutral = includeNeutralNames &&
                genderSelection != GenderSelection.ALL &&
                genderSelection != GenderSelection.NEUTRAL &&
                (gender == Gender.UNISEX ||
                    gender == Gender.SOMEWHAT_MALE ||
                    gender == Gender.SOMEWHAT_FEMALE)
            return matchesSelection || matchesNeutral
        }

        internal fun buildRunTitle(
            context: Context,
            genderSelection: BabyNameProject.GenderSelection,
            origins: List<String>,
            originsLogic: BabyNameProject.OriginsLogic,
            pattern: String,
            includeNeutralNames: Boolean = false,
            namePatternFilters: NamePatternFilters? = null
        ): String = buildRunTitleParts(
            context,
            genderSelection,
            origins,
            originsLogic,
            pattern,
            includeNeutralNames,
            namePatternFilters
        ).joinToString(" · ")

        internal fun buildRunTitleParts(
            context: Context,
            genderSelection: BabyNameProject.GenderSelection,
            origins: List<String>,
            originsLogic: BabyNameProject.OriginsLogic,
            pattern: String,
            includeNeutralNames: Boolean = false,
            namePatternFilters: NamePatternFilters? = null
        ): List<String> {
            val gender = when (genderSelection) {
                BabyNameProject.GenderSelection.ALL -> context.getString(R.string.run_title_all_genders)
                BabyNameProject.GenderSelection.MALE -> context.getString(R.string.gender_male)
                BabyNameProject.GenderSelection.FEMALE -> context.getString(R.string.gender_female)
                BabyNameProject.GenderSelection.NEUTRAL -> context.getString(R.string.gender_neutral)
            }
            val originLabels = origins
                .map { Origins.getLocaleOriginName(context, it) }
                .sorted()
            return formatRunTitleParts(
                genderLabel = gender,
                originLabels = originLabels,
                originsLogic = originsLogic,
                anyOriginLabel = context.getString(R.string.run_title_any_origin),
                andLabel = context.getString(R.string.separator_and),
                orLabel = context.getString(R.string.separator_or),
                pattern = pattern,
                patternLabelFormat = context.getString(R.string.run_title_pattern),
                includeNeutralNames = includeNeutralNames &&
                    (genderSelection == BabyNameProject.GenderSelection.MALE ||
                        genderSelection == BabyNameProject.GenderSelection.FEMALE),
                neutralNamesLabel = context.getString(R.string.run_title_neutral_names),
                patternSummary = namePatternFilters?.let {
                    if (it.hasRules()) buildNamePatternSummary(context, it) else ""
                }
            )
        }

        internal fun buildAutomaticRunTitle(
            context: Context,
            genderSelection: GenderSelection,
            includeNeutralNames: Boolean,
            existingTitles: Collection<String>,
            dateMillis: Long = System.currentTimeMillis()
        ): String {
            val date = DateFormat.getDateFormat(context).format(Date(dateMillis))
            val gender = when (genderSelection) {
                GenderSelection.ALL -> context.getString(R.string.run_title_all_genders)
                GenderSelection.MALE -> context.getString(R.string.gender_male)
                GenderSelection.FEMALE -> context.getString(R.string.gender_female)
                GenderSelection.NEUTRAL -> context.getString(R.string.gender_neutral)
            }
            val genderLabel = if (
                includeNeutralNames &&
                (genderSelection == GenderSelection.MALE || genderSelection == GenderSelection.FEMALE)
            ) {
                context.getString(
                    R.string.run_title_gender_and_neutral,
                    gender,
                    context.getString(R.string.run_title_neutral_names)
                )
            } else {
                gender
            }
            val baseTitle = context.getString(R.string.run_title_date_gender, date, genderLabel)
            return uniqueAutomaticRunTitle(baseTitle, existingTitles)
        }

        internal fun uniqueAutomaticRunTitle(
            baseTitle: String,
            existingTitles: Collection<String>
        ): String {
            if (baseTitle !in existingTitles) return baseTitle
            var suffix = 2
            while (true) {
                val candidate = "$baseTitle ($suffix)"
                if (candidate !in existingTitles) return candidate
                suffix++
            }
        }

        internal fun formatRunTitle(
            genderLabel: String,
            originLabels: List<String>,
            originsLogic: BabyNameProject.OriginsLogic,
            anyOriginLabel: String,
            andLabel: String,
            orLabel: String,
            pattern: String,
            patternLabelFormat: String,
            includeNeutralNames: Boolean = false,
            neutralNamesLabel: String = "neutral names",
            patternSummary: String? = null
        ): String = formatRunTitleParts(
            genderLabel,
            originLabels,
            originsLogic,
            anyOriginLabel,
            andLabel,
            orLabel,
            pattern,
            patternLabelFormat,
            includeNeutralNames,
            neutralNamesLabel,
            patternSummary
        ).joinToString(" · ")

        internal fun formatRunTitleParts(
            genderLabel: String,
            originLabels: List<String>,
            originsLogic: BabyNameProject.OriginsLogic,
            anyOriginLabel: String,
            andLabel: String,
            orLabel: String,
            pattern: String,
            patternLabelFormat: String,
            includeNeutralNames: Boolean = false,
            neutralNamesLabel: String = "neutral names",
            patternSummary: String? = null
        ): List<String> {
            val originSummary = if (originLabels.isEmpty()) {
                anyOriginLabel
            } else {
                val separator = if (originsLogic == BabyNameProject.OriginsLogic.AND) andLabel else orLabel
                originLabels.joinToString(" $separator ")
            }
            val genderSummary = if (includeNeutralNames) {
                "$genderLabel + $neutralNamesLabel"
            } else {
                genderLabel
            }
            val parts = mutableListOf(genderSummary, originSummary)
            val patternDescription = patternSummary ?: pattern.takeUnless { it == ".*" }
            if (!patternDescription.isNullOrEmpty()) {
                parts.add(String.format(patternLabelFormat, patternDescription))
            }
            return parts
        }

        internal fun buildNamePatternSummary(
            context: Context,
            filters: NamePatternFilters
        ): String? {
            if (!filters.hasRules()) return null
            val parts = mutableListOf<String>()
            val conditions = filters.conditionsForEditing()
                .filter { it.value.isNotEmpty() }
                .map { condition ->
                    val summary = when (condition.type) {
                        NamePatternConditionType.IS -> if (condition.negated) {
                            R.string.name_filter_summary_is_not
                        } else {
                            R.string.name_filter_summary_is
                        }
                        NamePatternConditionType.STARTS_WITH -> if (condition.negated) {
                            R.string.name_filter_summary_not_starts
                        } else {
                            R.string.name_filter_summary_starts
                        }
                        NamePatternConditionType.CONTAINS -> if (condition.negated) {
                            R.string.name_filter_summary_not_contains
                        } else {
                            R.string.name_filter_summary_contains
                        }
                        NamePatternConditionType.ENDS_WITH -> if (condition.negated) {
                            R.string.name_filter_summary_not_ends
                        } else {
                            R.string.name_filter_summary_ends
                        }
                    }
                    context.getString(summary, condition.value)
                }
            if (conditions.isNotEmpty()) {
                val joiner = if (filters.conditionLogic() == NamePatternConditionLogic.ALL) {
                    R.string.name_filter_summary_and
                } else {
                    R.string.name_filter_summary_or
                }
                parts.add(conditions.joinToString(" ${context.getString(joiner)} "))
            }
            when {
                filters.minimumLetters != null &&
                    filters.minimumLetters == filters.maximumLetters ->
                    parts.add(context.getString(R.string.name_filter_summary_exact, filters.minimumLetters))
                filters.minimumLetters != null && filters.maximumLetters != null ->
                    parts.add(
                        context.getString(
                            R.string.name_filter_summary_range,
                            filters.minimumLetters,
                            filters.maximumLetters
                        )
                    )
                filters.minimumLetters != null ->
                    parts.add(
                        context.getString(R.string.name_filter_summary_minimum, filters.minimumLetters)
                    )
                filters.maximumLetters != null ->
                    parts.add(
                        context.getString(R.string.name_filter_summary_maximum, filters.maximumLetters)
                    )
            }
            if (!filters.ignoreCase) {
                parts.add(context.getString(R.string.name_filter_summary_case_sensitive))
            }
            return parts.joinToString(", ")
        }

        internal fun resolveRunTitle(title: String?, fallback: () -> String): String {
            return title?.trim()?.takeIf(String::isNotEmpty) ?: fallback()
        }

        fun readProject(filename: String, context: Context): BabyNameProject? {
            var project: BabyNameProject? = null
            try {
                ObjectInputStream(AtomicFile(File(context.filesDir, filename)).openRead()).use {
                    project = it.readObject() as BabyNameProject
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            return project
        }

        fun storeProject(project: BabyNameProject, context: Context): Boolean {
            val fileName = project.iD + ".baby"
            try {
                val file = AtomicFile(File(context.filesDir, fileName))
                val output = file.startWrite()
                try {
                    val serializer = ObjectOutputStream(output)
                    serializer.writeObject(project)
                    serializer.flush()
                    file.finishWrite(output)
                } catch (e: Exception) {
                    file.failWrite(output)
                    throw e
                }

                project.needSaving = false
            } catch (e: Exception) {
                Log.e(this, "Cannot open $fileName")
                e.printStackTrace()
                return false
            }

            return true
        }
    }
}
