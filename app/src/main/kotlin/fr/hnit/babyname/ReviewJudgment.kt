/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

internal enum class ReviewJudgmentMode {
    STARS,
    REACTIONS
}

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

internal fun ratingReaction(rating: Float): Reaction? = when (rating) {
    1f -> Reaction.PASS
    4f -> Reaction.MAYBE
    7f -> Reaction.LOVE
    else -> null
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
