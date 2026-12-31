/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val SHARED_RUN_LOG_TAG = "SharedRunBluetooth"

internal enum class SharedRunConnectionAction {
    INVITE,
    JOIN,
    SYNC
}

internal class SharedRunBluetoothServer(
    context: Context,
    initialSession: SharedRunSession,
    private val onListening: () -> Unit,
    private val onSessionChanged: (SharedRunSession) -> Unit,
    private val onWorkingChanged: (Boolean) -> Unit,
    private val onSyncCompleted: () -> Unit,
    private val onFailure: (Exception) -> Unit
) : Closeable {
    private val appContext = context.applicationContext
    private val adapter = requireBluetoothAdapter(context)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionLock = Any()
    private val serviceUuid = sharedRunServiceUuid(initialSession.id)
    private var serverSocket: BluetoothServerSocket? = null
    private var activeSocket: BluetoothSocket? = null
    @Volatile private var currentSession = initialSession
    @Volatile private var closed = false

    val invite = SharedRunInvite(
        sessionId = initialSession.id,
        secret = initialSession.pairingSecret
    ).also(SharedRunInvite::validate)

    fun start() {
        executor.execute {
            try {
                serverSocket = adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, serviceUuid)
                Log.i(SHARED_RUN_LOG_TAG, "Host RFCOMM listener started")
                mainHandler.post { if (!closed) onListening() }
                while (!closed) {
                    val socket = serverSocket?.accept() ?: break
                    activeSocket = socket
                    Log.i(SHARED_RUN_LOG_TAG, "Host accepted RFCOMM connection")
                    mainHandler.post { if (!closed) onWorkingChanged(true) }
                    try {
                        socket.use(::handleConnection)
                    } catch (error: Exception) {
                        Log.e(SHARED_RUN_LOG_TAG, "Host connection failed", error)
                        if (!closed) mainHandler.post { onFailure(error) }
                    } finally {
                        activeSocket = null
                        if (!closed) mainHandler.post { onWorkingChanged(false) }
                    }
                }
            } catch (error: Exception) {
                Log.e(SHARED_RUN_LOG_TAG, "Host RFCOMM listener failed", error)
                if (!closed) mainHandler.post { onFailure(error) }
            }
        }
    }

    fun updateSession(session: SharedRunSession) {
        synchronized(sessionLock) {
            require(session.id == currentSession.id) { "Cannot change the active shared run" }
            currentSession = session
        }
    }

    private fun handleConnection(socket: BluetoothSocket) {
        var stage = "reading the pairing request"
        try {
            val input = DataInputStream(socket.inputStream)
            val output = DataOutputStream(socket.outputStream)
            val hello = input.readUTF().split('|')
            require(hello.size == 4 && hello[0] == PROTOCOL_VERSION) { "Invalid nearby connection request" }
            val action = SharedRunConnectionAction.valueOf(hello[1])
            Log.i(SHARED_RUN_LOG_TAG, "Host received ${action.name} request")
            stage = "validating the invite"
            val session = synchronized(sessionLock) { currentSession }
            require(hello[2] == session.id && inviteSecretMatches(hello[3], session.pairingSecret)) {
                "This device does not have the matching shared-run invite"
            }

            when (action) {
                SharedRunConnectionAction.INVITE -> {
                    stage = "sending the invitation"
                    writePacket(output, session.invitationPacket())
                    stage = "confirming invitation delivery"
                    writeAcknowledgement(output, "INVITATION")
                    Log.i(SHARED_RUN_LOG_TAG, "Host sent invitation")
                }
                SharedRunConnectionAction.JOIN -> {
                    require(session.participantStates.size == 1) { "A partner has already joined this run" }
                    stage = "sending the invitation"
                    writePacket(output, session.invitationPacket())
                    stage = "confirming invitation delivery"
                    writeAcknowledgement(output, "INVITATION")
                    stage = "receiving the partner's join data"
                    val joined = mergeAndPersist(readPacket(input))
                    mainHandler.post { onSessionChanged(joined) }
                    stage = "confirming the join"
                    writeAcknowledgement(output, "JOINED")
                }
                SharedRunConnectionAction.SYNC -> {
                    require(session.partnerState != null) { "Join this run before syncing ratings" }
                    stage = "receiving rating progress"
                    val receivedProgress = mergeAndPersist(readPacket(input))
                    if (receivedProgress != session) mainHandler.post { onSessionChanged(receivedProgress) }
                    stage = "sending rating progress"
                    writePacket(output, synchronized(sessionLock) { currentSession.packet() })
                    stage = "confirming rating progress"
                    writeAcknowledgement(output, "SYNC_STATE")
                    stage = "receiving the final ratings"
                    val merged = mergeAndPersist(readPacket(input))
                    if (merged != receivedProgress) mainHandler.post { onSessionChanged(merged) }
                    stage = "confirming the completed sync"
                    writeAcknowledgement(output, "SYNCED")
                    mainHandler.post { if (!closed) onSyncCompleted() }
                }
            }
        } catch (error: Exception) {
            Log.e(SHARED_RUN_LOG_TAG, "Host request failed while $stage", error)
            throw IOException("Nearby connection failed while $stage: ${error.localizedMessage ?: error.javaClass.simpleName}", error)
        }
    }

    private fun mergeAndPersist(packet: SharedRunPacket): SharedRunSession = synchronized(sessionLock) {
        val current = currentSession
        val merged = current.merge(packet).session
        if (merged != current) {
            SharedRunStore.save(appContext, merged)
            currentSession = merged
        }
        merged
    }

    override fun close() {
        closed = true
        try {
            activeSocket?.close()
            serverSocket?.close()
        } finally {
            executor.shutdownNow()
        }
    }

    companion object {
        internal const val PROTOCOL_VERSION = "2"
        internal const val SERVICE_NAME = "BabyNameSharedRun"
        internal val LEGACY_SERVICE_UUID: UUID = UUID.fromString("541eb0e5-2d53-421b-9ddb-76b0e2d680ad")
    }
}

