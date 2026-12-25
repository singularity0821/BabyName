/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import android.content.Context
import android.content.Intent
import android.os.Bundle

internal enum class ReviewSort {
    RELEVANCE, NAME_ASCENDING, NAME_DESCENDING, RATING_DESCENDING, RATING_ASCENDING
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

internal data class ReviewFilters(
    val pattern: String = "",
    val gender: BabyNameProject.GenderSelection = BabyNameProject.GenderSelection.ALL,
    val includeNeutral: Boolean = false,
    val origins: Set<String> = emptySet(),
    val originsLogic: BabyNameProject.OriginsLogic = BabyNameProject.OriginsLogic.OR,
    val sort: ReviewSort = ReviewSort.RELEVANCE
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

    fun hasFilterChanges(): Boolean = copy(sort = ReviewSort.RELEVANCE) != ReviewFilters()
}

internal fun reviewFiltersFrom(bundle: Bundle?): ReviewFilters {
    if (bundle == null) return ReviewFilters()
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
        sort = ReviewSort.valueOf(bundle.getString("reviewSort", ReviewSort.RELEVANCE.name))
    )
}

internal fun ReviewFilters.putInto(intent: Intent) {
    intent.putExtra("reviewPattern", pattern)
    intent.putExtra("reviewGender", gender.name)
    intent.putExtra("reviewIncludeNeutral", includeNeutral)
    intent.putStringArrayListExtra("reviewOrigins", ArrayList(origins))
    intent.putExtra("reviewOriginsLogic", originsLogic.name)
    intent.putExtra("reviewSort", sort.name)
}

internal fun compareReviewItems(
    sort: ReviewSort,
    first: BabyName,
    second: BabyName,
    firstScore: Float,
    secondScore: Float,
    relevance: () -> Int
): Int {
    val result = when (sort) {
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
