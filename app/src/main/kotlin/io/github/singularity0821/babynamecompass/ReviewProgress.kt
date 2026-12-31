/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

internal fun reviewedNamesCount(nameIds: Collection<Int>, scores: Map<Int, Float>): Int =
    nameIds.count(scores::containsKey)

internal fun reviewedPercent(ratedCount: Int, total: Int): Int =
    if (total <= 0) 0 else ratedCount.coerceIn(0, total) * 100 / total

internal fun reviewedFraction(ratedCount: Int, total: Int): Float =
    if (total <= 0) 0f else ratedCount.coerceIn(0, total).toFloat() / total