internal object SharedRunBluetoothClient {
    private val mainHandler = Handler(Looper.getMainLooper())

    fun requestInvitation(
        context: Context,
        invite: SharedRunInvite,
        onReceived: (SharedRunPacket) -> Unit,
        onFailure: (Exception) -> Unit
    ) = execute(context, invite, SharedRunConnectionAction.INVITE, null, null, { _, packet ->
        onReceived(requireNotNull(packet))
    }, onFailure)

    fun join(
        context: Context,
        invite: SharedRunInvite,
        participantLabel: String,
        onJoined: (SharedRunSession) -> Unit,
        onFailure: (Exception) -> Unit
    ) = execute(context, invite, SharedRunConnectionAction.JOIN, null, participantLabel, { session, _ ->
        onJoined(requireNotNull(session))
    }, onFailure)

    fun sync(
        context: Context,
        invite: SharedRunInvite,
        session: SharedRunSession,
        onSynced: (SharedRunSession) -> Unit,
        onFailure: (Exception) -> Unit
    ) = execute(context, invite, SharedRunConnectionAction.SYNC, session, null, { updated, _ ->
        onSynced(requireNotNull(updated))
    }, onFailure)

    private fun execute(
        context: Context,
        invite: SharedRunInvite,
        action: SharedRunConnectionAction,
        localSession: SharedRunSession?,
        participantLabel: String?,
        onSuccess: (SharedRunSession?, SharedRunPacket?) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        invite.validate()
        Thread {
            var stage = "checking Bluetooth"
            Log.i(SHARED_RUN_LOG_TAG, "Client starting ${action.name} request")
            try {
                val adapter = requireBluetoothAdapter(context)
                require(adapter.isEnabled) { "Turn on Bluetooth to connect" }
                val legacyAddress = invite.legacyBluetoothAddress
                val serviceUuid = if (legacyAddress == null) {
                    sharedRunServiceUuid(invite.sessionId)
                } else {
                    SharedRunBluetoothServer.LEGACY_SERVICE_UUID
                }
                stage = "connecting to the nearby phone"
                val socket = if (legacyAddress == null) {
                    connectToNearbyHost(context.applicationContext, adapter, serviceUuid)
                } else {
                    adapter.getRemoteDevice(legacyAddress).createRfcommSocketToServiceRecord(serviceUuid)
                }
                socket.use {
                    if (!it.isConnected) it.connect()
                    Log.i(SHARED_RUN_LOG_TAG, "Client connected to nearby phone")
                    val input = DataInputStream(it.inputStream)
                    val output = DataOutputStream(it.outputStream)
                    stage = "sending the pairing request"
                    output.writeUTF(
                        "${SharedRunBluetoothServer.PROTOCOL_VERSION}|${action.name}|${invite.sessionId}|${invite.secret}"
                    )
                    output.flush()
                    when (action) {
                        SharedRunConnectionAction.INVITE -> {
                            stage = "receiving the invitation"
                            val packet = readPacket(input)
                            Log.i(SHARED_RUN_LOG_TAG, "Client received invitation packet")
                            stage = "confirming invitation receipt"
                            readAcknowledgement(input, "INVITATION")
                            Log.i(SHARED_RUN_LOG_TAG, "Client received invitation acknowledgement")
                            rememberNearbyHost(context, it.remoteDevice)
                            mainHandler.post { onSuccess(null, packet) }
                        }
                        SharedRunConnectionAction.JOIN -> {
                            stage = "receiving the invitation"
                            val packet = readPacket(input)
                            stage = "confirming invitation receipt"
                            readAcknowledgement(input, "INVITATION")
                            stage = "preparing the partner's join data"
                            val joined = SharedRunSession.join(
                                packet,
                                requireNotNull(participantLabel),
                                invite.secret
                            )
                            stage = "sending the join data"
                            writePacket(output, joined.packet(includeManifest = true, includeRatings = false))
                            stage = "confirming the join"
                            readAcknowledgement(input, "JOINED")
                            SharedRunStore.save(context.applicationContext, joined)
                            rememberNearbyHost(context, it.remoteDevice)
                            mainHandler.post { onSuccess(joined, null) }
                        }
                        SharedRunConnectionAction.SYNC -> {
                            stage = "validating the saved run"
                            val session = requireNotNull(localSession)
                            require(session.id == invite.sessionId) { "This invite belongs to another shared run" }
                            require(session.pairingSecret == invite.secret) { "This invite does not match the saved run" }
                            stage = "sending rating progress"
                            writePacket(output, session.packet(includeRatings = false))
                            stage = "receiving rating progress"
                            val hostState = readPacket(input)
                            val updated = session.merge(hostState).session
                            stage = "confirming rating progress"
                            readAcknowledgement(input, "SYNC_STATE")
                            stage = "sending the final ratings"
                            writePacket(output, updated.packet())
                            stage = "confirming the completed sync"
                            readAcknowledgement(input, "SYNCED")
                            SharedRunStore.save(context.applicationContext, updated)
                            rememberNearbyHost(context, it.remoteDevice)
                            mainHandler.post { onSuccess(updated, null) }
                        }
                    }
                }
            } catch (error: Exception) {
                Log.e(SHARED_RUN_LOG_TAG, "Client ${action.name} request failed while $stage", error)
                val contextualError = IOException(
                    "Shared-run ${action.name} failed while $stage: ${error.localizedMessage ?: error.javaClass.simpleName}",
                    error
                )
                mainHandler.post { onFailure(contextualError) }
            }
        }.start()
    }
}

