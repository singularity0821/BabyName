/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

internal enum class OriginGroupKey(val labelRes: Int) {
    AFRICA(R.string.origin_group_africa),
    ASIA(R.string.origin_group_asia),
    EUROPE(R.string.origin_group_europe),
    NORTH_AMERICA(R.string.origin_group_north_america),
    SOUTH_AMERICA(R.string.origin_group_south_america),
    OCEANIA(R.string.origin_group_oceania),
    ANTARCTICA(R.string.origin_group_antarctica),
    ANCIENT(R.string.origin_group_ancient),
    MYTHOLOGY(R.string.origin_group_mythology),
    OTHER(R.string.origin_group_other)
}

internal data class OriginGroup(
    val key: OriginGroupKey,
    val origins: List<String>
)

internal enum class OriginGroupCheckState {
    UNCHECKED,
    INDETERMINATE,
    CHECKED
}

private val continentByOrigin = mapOf(
    "Africa" to OriginGroupKey.AFRICA,
    "Albania" to OriginGroupKey.EUROPE,
    "Arabia/Persia" to OriginGroupKey.ASIA,
    "Armenia" to OriginGroupKey.ASIA,
    "Austria" to OriginGroupKey.EUROPE,
    "Azerbaijan" to OriginGroupKey.ASIA,
    "Belarus" to OriginGroupKey.EUROPE,
    "Belgium" to OriginGroupKey.EUROPE,
    "Bosnia and Herzegovina" to OriginGroupKey.EUROPE,
    "Bulgaria" to OriginGroupKey.EUROPE,
    "China" to OriginGroupKey.ASIA,
    "Croatia" to OriginGroupKey.EUROPE,
    "Czech Republic" to OriginGroupKey.EUROPE,
    "Denmark" to OriginGroupKey.EUROPE,
    "East Frisia" to OriginGroupKey.EUROPE,
    "Estonia" to OriginGroupKey.EUROPE,
    "Finland" to OriginGroupKey.EUROPE,
    "France" to OriginGroupKey.EUROPE,
    "Georgia" to OriginGroupKey.ASIA,
    "Germany" to OriginGroupKey.EUROPE,
    "Great Britain" to OriginGroupKey.EUROPE,
    "Greece" to OriginGroupKey.EUROPE,
    "Hungary" to OriginGroupKey.EUROPE,
    "Iceland" to OriginGroupKey.EUROPE,
    "India" to OriginGroupKey.ASIA,
    "Ireland" to OriginGroupKey.EUROPE,
    "Israel" to OriginGroupKey.ASIA,
    "Italy" to OriginGroupKey.EUROPE,
    "Japan" to OriginGroupKey.ASIA,
    "Kazakhstan" to OriginGroupKey.ASIA,
    "Korea" to OriginGroupKey.ASIA,
    "Kosovo" to OriginGroupKey.EUROPE,
    "Kyrgyzstan" to OriginGroupKey.ASIA,
    "Latvia" to OriginGroupKey.EUROPE,
    "Lithuania" to OriginGroupKey.EUROPE,
    "Luxembourg" to OriginGroupKey.EUROPE,
    "Macedonia" to OriginGroupKey.EUROPE,
    "Malta" to OriginGroupKey.EUROPE,
    "Moldova" to OriginGroupKey.EUROPE,
    "Montenegro" to OriginGroupKey.EUROPE,
    "Netherlands" to OriginGroupKey.EUROPE,
    "Norway" to OriginGroupKey.EUROPE,
    "Poland" to OriginGroupKey.EUROPE,
    "Portugal" to OriginGroupKey.EUROPE,
    "Romania" to OriginGroupKey.EUROPE,
    "Russia" to OriginGroupKey.EUROPE,
    "Serbia" to OriginGroupKey.EUROPE,
    "Slovakia" to OriginGroupKey.EUROPE,
    "Slovenia" to OriginGroupKey.EUROPE,
    "Spain" to OriginGroupKey.EUROPE,
    "Sri Lanka" to OriginGroupKey.ASIA,
    "Sweden" to OriginGroupKey.EUROPE,
    "Swiss" to OriginGroupKey.EUROPE,
    "Tajikistan" to OriginGroupKey.ASIA,
    "Turkey" to OriginGroupKey.ASIA,
    "Turkmenistan" to OriginGroupKey.ASIA,
    "U.S.A." to OriginGroupKey.NORTH_AMERICA,
    "Ukraine" to OriginGroupKey.EUROPE,
    "Uzbekistan" to OriginGroupKey.ASIA,
    "Vietnam" to OriginGroupKey.ASIA
)

private val groupOrder = OriginGroupKey.entries

private fun groupKeyForOrigin(origin: String): OriginGroupKey = when {
    origin == "Ancient" || origin.startsWith("Ancient ") -> OriginGroupKey.ANCIENT
    origin == "Mythology" || origin.endsWith(" Mythology") -> OriginGroupKey.MYTHOLOGY
    else -> continentByOrigin[origin] ?: OriginGroupKey.OTHER
}

internal fun buildOriginGroups(origins: List<String>): List<OriginGroup> {
    val grouped = origins.distinct().groupBy(::groupKeyForOrigin)
    return groupOrder.mapNotNull { key ->
        grouped[key]
            ?.sorted()
            ?.let { OriginGroup(key, it) }
    }
}

internal fun originGroupCheckState(
    selectedOrigins: Set<String>,
    groupOrigins: Collection<String>
): OriginGroupCheckState {
    val selectedCount = groupOrigins.count { it in selectedOrigins }
    return when {
        selectedCount == 0 -> OriginGroupCheckState.UNCHECKED
        selectedCount == groupOrigins.size -> OriginGroupCheckState.CHECKED
        else -> OriginGroupCheckState.INDETERMINATE
    }
}

internal fun toggleOriginGroup(
    selectedOrigins: Set<String>,
    groupOrigins: Collection<String>
): Set<String> {
    val group = groupOrigins.toSet()
    return if (group.isNotEmpty() && group.all { it in selectedOrigins }) {
        selectedOrigins - group
    } else {
        selectedOrigins + group
    }
}
