/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.content.Context
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject

internal enum class ReviewSort {
    RANDOM, RELEVANCE, NAME_ASCENDING, NAME_DESCENDING, RATING_DESCENDING, RATING_ASCENDING
}

internal const val REVIEW_ACTIVE_NAME_ID_EXTRA = "reviewActiveNameId"

internal object ReviewModePreference {
    private const val PREFERENCES_NAME = "review_view_preferences"
    private const val LAST_MODE_KEY = "last_mode"

    fun get(context: Context): NameReviewMode {
        val savedMode = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .getString(LAST_MODE_KEY, null)
        return NameReviewMode.entries.firstOrNull { it.name == savedMode }
            ?: NameReviewMode.SCROLL
    }

    fun set(context: Context, mode: NameReviewMode) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(LAST_MODE_KEY, mode.name)
            .apply()
    }
}

internal object ShortlistSortPreference {
    private const val PREFERENCES_NAME = "shortlist_sort_preferences"

    fun get(context: Context, projectId: String, defaultSort: ReviewSort): ReviewSort {
        val saved = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .getString(projectId, null)
        return ReviewSort.entries.firstOrNull { it.name == saved } ?: defaultSort
    }

    fun set(context: Context, projectId: String, sort: ReviewSort) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit().putString(projectId, sort.name).apply()
    }

    fun remove(context: Context, projectId: String) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit().remove(projectId).apply()
    }
}

internal object ShortlistFilterPreference {
    private const val PREFERENCES_NAME = "shortlist_filter_preferences"

    fun get(context: Context, projectId: String, defaults: ReviewFilters): ReviewFilters {
        val saved = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .getString(projectId, null)
        return if (saved == null) defaults else reviewFiltersFromJson(saved, defaults.sort)
    }

    fun set(context: Context, projectId: String, filters: ReviewFilters) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit().putString(projectId, filters.toFilterJson()).apply()
    }

    fun remove(context: Context, projectId: String) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit().remove(projectId).apply()
    }
}

internal data class ReviewFilters(
    val pattern: String = "",
    val gender: BabyNameProject.GenderSelection = BabyNameProject.GenderSelection.ALL,
    val includeNeutral: Boolean = false,
    val origins: Set<String> = emptySet(),
    val originsLogic: BabyNameProject.OriginsLogic = BabyNameProject.OriginsLogic.OR,
    val ratingLevels: Set<Float> = emptySet(),
    val includeUnrated: Boolean = false,
    val hideBelowRating: Float = 0f,
    val sort: ReviewSort = ReviewSort.RANDOM
) {
    fun matcher(): (BabyName) -> Boolean {
        val criteria = BabyNameProject().apply {
            genderSelection = gender
            includeNeutralNames = includeNeutral
            originsSelection = ArrayList(origins)
            originsSelectionLogic = originsLogic
        }
        return {
            if (it.origins.isEmpty()) {
                gender == BabyNameProject.GenderSelection.ALL && origins.isEmpty()
            } else {
                criteria.isNameValid(it)
            }
        }
    }

    fun hasChanges(): Boolean = this != ReviewFilters()

    fun ratingLevelsForMode(mode: ReviewJudgmentMode): Set<Float> {
        return ratingLevels.intersect(ratingChoicesForMode(mode))
    }

    fun hasFilterChanges(mode: ReviewJudgmentMode = ReviewJudgmentMode.STARS): Boolean =
        copy(
            ratingLevels = ratingLevelsForMode(mode),
            sort = ReviewSort.RANDOM
        ) != ReviewFilters()

    fun matchesRating(score: Float?, mode: ReviewJudgmentMode): Boolean {
        if (!isRatingVisible(score, hideBelowRating)) return false
        val selectedLevels = ratingLevelsForMode(mode)
        if (mode == ReviewJudgmentMode.STARS) {
            return matchesRatingFilter(score, selectedLevels, includeUnrated)
        }
        if (selectedLevels.isEmpty() && !includeUnrated) return true
        if (score == null) return includeUnrated
        return ratingReaction(score)?.toRating()?.let { it in selectedLevels } ?: false
    }
}

internal fun ReviewFilters.revealing(
    name: BabyName,
    score: Float?,
    judgmentMode: ReviewJudgmentMode
): ReviewFilters {
    val nameVisible = matcher()(name)
    val ratingVisible = matchesRating(score, judgmentMode)
    return copy(
        gender = if (nameVisible) gender else BabyNameProject.GenderSelection.ALL,
        includeNeutral = if (nameVisible) includeNeutral else false,
        origins = if (nameVisible) origins else emptySet(),
        ratingLevels = if (ratingVisible) ratingLevels else emptySet(),
        includeUnrated = if (ratingVisible) includeUnrated else false,
        hideBelowRating = if (ratingVisible) hideBelowRating else 0f
    )
}

internal fun ReviewFilters.toFilterJson(): String = JSONObject()
    .put("pattern", pattern)
    .put("gender", gender.name)
    .put("includeNeutral", includeNeutral)
    .put("origins", JSONArray(origins.toList()))
    .put("originsLogic", originsLogic.name)
    .put("ratingLevels", JSONArray(ratingLevels.toList()))
    .put("includeUnrated", includeUnrated)
    .put("hideBelowRating", hideBelowRating.toDouble())
    .toString()