private const val MAX_FRAME_BYTES = 64 * 1024 * 1024
private const val BLUETOOTH_DISCOVERY_TIMEOUT_SECONDS = 35L
private const val MAX_DISCOVERED_BLUETOOTH_DEVICES = 128
private const val SHARED_RUN_BLUETOOTH_PREFERENCES = "shared_run_bluetooth"
private const val LAST_SUCCESSFUL_HOST_ADDRESS = "last_successful_host_address"

internal fun sharedRunServiceUuid(sessionId: String): UUID = UUID.fromString(sessionId)

private fun connectToNearbyHost(
    context: Context,
    adapter: BluetoothAdapter,
    serviceUuid: UUID
): BluetoothSocket {
    val preferences = context.getSharedPreferences(
        SHARED_RUN_BLUETOOTH_PREFERENCES,
        Context.MODE_PRIVATE
    )
    val cachedAddress = preferences.getString(LAST_SUCCESSFUL_HOST_ADDRESS, null)
    if (cachedAddress != null) {
        val socket = adapter.getRemoteDevice(cachedAddress)
            .createRfcommSocketToServiceRecord(serviceUuid)
        try {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            Log.i(SHARED_RUN_LOG_TAG, "Trying the last successful nearby phone")
            socket.connect()
            Log.i(SHARED_RUN_LOG_TAG, "Connected to the last successful nearby phone")
            return socket
        } catch (error: IOException) {
            Log.i(SHARED_RUN_LOG_TAG, "Last successful nearby phone unavailable; falling back to discovery", error)
            preferences.edit().remove(LAST_SUCCESSFUL_HOST_ADDRESS).apply()
            try {
                socket.close()
            } catch (closeError: IOException) {
                error.addSuppressed(closeError)
            }
        }
    }

    val devices = discoverBluetoothDevices(context, adapter)
    if (devices.isEmpty()) {
        throw IOException("No nearby Bluetooth devices found. Check Bluetooth and keep the host invite open.")
    }
    Log.i(SHARED_RUN_LOG_TAG, "Bluetooth discovery found ${devices.size} nearby device(s)")

    var lastError: IOException? = null
    devices.forEachIndexed { index, device ->
        val socket = device.createRfcommSocketToServiceRecord(serviceUuid)
        try {
            Log.i(SHARED_RUN_LOG_TAG, "Trying nearby device ${index + 1} of ${devices.size}")
            socket.connect()
            Log.i(SHARED_RUN_LOG_TAG, "Connected to nearby device ${index + 1}")
            return socket
        } catch (error: IOException) {
            Log.w(SHARED_RUN_LOG_TAG, "Nearby device ${index + 1} rejected RFCOMM connection", error)
            lastError = error
            try {
                socket.close()
            } catch (closeError: IOException) {
                error.addSuppressed(closeError)
            }
        }
    }
    throw IOException(
        "No nearby phone accepted this shared-run invite. Keep the host invite open and try again.",
        lastError
    )
}

