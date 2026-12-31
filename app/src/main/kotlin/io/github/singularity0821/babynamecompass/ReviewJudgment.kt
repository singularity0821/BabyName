/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

internal enum class ReviewJudgmentMode {
    STARS,
    REACTIONS
}

internal const val DEFAULT_HIDE_BELOW_RATING = 4f

internal enum class Reaction {
    PASS,
    MAYBE,
    LOVE
}

internal fun Reaction.toRating(): Float = when (this) {
    Reaction.PASS -> 1f
    Reaction.MAYBE -> 4f
    Reaction.LOVE -> 7f
}

internal fun ratingChoicesForMode(mode: ReviewJudgmentMode): Set<Float> = when (mode) {
    ReviewJudgmentMode.STARS -> (0..7).map { it.toFloat() }.toSet()
    ReviewJudgmentMode.REACTIONS -> setOf(
        Reaction.LOVE.toRating(),
        Reaction.MAYBE.toRating(),
        Reaction.PASS.toRating()
    )
}

internal fun hideBelowRatingOptions(mode: ReviewJudgmentMode): List<Float> = when (mode) {
    ReviewJudgmentMode.STARS -> (0..7).map { it.toFloat() }
    ReviewJudgmentMode.REACTIONS -> (listOf(0f) + ratingChoicesForMode(mode)).sorted()
}

internal fun ratingReaction(rating: Float): Reaction? = when (rating) {
    1f -> Reaction.PASS
    4f -> Reaction.MAYBE
    7f -> Reaction.LOVE
    else -> null
}

internal fun nearestRatingReaction(rating: Float): Reaction {
    require(isValidRatingCutoff(rating)) { "Invalid rating" }
    val passMaybeMidpoint = (Reaction.PASS.toRating() + Reaction.MAYBE.toRating()) / 2f
    val maybeLoveMidpoint = (Reaction.MAYBE.toRating() + Reaction.LOVE.toRating()) / 2f
    return when {
        rating < passMaybeMidpoint -> Reaction.PASS
        rating <= maybeLoveMidpoint -> Reaction.MAYBE
        else -> Reaction.LOVE
    }
}

internal fun initialJudgmentMode(hasExistingData: Boolean): ReviewJudgmentMode =
    if (hasExistingData) ReviewJudgmentMode.STARS else ReviewJudgmentMode.REACTIONS

internal fun savedJudgmentMode(value: String?): ReviewJudgmentMode =
    if (value == null) ReviewJudgmentMode.STARS else ReviewJudgmentMode.valueOf(value)

internal fun projectFileName(name: String): String? = when {
    name.endsWith(".baby") -> name
    name.endsWith(".baby.bak") -> name.removeSuffix(".bak")
    else -> null
}

internal fun activeJudgmentScores(scores: Map<Int, Float>): Map<Int, Float> = scores

internal fun isValidRatingCutoff(value: Float): Boolean =
    value.isFinite() && value in 0f..7f && (value * 2f) % 1f == 0f

internal fun isRatingVisible(score: Float?, hideBelowRating: Float): Boolean =
    score == null || score >= hideBelowRating

internal fun matchesRatingFilter(
    score: Float?,
    selectedRatings: Set<Float>,
    includeUnrated: Boolean
): Boolean {
    if (selectedRatings.isEmpty() && !includeUnrated) return true
    return if (score == null) includeUnrated else score in selectedRatings
}
