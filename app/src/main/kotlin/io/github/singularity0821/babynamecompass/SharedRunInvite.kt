/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

internal data class SharedRunInvite(
    val sessionId: String,
    val secret: String,
    val legacyBluetoothAddress: String? = null
) {
    fun encode(): String {
        validate()
        return "BN2|$sessionId|$secret"
    }

    fun validate() {
        require(isUuid(sessionId)) { "Invalid invite session ID" }
        require(secret.matches(Regex("[0-9a-f]{64}"))) { "Invalid invite secret" }
        require(
            legacyBluetoothAddress == null ||
                (BLUETOOTH_ADDRESS.matches(legacyBluetoothAddress) &&
                    legacyBluetoothAddress != REDACTED_BLUETOOTH_ADDRESS)
        ) { "Invalid legacy Bluetooth address" }
    }

    companion object {
        private const val REDACTED_BLUETOOTH_ADDRESS = "02:00:00:00:00:00"
        private val BLUETOOTH_ADDRESS = Regex("(?:[0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}")

        fun decode(value: String): SharedRunInvite {
            val fields = value.split('|')
            val invite = when {
                fields.size == 3 && fields[0] == "BN2" ->
                    SharedRunInvite(fields[1], fields[2])
                fields.size == 4 && fields[0] == "BN1" ->
                    SharedRunInvite(fields[1], fields[3], fields[2])
                else -> throw IllegalArgumentException("Unsupported shared-run invite")
            }
            return invite.also(SharedRunInvite::validate)
        }
    }
}