private fun rememberNearbyHost(context: Context, device: BluetoothDevice) {
    context.applicationContext.getSharedPreferences(
        SHARED_RUN_BLUETOOTH_PREFERENCES,
        Context.MODE_PRIVATE
    ).edit().putString(LAST_SUCCESSFUL_HOST_ADDRESS, device.address).apply()
}

private fun discoverBluetoothDevices(context: Context, adapter: BluetoothAdapter): List<BluetoothDevice> {
    val devices = linkedMapOf<String, BluetoothDevice>()
    val discoveryFinished = CountDownLatch(1)
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    intent.bluetoothDeviceExtra()?.let { device ->
                        if (devices.size < MAX_DISCOVERED_BLUETOOTH_DEVICES) {
                            devices[device.address] = device
                        }
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> discoveryFinished.countDown()
            }
        }
    }
    val filter = IntentFilter().apply {
        addAction(BluetoothDevice.ACTION_FOUND)
        addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
    }
    ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
    val startedDiscovery = !adapter.isDiscovering
    try {
        if (startedDiscovery && !adapter.startDiscovery()) {
            throw IOException("Could not start Bluetooth discovery")
        }
        if (!discoveryFinished.await(BLUETOOTH_DISCOVERY_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            throw IOException("Bluetooth discovery timed out")
        }
        return devices.values.toList()
    } finally {
        if (startedDiscovery && adapter.isDiscovering) adapter.cancelDiscovery()
        context.unregisterReceiver(receiver)
    }
}

@Suppress("DEPRECATION")
private fun Intent.bluetoothDeviceExtra(): BluetoothDevice? =
    getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)

private fun writePacket(output: DataOutputStream, packet: SharedRunPacket) {
    val bytes = SharedRunCodec.encodePacket(packet)
    require(bytes.size in 1..MAX_FRAME_BYTES) { "Shared-run packet is too large" }
    output.writeInt(bytes.size)
    output.write(bytes)
    output.flush()
}

private fun writeAcknowledgement(output: DataOutputStream, stage: String) {
    output.writeUTF("BN2|ACK|$stage")
    output.flush()
}

private fun readAcknowledgement(input: DataInputStream, expectedStage: String) {
    require(input.readUTF() == "BN2|ACK|$expectedStage") {
        "Nearby phone did not confirm the $expectedStage step"
    }
}

private fun readPacket(input: DataInputStream): SharedRunPacket {
    val size = input.readInt()
    require(size in 1..MAX_FRAME_BYTES) { "Invalid shared-run packet size" }
    val bytes = ByteArray(size)
    input.readFully(bytes)
    return SharedRunCodec.decodePacket(bytes)
}

private fun inviteSecretMatches(provided: String, expected: String): Boolean =
    MessageDigest.isEqual(
        provided.toByteArray(StandardCharsets.US_ASCII),
        expected.toByteArray(StandardCharsets.US_ASCII)
    )

private fun requireBluetoothAdapter(context: Context): BluetoothAdapter =
    (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        ?: throw IllegalStateException("Bluetooth is not available on this device")
