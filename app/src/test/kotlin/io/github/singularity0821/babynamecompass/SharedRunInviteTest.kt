/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

class SharedRunInviteTest {
    @Test
    fun newInviteContainsNoBluetoothAddressAndRoundTrips() {
        val invite = SharedRunInvite(UUID.randomUUID().toString(), "a".repeat(64))

        assertEquals("BN2|${invite.sessionId}|${invite.secret}", invite.encode())
        assertEquals(invite, SharedRunInvite.decode(invite.encode()))
        assertNull(invite.legacyBluetoothAddress)
    }

    @Test
    fun legacyInviteKeepsItsDirectAddressForCompatibility() {
        val sessionId = UUID.randomUUID().toString()
        val invite = SharedRunInvite.decode(
            "BN1|$sessionId|AA:BB:CC:DD:EE:FF|${"b".repeat(64)}"
        )

        assertEquals(sessionId, invite.sessionId)
        assertEquals("AA:BB:CC:DD:EE:FF", invite.legacyBluetoothAddress)
    }

    @Test(expected = IllegalArgumentException::class)
    fun legacyInviteRejectsAndroidRedactedAddress() {
        SharedRunInvite(
            UUID.randomUUID().toString(),
            "c".repeat(64),
            "02:00:00:00:00:00"
        ).validate()
    }

    @Test
    fun serviceDiscoveryUuidIsUniqueToTheSharedRun() {
        val firstRun = UUID.randomUUID().toString()
        val secondRun = UUID.randomUUID().toString()

        assertEquals(UUID.fromString(firstRun), sharedRunServiceUuid(firstRun))
        assertNotEquals(sharedRunServiceUuid(firstRun), sharedRunServiceUuid(secondRun))
    }
}
