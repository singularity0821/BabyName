/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OriginGroupsTest {
    @Test
    fun groupsKnownOriginsByContinentAndExplicitTopics() {
        val groups = buildOriginGroups(
            listOf(
                "Great Britain",
                "India",
                "Anglo-Saxon Mythology",
                "Mythology",
                "Ancient Greek",
                "Astronomy",
                "History",
                "Literature",
                "Unknown"
            )
        ).associateBy { it.key }

        assertEquals(listOf("India"), groups.getValue(OriginGroupKey.ASIA).origins)
        assertEquals(listOf("Great Britain"), groups.getValue(OriginGroupKey.EUROPE).origins)
        assertEquals(
            listOf("Anglo-Saxon Mythology", "Mythology"),
            groups.getValue(OriginGroupKey.MYTHOLOGY).origins
        )
        assertEquals(listOf("Ancient Greek"), groups.getValue(OriginGroupKey.ANCIENT).origins)
        assertEquals(
            listOf("Astronomy", "History", "Literature", "Unknown"),
            groups.getValue(OriginGroupKey.OTHER).origins
        )
    }

    @Test
    fun unknownOriginRemainsAvailableWithoutInventedClassification() {
        val group = buildOriginGroups(listOf("A newly added origin")).single()

        assertEquals(OriginGroupKey.OTHER, group.key)
        assertEquals(listOf("A newly added origin"), group.origins)
    }

    @Test
    fun groupSelectionShowsUncheckedPartialAndCheckedStates() {
        val members = listOf("France", "Germany")

        assertEquals(
            OriginGroupCheckState.UNCHECKED,
            originGroupCheckState(emptySet(), members)
        )
        assertEquals(
            OriginGroupCheckState.INDETERMINATE,
            originGroupCheckState(setOf("France"), members)
        )
        assertEquals(
            OriginGroupCheckState.CHECKED,
            originGroupCheckState(members.toSet(), members)
        )
    }

    @Test
    fun togglingAGroupAddsOrRemovesOnlyItsOrigins() {
        val group = listOf("France", "Germany")
        val unrelated = "India"

        val selected = toggleOriginGroup(setOf(unrelated), group)
        assertEquals(setOf("France", "Germany", unrelated), selected)

        val deselected = toggleOriginGroup(selected, group)
        assertEquals(setOf(unrelated), deselected)
        assertFalse(deselected.contains("France"))
    }

    @Test
    fun togglingAPartiallySelectedGroupSelectsItsRemainingOrigins() {
        assertEquals(
            setOf("France", "Germany", "India"),
            toggleOriginGroup(setOf("France", "India"), listOf("France", "Germany"))
        )
        assertTrue(toggleOriginGroup(emptySet(), emptyList()).isEmpty())
    }
}
