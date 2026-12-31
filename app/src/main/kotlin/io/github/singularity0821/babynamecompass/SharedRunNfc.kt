/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import android.app.Activity
import android.content.Context
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.cardemulation.HostApduService
import android.nfc.tech.IsoDep
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import java.io.IOException
import java.nio.charset.StandardCharsets

internal object SharedRunNfc {
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var activeInvite: String? = null

    fun setActiveInvite(invite: SharedRunInvite?) {
        activeInvite = invite?.encode()
    }

    fun canHost(context: Context): Boolean =
        context.packageManager.hasSystemFeature("android.hardware.nfc.hce")

    fun activeInvitePayload(): ByteArray? =
        activeInvite?.toByteArray(StandardCharsets.US_ASCII)

    fun startReader(
        activity: Activity,
        onInvite: (SharedRunInvite) -> Unit,
        onFailure: (Exception) -> Unit
    ): (() -> Unit)? {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return null
        if (!adapter.isEnabled) return null
        val callback = NfcAdapter.ReaderCallback { tag ->
            try {
                val invite = readInvite(tag)
                mainHandler.post { onInvite(invite) }
            } catch (error: Exception) {
                mainHandler.post { onFailure(error) }
            }
        }
        adapter.enableReaderMode(
            activity,
            callback,
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
            null
        )
        return { adapter.disableReaderMode(activity) }
    }

    private fun readInvite(tag: Tag): SharedRunInvite {
        val isoDep = IsoDep.get(tag) ?: throw IOException("This NFC tag cannot exchange a shared-run invite")
        isoDep.timeout = 5_000
        isoDep.connect()
        return isoDep.use {
            val selected = it.transceive(SELECT_AID_APDU)
            requireSuccessfulApdu(selected)
            val response = it.transceive(READ_INVITE_APDU)
            requireSuccessfulApdu(response)
            require(response.size > STATUS_BYTES) { "The NFC device did not provide an invite" }
            val value = String(
                response,
                0,
                response.size - STATUS_BYTES,
                StandardCharsets.US_ASCII
            )
            SharedRunInvite.decode(value)
        }
    }

    private fun requireSuccessfulApdu(response: ByteArray) {
        require(response.size >= STATUS_BYTES &&
            response[response.size - 2] == SW_SUCCESS_HIGH &&
            response.last() == SW_SUCCESS_LOW) { "The NFC pairing request was rejected" }
    }

    private const val STATUS_BYTES = 2
    private const val SW_SUCCESS_HIGH: Byte = 0x90.toByte()
    private const val SW_SUCCESS_LOW: Byte = 0x00
    private val AID = byteArrayOf(0xF0.toByte(), 0x39, 0x41, 0x48, 0x14, 0x81.toByte(), 0x00)
    private val SELECT_AID_APDU = byteArrayOf(
        0x00, 0xA4.toByte(), 0x04, 0x00, AID.size.toByte()
    ) + AID
    private val READ_INVITE_APDU = byteArrayOf(0x80.toByte(), 0xCA.toByte(), 0x00, 0x00, 0x00)
}

class SharedRunHostApduService : HostApduService() {
    private var selected = false

    override fun processCommandApdu(commandApdu: ByteArray, extras: Bundle?): ByteArray {
        if (commandApdu.contentEquals(SELECT_AID_APDU)) {
            selected = true
            return SUCCESS
        }
        if (commandApdu.contentEquals(READ_INVITE_APDU)) {
            if (!selected) return CONDITIONS_NOT_SATISFIED
            val invite = SharedRunNfc.activeInvitePayload() ?: return CONDITIONS_NOT_SATISFIED
            if (invite.size > MAX_APDU_PAYLOAD) return WRONG_LENGTH
            return invite + SUCCESS
        }
        return FILE_NOT_FOUND
    }

    override fun onDeactivated(reason: Int) {
        selected = false
    }

    companion object {
        private const val MAX_APDU_PAYLOAD = 240
        private val SUCCESS = byteArrayOf(0x90.toByte(), 0x00)
        private val CONDITIONS_NOT_SATISFIED = byteArrayOf(0x69, 0x85.toByte())
        private val WRONG_LENGTH = byteArrayOf(0x67, 0x00)
        private val FILE_NOT_FOUND = byteArrayOf(0x6A, 0x82.toByte())
        private val AID = byteArrayOf(0xF0.toByte(), 0x39, 0x41, 0x48, 0x14, 0x81.toByte(), 0x00)
        private val SELECT_AID_APDU = byteArrayOf(
            0x00, 0xA4.toByte(), 0x04, 0x00, AID.size.toByte()
        ) + AID
        private val READ_INVITE_APDU = byteArrayOf(0x80.toByte(), 0xCA.toByte(), 0x00, 0x00, 0x00)
    }
}