internal fun reviewFiltersFromJson(json: String, sort: ReviewSort): ReviewFilters {
    val data = JSONObject(json)
    val origins = data.getJSONArray("origins")
    val ratingLevels = data.getJSONArray("ratingLevels")
    return ReviewFilters(
        pattern = data.getString("pattern"),
        gender = BabyNameProject.GenderSelection.valueOf(data.getString("gender")),
        includeNeutral = data.getBoolean("includeNeutral"),
        origins = (0 until origins.length()).map { origins.getString(it) }.toSet(),
        originsLogic = BabyNameProject.OriginsLogic.valueOf(data.getString("originsLogic")),
        ratingLevels = (0 until ratingLevels.length()).map { ratingLevels.getDouble(it).toFloat() }.toSet(),
        includeUnrated = data.getBoolean("includeUnrated"),
        hideBelowRating = data.getDouble("hideBelowRating").toFloat(),
        sort = sort
    )
}

internal fun shortlistOriginNames(
    nameIds: Iterable<Int>,
    nameForId: (Int) -> BabyName
): List<String> = nameIds.asSequence()
    .flatMap { id -> nameForId(id).origins.asSequence().map { it.name } }
    .distinct()
    .toList()

internal fun reviewFiltersFrom(
    bundle: Bundle?,
    defaultHideBelowRating: Float = 0f,
    defaultSort: ReviewSort = ReviewSort.RANDOM
): ReviewFilters {
    if (bundle == null) {
        return ReviewFilters(hideBelowRating = defaultHideBelowRating, sort = defaultSort)
    }
    return ReviewFilters(
        pattern = bundle.getString("reviewPattern", ""),
        gender = BabyNameProject.GenderSelection.valueOf(
            bundle.getString("reviewGender", BabyNameProject.GenderSelection.ALL.name)
        ),
        includeNeutral = bundle.getBoolean("reviewIncludeNeutral"),
        origins = bundle.getStringArrayList("reviewOrigins")?.toSet() ?: emptySet(),
        originsLogic = BabyNameProject.OriginsLogic.valueOf(
            bundle.getString("reviewOriginsLogic", BabyNameProject.OriginsLogic.OR.name)
        ),
        ratingLevels = bundle.getFloatArray("reviewRatingLevels")?.toSet() ?: emptySet(),
        includeUnrated = bundle.getBoolean("reviewIncludeUnrated"),
        hideBelowRating = if (bundle.containsKey("reviewHideBelowRating")) {
            bundle.getFloat("reviewHideBelowRating")
        } else defaultHideBelowRating,
        sort = ReviewSort.entries.firstOrNull { it.name == bundle.getString("reviewSort") }
            ?: defaultSort
    )
}

internal fun ReviewFilters.putInto(bundle: Bundle) {
    bundle.putString("reviewPattern", pattern)
    bundle.putString("reviewGender", gender.name)
    bundle.putBoolean("reviewIncludeNeutral", includeNeutral)
    bundle.putStringArrayList("reviewOrigins", ArrayList(origins))
    bundle.putString("reviewOriginsLogic", originsLogic.name)
    bundle.putFloatArray("reviewRatingLevels", ratingLevels.toFloatArray())
    bundle.putBoolean("reviewIncludeUnrated", includeUnrated)
    bundle.putFloat("reviewHideBelowRating", hideBelowRating)
    bundle.putString("reviewSort", sort.name)
}

internal fun visibleReviewIds(
    ids: List<Int>,
    scores: Map<Int, Float>,
    filters: ReviewFilters,
    judgmentMode: ReviewJudgmentMode = ReviewJudgmentMode.STARS,
    nameForId: (Int) -> BabyName
): List<Int> {
    val nameMatches = filters.matcher()
    return ids.filter { id ->
        val score = scores[id]
        filters.matchesRating(score, judgmentMode) &&
            nameMatches(nameForId(id))
    }
}

internal fun compareReviewItems(
    sort: ReviewSort,
    first: BabyName,
    second: BabyName,
    firstScore: Float,
    secondScore: Float,
    randomSeed: Long = 0L,
    relevance: () -> Int
): Int {
    val result = when (sort) {
        ReviewSort.RANDOM -> reviewRandomKey(first.id, randomSeed)
            .compareTo(reviewRandomKey(second.id, randomSeed))
        ReviewSort.RELEVANCE -> relevance()
        ReviewSort.NAME_ASCENDING -> first.name.compareTo(second.name, ignoreCase = true)
        ReviewSort.NAME_DESCENDING -> second.name.compareTo(first.name, ignoreCase = true)
        ReviewSort.RATING_DESCENDING -> secondScore.compareTo(firstScore)
        ReviewSort.RATING_ASCENDING -> firstScore.compareTo(secondScore)
    }
    if (result != 0 || sort == ReviewSort.RELEVANCE) return result
    val nameOrder = first.name.compareTo(second.name, ignoreCase = true)
    return if (nameOrder != 0) nameOrder else first.id.compareTo(second.id)
}

internal fun reviewRandomKey(id: Int, seed: Long): Long {
    var z = id.toLong() + seed * -0x61c8864680b583ebL
    z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
    z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
    return z xor (z ushr 31)
}
