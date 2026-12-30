/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package fr.hnit.babyname

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import fr.hnit.babyname.ui.theme.BabyNameTheme
import kotlin.concurrent.thread

internal data class PendingSharedRunInvitation(
    val invite: SharedRunInvite,
    val packet: SharedRunPacket
)

internal fun sharedRunReviewMenuActions(mode: NameReviewMode): List<ReviewMenuAction> =
    reviewMenuActions(mode).filterNot { it == ReviewMenuAction.EDIT_FILTERS }

class SharedRunActivity : AppCompatActivity() {
    private val isLoading = mutableStateOf(true)
    private val sessions = mutableStateOf<List<SharedRunSession>>(emptyList())
    private val activeSession = mutableStateOf<SharedRunSession?>(null)
    private val pendingInvitation = mutableStateOf<PendingSharedRunInvitation?>(null)
    private val activeInvite = mutableStateOf<SharedRunInvite?>(null)
    private val isListening = mutableStateOf(false)
    private val isWorking = mutableStateOf(false)
    private val syncCompleted = mutableStateOf(false)
    private val judgmentMode = mutableStateOf(MainActivity.settings.judgmentMode)
    private val message = mutableStateOf<String?>(null)
    private var bluetoothServer: SharedRunBluetoothServer? = null
    private var stopNfcReader: (() -> Unit)? = null
    private var pendingBluetoothAction: (() -> Unit)? = null
    private var pendingBluetoothPermissions: List<String> = emptyList()
    private val discoverabilityHandler = Handler(Looper.getMainLooper())
    private var discoverabilityTimeout: Runnable? = null
    private var hostWorkingStartedAt = 0L
    private var pendingHostWorkingHide: Runnable? = null
    private var speechPreview: NameSpeechPreview? = null

    private val bluetoothPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val action = pendingBluetoothAction
            val requestedPermissions = pendingBluetoothPermissions
            pendingBluetoothAction = null
            pendingBluetoothPermissions = emptyList()
            val granted = requestedPermissions.all { permission ->
                results[permission] == true ||
                    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
            }
            if (granted && action != null) {
                action.invoke()
            } else {
                message.value = getString(R.string.shared_run_bluetooth_permission)
            }
        }

    private val discoverabilityLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_CANCELED) {
                stopHosting()
                message.value = getString(R.string.shared_run_discoverability_cancelled)
            } else {
                val server = bluetoothServer
                if (server == null) {
                    stopHosting()
                    message.value = getString(R.string.shared_run_error, "The pairing host stopped unexpectedly")
                } else {
                    SharedRunNfc.setActiveInvite(server.invite)
                    server.start()
                    scheduleDiscoverabilityExpiry()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i("SharedRunBluetooth", "SharedRunActivity created: ${System.identityHashCode(this)}")
        enableEdgeToEdge()
        supportActionBar?.hide()
        setContent {
            BabyNameTheme {
                SharedRunActivityContent(
                    loading = isLoading.value,
                    sessions = sessions.value,
                    session = activeSession.value,
                    startInReview = intent.getBooleanExtra(START_IN_REVIEW_EXTRA, false),
                    startInTopNames = intent.getBooleanExtra(START_IN_TOP_NAMES_EXTRA, false),
                    invite = activeInvite.value,
                    listening = isListening.value,
                    syncCompleted = syncCompleted.value,
                    working = isWorking.value,
                    pendingInvitation = pendingInvitation.value,
                    message = message.value,
                    judgmentMode = judgmentMode.value,
                    onOpenSession = ::openSession,
                    onCreateShortlist = {
                        startActivity(EditActivity.createSharedRunIntent(this))
                    },
                    onDeleteSession = ::deleteSession,
                    onScanQr = ::launchQrScanner,
                    onReadNfc = ::startNfcReader,
                    onStartPairing = { activeSession.value?.let(::prepareHostPairing) },
                    onSyncAgain = {
                        syncCompleted.value = false
                        message.value = null
                    },
                    onJoinInvitation = ::joinInvitation,
                    onDismissInvitation = { pendingInvitation.value = null },
                    onRate = ::rate,
                    onFinishRatings = ::finishRatings,
                    onEditRatings = ::editRatings,
                    onSpeak = ::speakName,
                    onCopyTopNames = ::copySharedRunTopNames,
                    onSearchWiktionary = ::searchWiktionary,
                    onDismissMessage = { message.value = null },
                    onClose = { finish() }
                )
            }
        }
        loadInitialContent()
    }

    private fun copySharedRunTopNames(names: List<TopNameRow>) {
        val emptyMessage = getString(
            if (MainActivity.settings.judgmentMode == ReviewJudgmentMode.STARS) {
                R.string.no_name_rated
            } else {
                R.string.no_reactions_shortlist
            }
        )
        val text = formatTopNames(names, emptyMessage) { getString(reactionLabel(it)) }
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("baby top10", text))
        Toast.makeText(this, R.string.text_copied, Toast.LENGTH_LONG).show()
    }

    private fun searchWiktionary(name: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(wiktionarySearchUrl(name))))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.review_no_browser, Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        judgmentMode.value = MainActivity.settings.judgmentMode
    }

    override fun onDestroy() {
        Log.i("SharedRunBluetooth", "SharedRunActivity destroyed: ${System.identityHashCode(this)}")
        stopNfcReader?.invoke()
        stopNfcReader = null
        clearDiscoverabilityTimeout()
        bluetoothServer?.close()
        bluetoothServer = null
        speechPreview?.close()
        speechPreview = null
        SharedRunNfc.setActiveInvite(null)
        super.onDestroy()
    }

    private fun loadInitialContent() {
        thread(name = "shared-run-load") {
            try {
                val projectPosition = intent.getIntExtra(PROJECT_POSITION_EXTRA, -1)
                val requestedId = intent.getStringExtra(SESSION_ID_EXTRA)
                val loadedSessions = SharedRunStore.loadAll(applicationContext).toMutableList()
                val selected = when {
                    projectPosition >= 0 -> {
                        val project = MainActivity.projects.getOrNull(projectPosition)
                            ?: throw IllegalArgumentException("The saved run is no longer available")
                        sharedRunForSourceProject(loadedSessions, project.iD) ?: run {
                            val manifest = sharedRunManifestFromProject(project, this)
                            sharedRunSessionFromProject(
                                project,
                                manifest,
                                project.nexts.distinct()
                            ).also {
                                SharedRunStore.save(applicationContext, it)
                                loadedSessions.add(it)
                            }
                        }
                    }
                    requestedId != null -> SharedRunStore.load(applicationContext, requestedId)
                        ?: throw IllegalArgumentException("The shared run is no longer available")
                    else -> null
                }
                runOnUiThread {
                    sessions.value = loadedSessions
                    isLoading.value = false
                    if (selected != null) openSession(selected)
                }
            } catch (error: Exception) {
                runOnUiThread {
                    isLoading.value = false
                    message.value = errorMessage(error)
                }
            }
        }
    }

    private fun openSession(session: SharedRunSession) {
        message.value = null
        syncCompleted.value = false
        activeSession.value = session
        pendingInvitation.value = null
        stopHosting()
    }

    private fun prepareHostPairing(session: SharedRunSession) {
        message.value = null
        syncCompleted.value = false
        runWithBluetoothPermission(makeDiscoverable = true) {
            stopHosting()
            try {
                val server = SharedRunBluetoothServer(
                    this,
                    session,
                    onListening = {
                        isListening.value = true
                        message.value = null
                    },
                    onSessionChanged = { updated -> acceptSession(updated, persist = true) },
                    onWorkingChanged = ::setHostWorking,
                    onSyncCompleted = {
                        syncCompleted.value = true
                    },
                    onFailure = { error ->
                        stopHosting()
                        message.value = errorMessage(error)
                    }
                )
                bluetoothServer = server
                activeInvite.value = server.invite
                discoverabilityLauncher.launch(
                    Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                        .putExtra(
                            BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,
                            DISCOVERABLE_DURATION_SECONDS
                        )
                )
            } catch (error: Exception) {
                stopHosting()
                message.value = errorMessage(error)
            }
        }
    }

    private fun stopHosting() {
        clearDiscoverabilityTimeout()
        pendingHostWorkingHide?.let(discoverabilityHandler::removeCallbacks)
        pendingHostWorkingHide = null
        hostWorkingStartedAt = 0L
        bluetoothServer?.close()
        bluetoothServer = null
        activeInvite.value = null
        isListening.value = false
        isWorking.value = false
        SharedRunNfc.setActiveInvite(null)
    }

    private fun setHostWorking(working: Boolean) {
        pendingHostWorkingHide?.let(discoverabilityHandler::removeCallbacks)
        pendingHostWorkingHide = null
        if (working) {
            hostWorkingStartedAt = SystemClock.elapsedRealtime()
            isWorking.value = true
            syncCompleted.value = false
            return
        }

        val elapsed = SystemClock.elapsedRealtime() - hostWorkingStartedAt
        hostWorkingStartedAt = 0L
        val remaining = MIN_HOST_WORKING_DISPLAY_MS - elapsed
        if (remaining <= 0L) {
            isWorking.value = false
        } else {
            val hide = Runnable {
                isWorking.value = false
                pendingHostWorkingHide = null
            }
            pendingHostWorkingHide = hide
            discoverabilityHandler.postDelayed(hide, remaining)
        }
    }

    private fun runWithBluetoothPermission(
        makeDiscoverable: Boolean = false,
        action: () -> Unit
    ) {
        val requiredPermissions = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                if (makeDiscoverable) {
                    add(Manifest.permission.BLUETOOTH_ADVERTISE)
                } else {
                    add(Manifest.permission.BLUETOOTH_SCAN)
                }
            } else if (!makeDiscoverable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }
        val missingPermissions = requiredPermissions.filter { permission ->
            ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED
        }
        if (missingPermissions.isNotEmpty()) {
            pendingBluetoothAction = action
            pendingBluetoothPermissions = missingPermissions
            bluetoothPermissionLauncher.launch(missingPermissions.toTypedArray())
        } else {
            action()
        }
    }

    private fun scheduleDiscoverabilityExpiry() {
        clearDiscoverabilityTimeout()
        val timeout = Runnable {
            isListening.value = false
            activeInvite.value = null
            SharedRunNfc.setActiveInvite(null)
            message.value = getString(R.string.shared_run_invite_expired)
        }
        discoverabilityTimeout = timeout
        discoverabilityHandler.postDelayed(
            timeout,
            DISCOVERABLE_DURATION_SECONDS * 1_000L
        )
    }

    private fun clearDiscoverabilityTimeout() {
        discoverabilityTimeout?.let(discoverabilityHandler::removeCallbacks)
        discoverabilityTimeout = null
    }

    private fun launchQrScanner() {
        message.value = null
        qrScannerLauncher.launch(
            ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt(getString(R.string.shared_run_scan_qr))
                .setBeepEnabled(false)
                .setOrientationLocked(true)
        )
    }

    private val qrScannerLauncher = registerForActivityResult(ScanContract()) { result ->
        val contents = result.contents ?: run {
            Log.i("SharedRunBluetooth", "QR scanner returned without contents")
            return@registerForActivityResult
        }
        try {
            val invite = SharedRunInvite.decode(contents)
            Log.i("SharedRunBluetooth", "QR invite decoded")
            connectToInvite(invite)
        } catch (error: Exception) {
            Log.e("SharedRunBluetooth", "QR invite could not be decoded", error)
            message.value = errorMessage(error)
        }
    }

    private fun startNfcReader() {
        message.value = null
        stopNfcReader?.invoke()
        stopNfcReader = SharedRunNfc.startReader(
            this,
            onInvite = { invite ->
                stopNfcReader?.invoke()
                stopNfcReader = null
                connectToInvite(invite)
            },
            onFailure = { error ->
                stopNfcReader?.invoke()
                stopNfcReader = null
                message.value = errorMessage(error)
            }
        )
        if (stopNfcReader == null) message.value = getString(R.string.shared_run_nfc_unavailable)
    }

    private fun connectToInvite(invite: SharedRunInvite) {
        message.value = null
        Log.i("SharedRunBluetooth", "Starting QR/NFC invite connection")
        runWithBluetoothPermission { connectToInviteWithPermission(invite) }
    }

    private fun connectToInviteWithPermission(invite: SharedRunInvite) {
        val session = activeSession.value
        if (session != null) {
            if (session.id != invite.sessionId || session.localParticipantId == session.manifest.owner.id) {
                message.value = getString(R.string.shared_run_nfc_unavailable)
                return
            }
            isWorking.value = true
            syncCompleted.value = false
            SharedRunBluetoothClient.sync(
                this,
                invite,
                session,
                onSynced = { updated ->
                    isWorking.value = false
                    syncCompleted.value = true
                    acceptSession(updated, persist = true)
                },
                onFailure = ::showConnectionError
            )
        } else {
            isWorking.value = true
            SharedRunBluetoothClient.requestInvitation(
                this,
                invite,
                onReceived = { packet ->
                    Log.i("SharedRunBluetooth", "Invitation callback reached activity ${System.identityHashCode(this)}")
                    isWorking.value = false
                    pendingInvitation.value = PendingSharedRunInvitation(invite, packet)
                },
                onFailure = ::showConnectionError
            )
        }
    }

    private fun joinInvitation(pending: PendingSharedRunInvitation) {
        message.value = null
        isWorking.value = true
        SharedRunBluetoothClient.join(
            this,
            pending.invite,
            getString(R.string.shared_run_parent_two),
            onJoined = { joined ->
                isWorking.value = false
                pendingInvitation.value = null
                acceptSession(joined, persist = true)
                activeSession.value = joined
            },
            onFailure = ::showConnectionError
        )
    }

    private fun showConnectionError(error: Exception) {
        isWorking.value = false
        Log.e("SharedRunBluetooth", "Invite connection failed", error)
        message.value = errorMessage(error)
    }

    private fun rate(candidateId: String, value: Float, reaction: Reaction?): Boolean {
        val session = activeSession.value ?: return false
        message.value = null
        syncCompleted.value = false
        try {
            val updated = session.rate(candidateId, value, reaction)
            SharedRunStore.saveRating(applicationContext, updated, candidateId)
            acceptSession(updated, persist = false)
            return true
        } catch (error: Exception) {
            message.value = errorMessage(error)
            return false
        }
    }

    private fun finishRatings(): Boolean {
        val session = activeSession.value ?: return false
        message.value = null
        syncCompleted.value = false
        try {
            val updated = session.markFinished()
            SharedRunStore.saveMetadata(applicationContext, updated)
            acceptSession(updated, persist = false)
            return true
        } catch (error: Exception) {
            message.value = errorMessage(error)
            return false
        }
    }

    private fun speakName(name: String) {
        val preview = speechPreview ?: createNameSpeechPreview(this).also {
            speechPreview = it
        }
        preview.preview(name)
    }

    private fun editRatings(): Boolean {
        val session = activeSession.value ?: return false
        message.value = null
        syncCompleted.value = false
        try {
            val updated = session.reopenRatings()
            SharedRunStore.saveMetadata(applicationContext, updated)
            acceptSession(updated, persist = false)
            return true
        } catch (error: Exception) {
            message.value = errorMessage(error)
            return false
        }
    }

    private fun deleteSession(session: SharedRunSession) {
        message.value = null
        try {
            SharedRunStore.delete(applicationContext, session.id)
            sessions.value = sessions.value.filterNot { it.id == session.id }
            if (activeSession.value?.id == session.id) {
                stopHosting()
                activeSession.value = null
            }
            message.value = null
        } catch (error: Exception) {
            message.value = errorMessage(error)
        }
    }

    private fun acceptSession(session: SharedRunSession, persist: Boolean) {
        try {
            if (activeSession.value?.id != session.id) syncCompleted.value = false
            if (persist) SharedRunStore.save(applicationContext, session)
            activeSession.value = session
            sessions.value = sessions.value.filterNot { it.id == session.id } + session
            bluetoothServer?.updateSession(session)
            message.value = null
        } catch (error: Exception) {
            message.value = errorMessage(error)
        }
    }

    private fun errorMessage(error: Exception): String = when (error.message) {
        "Bluetooth is not available on this device" -> getString(R.string.shared_run_bluetooth_unavailable)
        "Turn on Bluetooth to connect" -> getString(R.string.shared_run_bluetooth_disabled)
        "No nearby Bluetooth devices found. Check Bluetooth and keep the host invite open." ->
            getString(R.string.shared_run_no_bluetooth_devices)
        "No nearby phone accepted this shared-run invite. Keep the host invite open and try again." ->
            getString(R.string.shared_run_invite_not_found)
        "Bluetooth discovery timed out" -> getString(R.string.shared_run_discovery_timed_out)
        "Could not start Bluetooth discovery" -> getString(R.string.shared_run_discovery_failed)
        else -> getString(R.string.shared_run_error, error.localizedMessage ?: error.javaClass.simpleName)
    }

    companion object {
        private const val MIN_HOST_WORKING_DISPLAY_MS = 500L
        private const val DISCOVERABLE_DURATION_SECONDS = 120
        private const val PROJECT_POSITION_EXTRA = "shared_run_project_position"
        private const val SESSION_ID_EXTRA = "shared_run_session_id"
        private const val START_IN_REVIEW_EXTRA = "shared_run_start_in_review"
        private const val START_IN_TOP_NAMES_EXTRA = "shared_run_start_in_top_names"

        fun createIntent(context: Context, projectPosition: Int): Intent =
            Intent(context, SharedRunActivity::class.java)
                .putExtra(PROJECT_POSITION_EXTRA, projectPosition)

        fun listIntent(context: Context): Intent = Intent(context, SharedRunActivity::class.java)

        fun openIntent(context: Context, sessionId: String): Intent =
            Intent(context, SharedRunActivity::class.java)
                .putExtra(SESSION_ID_EXTRA, sessionId)

        fun reviewIntent(context: Context, sessionId: String): Intent =
            openIntent(context, sessionId)
                .putExtra(START_IN_REVIEW_EXTRA, true)

        fun topNamesIntent(context: Context, sessionId: String): Intent =
            openIntent(context, sessionId)
                .putExtra(START_IN_TOP_NAMES_EXTRA, true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SharedRunActivityContent(
    loading: Boolean,
    sessions: List<SharedRunSession>,
    session: SharedRunSession?,
    startInReview: Boolean,
    startInTopNames: Boolean = false,
    invite: SharedRunInvite?,
    listening: Boolean,
    syncCompleted: Boolean,
    working: Boolean,
    pendingInvitation: PendingSharedRunInvitation?,
    message: String?,
    judgmentMode: ReviewJudgmentMode,
    onOpenSession: (SharedRunSession) -> Unit,
    onCreateShortlist: () -> Unit,
    onDeleteSession: (SharedRunSession) -> Unit,
    onScanQr: () -> Unit,
    onReadNfc: () -> Unit,
    onStartPairing: () -> Unit,
    onSyncAgain: () -> Unit,
    onJoinInvitation: (PendingSharedRunInvitation) -> Unit,
    onDismissInvitation: () -> Unit,
    onRate: (String, Float, Reaction?) -> Boolean,
    onFinishRatings: () -> Boolean,
    onEditRatings: () -> Boolean,
    onSpeak: (String) -> Unit,
    onCopyTopNames: (List<TopNameRow>) -> Unit,
    onSearchWiktionary: (String) -> Unit,
    onDismissMessage: () -> Unit,
    onClose: () -> Unit
) {
    var sessionToDelete by remember { mutableStateOf<SharedRunSession?>(null) }
    var reviewing by remember(session?.id, startInReview, startInTopNames) {
        mutableStateOf(startInReview || startInTopNames)
    }
    var showingTopNames by remember(session?.id, startInTopNames) {
        mutableStateOf(startInTopNames)
    }
    var viewingResults by remember(session?.id) { mutableStateOf(false) }
    val showingResults = viewingResults && session?.readyForResults() == true
    BackHandler(enabled = reviewing || showingResults) {
        when {
            showingTopNames && startInTopNames -> onClose()
            showingTopNames -> showingTopNames = false
            reviewing -> reviewing = false
            else -> viewingResults = false
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (session != null && reviewing && !showingTopNames) {
            SharedRunReviewContent(
                session = session,
                working = working,
                onRate = onRate,
                onFinishRatings = onFinishRatings,
                onBack = { reviewing = false },
                onSpeak = onSpeak,
                onShowTopNames = { showingTopNames = true },
                modifier = Modifier.fillMaxSize()
            )
        } else if (session != null && reviewing && showingTopNames) {
            SharedRunTopNamesContent(
                session = session,
                judgmentMode = judgmentMode,
                onBack = {
                    if (startInTopNames) onClose() else showingTopNames = false
                },
                onCopy = onCopyTopNames,
                onSpeak = onSpeak,
                onSearchWiktionary = onSearchWiktionary
            )
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = stringResource(
                                    when {
                                        showingResults -> R.string.shared_run_results_title
                                        session == null -> R.string.shared_runs_title
                                        else -> R.string.shared_run_title
                                    }
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            TextButton(onClick = {
                                if (showingResults) viewingResults = false else onClose()
                            }) {
                                Text("‹", style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                    )
                }
            ) { padding ->
                when {
                    loading -> LoadingSharedRuns(Modifier.padding(padding))
                    pendingInvitation != null -> InvitationConfirmation(
                        pendingInvitation,
                        working,
                        onJoinInvitation,
                        onDismissInvitation,
                        Modifier.padding(padding)
                    )
                    session != null && showingResults -> SharedRunResultsContent(
                        matches = session.matches(),
                        judgmentMode = judgmentMode,
                        onSpeak = onSpeak,
                        onSearchWiktionary = onSearchWiktionary,
                        modifier = Modifier.padding(padding)
                    )
                    session != null -> SharedRunOverviewContent(
                        session = session,
                        invite = invite,
                        listening = listening,
                        syncCompleted = syncCompleted,
                        working = working,
                        onScanQr = onScanQr,
                        onReadNfc = onReadNfc,
                        onStartPairing = onStartPairing,
                        onSyncAgain = onSyncAgain,
                        onOpenReview = { reviewing = true },
                        onShowResults = { viewingResults = true },
                        onEditRatings = onEditRatings,
                        modifier = Modifier.padding(padding)
                    )
                    else -> SharedRunListContent(
                        sessions = sessions,
                        working = working,
                        onOpenSession = onOpenSession,
                        onCreateShortlist = onCreateShortlist,
                        onRequestDelete = { sessionToDelete = it },
                        onScanQr = onScanQr,
                        onReadNfc = onReadNfc,
                        modifier = Modifier.padding(padding)
                    )
                }
            }
        }
        SharedRunSnackbar(
            message = message,
            onDismissMessage = onDismissMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
    sessionToDelete?.let { deleting ->
        DestructiveConfirmationDialog(
            title = stringResource(R.string.shared_run_delete_title),
            message = stringResource(R.string.shared_run_delete_message, deleting.manifest.title),
            confirmLabel = stringResource(R.string.shared_run_delete_action),
            cancelLabel = stringResource(R.string.backup_back),
            onConfirm = {
                onDeleteSession(deleting)
                sessionToDelete = null
            },
            onDismissRequest = { sessionToDelete = null }
        )
    }
}

@Composable
private fun LoadingSharedRuns(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(0.65f))
    }
}

@Composable
private fun SharedRunListContent(
    sessions: List<SharedRunSession>,
    working: Boolean,
    onOpenSession: (SharedRunSession) -> Unit,
    onCreateShortlist: () -> Unit,
    onRequestDelete: (SharedRunSession) -> Unit,
    onScanQr: () -> Unit,
    onReadNfc: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                stringResource(R.string.shared_run_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            SharedRunStartActions(
                working = working,
                onCreateShortlist = onCreateShortlist,
                onScanQr = onScanQr,
                onReadNfc = onReadNfc
            )
        }
        if (sessions.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(R.string.shared_runs_empty),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        stringResource(R.string.shared_runs_empty_description),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            item {
                Text(
                    stringResource(R.string.shared_runs_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(sessions, key = { it.id }) { saved ->
                SharedRunListItem(saved, onOpenSession, onRequestDelete)
            }
        }
    }
}

@Composable
private fun SharedRunListItem(
    session: SharedRunSession,
    onOpenSession: (SharedRunSession) -> Unit,
    onRequestDelete: (SharedRunSession) -> Unit
) {
    val context = LocalContext.current
    val (rated, total) = session.progress(session.localParticipantId)
    val status = when {
        session.readyForResults() -> stringResource(R.string.shared_run_partner_finished)
        session.partnerState == null -> stringResource(R.string.shared_run_host_instructions)
        else -> stringResource(R.string.shared_run_partner_waiting)
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(session.manifest.title, style = MaterialTheme.typography.titleMedium)
            Text(
                context.getString(R.string.shared_run_progress, rated, total),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onOpenSession(session) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.shared_run_open))
                }
                TextButton(
                    onClick = { onRequestDelete(session) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.shared_run_delete_action))
                }
            }
        }
    }
}

@Composable
internal fun SharedRunStartActions(
    working: Boolean,
    onCreateShortlist: () -> Unit,
    onScanQr: () -> Unit,
    onReadNfc: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.shared_run_start_title),
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            stringResource(R.string.shared_run_start_description),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = onCreateShortlist,
            enabled = !working,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
            Text(stringResource(R.string.shared_run_create_shortlist))
        }
        Text(
            stringResource(R.string.shared_run_join_partner),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp)
        )
        OutlinedButton(
            onClick = onScanQr,
            enabled = !working,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
            Text(stringResource(R.string.shared_run_scan_qr))
        }
        OutlinedButton(
            onClick = onReadNfc,
            enabled = !working,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
            Text(stringResource(R.string.shared_run_scan_nfc))
        }
        if (working) {
            SharedRunWorkingIndicator()
        }
    }
}

@Composable
private fun PairingActions(
    working: Boolean,
    onScanQr: () -> Unit,
    onReadNfc: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onScanQr,
            enabled = !working,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
            Text(stringResource(R.string.shared_run_scan_qr))
        }
        OutlinedButton(
            onClick = onReadNfc,
            enabled = !working,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
            Text(stringResource(R.string.shared_run_scan_nfc))
        }
        if (working) {
            SharedRunWorkingIndicator()
        }
    }
}

@Composable
private fun SharedRunWorkingIndicator(label: String? = null) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppLoadingIndicator(
                modifier = Modifier
                    .size(36.dp)
                    .testTag("shared-run-loading-indicator")
            )
            Text(
                label ?: stringResource(R.string.shared_run_working),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun SharedRunSnackbar(
    message: String?,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hostState = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        hostState.currentSnackbarData?.dismiss()
        if (message != null) {
            hostState.showSnackbar(message, duration = SnackbarDuration.Long)
            onDismissMessage()
        }
    }
    SnackbarHost(hostState = hostState, modifier = modifier)
}

@Composable
private fun InvitationConfirmation(
    pending: PendingSharedRunInvitation,
    working: Boolean,
    onJoinInvitation: (PendingSharedRunInvitation) -> Unit,
    onDismissInvitation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val manifest = pending.packet.manifest
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(stringResource(R.string.shared_run_join_title), style = MaterialTheme.typography.headlineSmall)
        }
        item {
            Text(
                stringResource(
                    R.string.shared_run_join_message,
                    manifest?.title.orEmpty(),
                    manifest?.candidates?.size ?: 0
                ),
                style = MaterialTheme.typography.bodyLarge
            )
        }
        if (working) item { SharedRunWorkingIndicator() }
        item {
            Button(
                onClick = { onJoinInvitation(pending) },
                enabled = !working,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) {
                Text(stringResource(R.string.shared_run_join_action))
            }
        }
        item {
            TextButton(onClick = onDismissInvitation, enabled = !working) {
                Text(stringResource(R.string.backup_back))
            }
        }
    }
}

@Composable
internal fun SharedRunReviewContent(
    session: SharedRunSession,
    working: Boolean,
    onRate: (String, Float, Reaction?) -> Boolean,
    onFinishRatings: () -> Boolean,
    onBack: () -> Unit,
    onSpeak: (String) -> Unit,
    onShowTopNames: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val candidates = remember(session.manifest) {
        sharedRunReviewCandidates(session.manifest)
    }
    val meaningDatabase = remember(session.id) { NameMeaningDatabase.load(context) }
    val candidatesByReviewId = remember(candidates) { candidates.associateBy { it.reviewId } }
    val reviewIdByCandidateId = remember(candidates) { candidates.associate { it.candidateId to it.reviewId } }
    val scores = remember(session.localState.ratings, reviewIdByCandidateId) {
        session.localState.ratings.mapNotNull { (candidateId, rating) ->
            val reviewId = reviewIdByCandidateId[candidateId]
            if (reviewId == null || rating.value == null) null else reviewId to rating.value
        }.toMap()
    }
    val judgmentMode = MainActivity.settings.judgmentMode
    var filters by remember(session.id) {
        mutableStateOf(ReviewFilters(hideBelowRating = MainActivity.settings.hideBelowRating))
    }
    var viewMode by remember(session.id) {
        mutableStateOf(ReviewModePreference.get(context))
    }
    var randomSeed by remember(session.id) { mutableStateOf(System.nanoTime()) }
    var activeReviewId by remember(session.id) { mutableStateOf<Int?>(null) }
    var scrollTarget by remember(session.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    val allIds = remember(candidates) { candidates.map { it.reviewId } }
    val names = remember(candidates) { candidates.associate { it.reviewId to it.name } }
    val visibleIds = remember(allIds, scores, filters, judgmentMode, names) {
        visibleReviewIds(allIds, scores, filters, judgmentMode) { names.getValue(it) }
    }
    val patternWords = remember(filters.pattern) {
        filters.pattern.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    }
    val similarityScores = remember(candidates, scores, judgmentMode, filters.sort) {
        if (filters.sort != ReviewSort.RELEVANCE) {
            emptyMap()
        } else {
            val sources = scores.mapNotNull { (reviewId, score) ->
                if (judgmentMode == ReviewJudgmentMode.REACTIONS && score <= Reaction.PASS.toRating()) {
                    null
                } else {
                    names[reviewId]?.let { it to score }
                }
            }
            buildReviewSimilarityScores(candidates.map { it.name }, sources)
        }
    }
    val sortedIds = remember(
        visibleIds,
        scores,
        filters.sort,
        randomSeed,
        patternWords,
        similarityScores,
        names
    ) {
        sortReviewSnapshot(visibleIds) { firstId, secondId ->
            val first = names.getValue(firstId)
            val second = names.getValue(secondId)
            compareReviewItems(
                filters.sort,
                first,
                second,
                scores[firstId] ?: 0f,
                scores[secondId] ?: 0f,
                randomSeed = randomSeed
            ) {
                val firstMatchLength = ReviewActivity.getMatches(first.name, patternWords)
                    .sumOf { it.length }
                val secondMatchLength = ReviewActivity.getMatches(second.name, patternWords)
                    .sumOf { it.length }
                if (firstMatchLength != secondMatchLength) {
                    secondMatchLength - firstMatchLength
                } else {
                    val firstScore = ((scores[firstId] ?: 0f) * 2f).toInt()
                    val secondScore = ((scores[secondId] ?: 0f) * 2f).toInt()
                    if (firstScore != secondScore) {
                        secondScore - firstScore
                    } else {
                        val firstSimilarity = similarityScores[firstId] ?: ReviewSimilarityScore(0, 0)
                        val secondSimilarity = similarityScores[secondId] ?: ReviewSimilarityScore(0, 0)
                        if (firstSimilarity.soundex != secondSimilarity.soundex) {
                            secondSimilarity.soundex - firstSimilarity.soundex
                        } else {
                            secondSimilarity.origin - firstSimilarity.origin
                        }
                    }
                }
            }
        }
    }
    val matchCount = remember(visibleIds, patternWords, names) {
        visibleIds.count { id ->
            ReviewActivity.getMatches(names.getValue(id).name, patternWords).isNotEmpty()
        }
    }
    val origins = remember(candidates, context) {
        candidates.flatMap { it.name.origins.asList() }
            .map { it.name }
            .distinct()
            .sortedBy { Origins.getLocaleOriginName(context, it) }
    }
    val searchCandidates = remember(candidates) {
        candidates.map { it.reviewId to it.name.name }
    }
    val selectedReviewId = activeReviewId?.takeIf { it in sortedIds } ?: sortedIds.firstOrNull()
    val selectedCandidate = selectedReviewId?.let(candidatesByReviewId::get)
    val selectedPosition = selectedReviewId?.let(sortedIds::indexOf) ?: -1
    val ratingCount = session.localState.ratedCount

    fun selectCandidate(reviewId: Int) {
        val candidate = candidatesByReviewId[reviewId] ?: return
        if (!filters.matcher()(candidate.name)) {
            filters = filters.copy(
                gender = BabyNameProject.GenderSelection.ALL,
                includeNeutral = false,
                origins = emptySet()
            )
        }
        activeReviewId = reviewId
        scrollTarget = reviewId to ((scrollTarget?.second ?: 0) + 1)
    }

    fun selectRelative(step: Int) {
        val index = selectedPosition
        if (index >= 0) sortedIds.getOrNull(index + step)?.let { activeReviewId = it }
    }

    fun rateListCandidate(reviewId: Int, value: Float, reaction: Reaction?): Boolean {
        val candidate = candidatesByReviewId[reviewId] ?: return false
        val saved = onRate(candidate.candidateId, value, reaction)
        if (saved && MainActivity.settings.nextOnRating) {
            val currentIndex = sortedIds.indexOf(reviewId)
            if (currentIndex >= 0) {
                sortedIds.getOrNull(currentIndex + 1)?.let { nextId ->
                    activeReviewId = nextId
                    scrollTarget = nextId to ((scrollTarget?.second ?: 0) + 1)
                }
            }
        }
        return saved
    }

    fun changeViewMode(mode: NameReviewMode) {
        viewMode = mode
        ReviewModePreference.set(context, mode)
    }

    fun changeFilters(updated: ReviewFilters) {
        filters = updated
        if (updated.sort == ReviewSort.RANDOM) randomSeed = System.nanoTime()
    }

    fun onReviewMenuAction(action: ReviewMenuAction) {
        when (action) {
            ReviewMenuAction.SHUFFLE -> changeFilters(filters.copy(sort = ReviewSort.RANDOM))
            ReviewMenuAction.JUMP_START -> sortedIds.firstOrNull()?.let(::selectCandidate)
            ReviewMenuAction.JUMP_END -> sortedIds.lastOrNull()?.let(::selectCandidate)
            ReviewMenuAction.SETTINGS -> context.startActivity(
                Intent(context, SettingsHubActivity::class.java)
            )
            ReviewMenuAction.TOP_NAMES -> onShowTopNames()
            ReviewMenuAction.EDIT_FILTERS -> Unit
        }
    }

    fun finishReview() {
        if (onFinishRatings()) onBack()
    }

    fun searchWiktionary(name: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(wiktionarySearchUrl(name))))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.review_no_browser, Toast.LENGTH_LONG).show()
        }
    }

    if (viewMode == NameReviewMode.FLIP) {
        val rating = selectedCandidate?.let {
            session.localState.ratings[it.candidateId]
        }
        FlipReviewScreen(
            title = session.manifest.title,
            name = selectedCandidate?.name?.name,
            details = selectedCandidate?.name?.origins?.joinToString(", ") { it.name }.orEmpty(),
            meaning = selectedCandidate?.name?.let { meaningDatabase.find(it.name) },
            position = (selectedPosition + 1).coerceAtLeast(0),
            total = sortedIds.size,
            candidateCount = candidates.size,
            ratedCount = ratingCount,
            revision = session.localState.revision.hashCode(),
            rating = rating?.value ?: 0f,
            judgmentMode = judgmentMode,
            reaction = rating?.reaction ?: rating?.value?.let(::ratingReaction),
            canGoPrevious = selectedPosition > 0,
            canGoNext = selectedPosition >= 0 && selectedPosition + 1 < sortedIds.size,
            candidates = searchCandidates,
            filters = filters,
            origins = origins,
            onSelectCandidate = ::selectCandidate,
            onAddCandidate = { false },
            onBack = onBack,
            onPrevious = { selectRelative(-1) },
            onNext = { selectRelative(1) },
            onFiltersChange = ::changeFilters,
            onSpeak = onSpeak,
            onSearchWiktionary = ::searchWiktionary,
            onRatingChange = { value ->
                selectedCandidate?.let { candidate ->
                    if (onRate(candidate.candidateId, value, null) &&
                        MainActivity.settings.nextOnRating
                    ) {
                        selectRelative(1)
                    }
                }
            },
            onReactionChange = { reaction ->
                selectedCandidate?.let { candidate ->
                    if (onRate(candidate.candidateId, reaction.toRating(), reaction) &&
                        MainActivity.settings.nextOnRating
                    ) {
                        selectRelative(1)
                    }
                }
            },
            onMenuAction = ::onReviewMenuAction,
            viewMode = viewMode,
            onViewModeChange = ::changeViewMode,
            menuActions = sharedRunReviewMenuActions(viewMode),
            allowAddingCandidates = false,
            onFinish = ::finishReview,
            finishEnabled = !working,
            genderIcon = selectedCandidate?.name?.let(::reviewGenderIcon),
            autoAdvanceOnRating = MainActivity.settings.nextOnRating,
            onReactionSwipe = { reaction, _ ->
                selectedCandidate?.let { candidate ->
                    if (onRate(candidate.candidateId, reaction.toRating(), reaction) &&
                        MainActivity.settings.nextOnRating
                    ) {
                        selectRelative(1)
                    }
                }
            },
            cardKey = selectedReviewId
        )
    } else {
        ListReviewScreen(
            title = session.manifest.title,
            filters = filters,
            origins = origins,
            matchCount = matchCount,
            total = candidates.size,
            ratedCount = ratingCount,
            sortRevision = filters.hashCode(),
            items = sortedIds,
            itemForId = { reviewId ->
                val candidate = candidatesByReviewId.getValue(reviewId)
                val rating = session.localState.ratings[candidate.candidateId]
                ReviewListItem(
                    id = reviewId,
                    name = candidate.name.name,
                    details = candidate.name.origins.joinToString(", ") { it.name },
                    score = rating?.value ?: 0f,
                    matchRanges = ReviewActivity.getMatches(candidate.name.name, patternWords),
                    reaction = rating?.reaction ?: rating?.value?.let(::ratingReaction),
                    meaning = meaningDatabase.find(candidate.name.name),
                    genderIcon = reviewGenderIcon(candidate.name)
                )
            },
            judgmentMode = judgmentMode,
            candidates = searchCandidates,
            scrollTarget = scrollTarget,
            onSelectCandidate = ::selectCandidate,
            onAddCandidate = { false },
            onBack = onBack,
            onFiltersChange = ::changeFilters,
            onRatingChange = { reviewId, value ->
                rateListCandidate(reviewId, value, null)
            },
            onReactionChange = { reviewId, reaction ->
                rateListCandidate(reviewId, reaction.toRating(), reaction)
            },
            onSpeak = onSpeak,
            onSearchWiktionary = ::searchWiktionary,
            onMenuAction = ::onReviewMenuAction,
            viewMode = viewMode,
            onViewModeChange = ::changeViewMode,
            onActiveNameChange = { activeReviewId = it },
            initialActiveId = selectedReviewId,
            menuActions = sharedRunReviewMenuActions(viewMode),
            allowAddingCandidates = false,
            onFinish = ::finishReview,
            finishEnabled = !working,
            modifier = modifier,
        )
    }
}

@Composable
internal fun SharedRunTopNamesContent(
    session: SharedRunSession,
    judgmentMode: ReviewJudgmentMode,
    onBack: () -> Unit,
    onCopy: (List<TopNameRow>) -> Unit,
    onSpeak: (String) -> Unit,
    onSearchWiktionary: (String) -> Unit
) {
    val context = LocalContext.current
    val candidates = remember(session.manifest) {
        sharedRunReviewCandidates(session.manifest)
    }
    val meaningDatabase = remember(session.id) { NameMeaningDatabase.load(context) }
    val names = remember(session.localState.ratings, judgmentMode, candidates) {
        candidates.mapNotNull { candidate ->
            val rating = session.localState.ratings[candidate.candidateId]
                ?: return@mapNotNull null
            val score = rating.value ?: return@mapNotNull null
            if (judgmentMode == ReviewJudgmentMode.REACTIONS &&
                (rating.reaction ?: nearestRatingReaction(score)) !in
                setOf(Reaction.MAYBE, Reaction.LOVE)
            ) {
                return@mapNotNull null
            }
            Triple(candidate, rating, score)
        }.sortedWith(
            compareByDescending<Triple<SharedRunReviewCandidate, SharedRunRating, Float>> {
                it.third
            }.thenBy { it.first.reviewId }
        ).take(10).mapIndexed { index, (candidate, rating, score) ->
            TopNameRow(
                rank = index + 1,
                item = ReviewListItem(
                    id = candidate.reviewId,
                    name = candidate.name.name,
                    details = candidate.name.origins.joinToString(", ") { it.name },
                    score = score,
                    matchRanges = emptyList(),
                    reaction = rating.reaction ?: nearestRatingReaction(score),
                    meaning = meaningDatabase.find(candidate.name.name),
                    genderIcon = reviewGenderIcon(candidate.name)
                )
            )
        }
    }
    TopNamesScreen(
        title = session.manifest.title,
        names = names,
        judgmentMode = judgmentMode,
        onBack = onBack,
        onCopy = { onCopy(names) },
        onSpeak = onSpeak,
        onSearchWiktionary = onSearchWiktionary
    )
}

@Composable
private fun SharedRunOverviewContent(
    session: SharedRunSession,
    invite: SharedRunInvite?,
    listening: Boolean,
    syncCompleted: Boolean,
    working: Boolean,
    onScanQr: () -> Unit,
    onReadNfc: () -> Unit,
    onStartPairing: () -> Unit,
    onSyncAgain: () -> Unit,
    onOpenReview: () -> Unit,
    onShowResults: () -> Unit,
    onEditRatings: () -> Boolean,
    modifier: Modifier = Modifier
) {
    val isHost = session.localParticipantId == session.manifest.owner.id
    val progress = session.progress(session.localParticipantId)
    fun beginReview() {
        if (!session.localState.finished || onEditRatings()) onOpenReview()
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                session.manifest.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                pluralStringResource(
                    R.plurals.shared_run_name_count,
                    session.manifest.candidates.size,
                    session.manifest.candidates.size
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isHost) {
            item {
                PairingPanel(
                    invite = invite,
                    listening = listening,
                    working = working,
                    hasPartner = session.partnerState != null,
                    readyForResults = session.readyForResults(),
                    syncCompleted = syncCompleted,
                    onStartPairing = onStartPairing,
                    onSyncAgain = onSyncAgain
                )
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.shared_run_partner_instructions),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PairingActions(working, onScanQr, onReadNfc)
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    stringResource(R.string.shared_run_rate_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    stringResource(R.string.shared_run_progress, progress.first, progress.second),
                    style = MaterialTheme.typography.bodyMedium
                )
                LinearProgressIndicator(
                    progress = { progress.first.toFloat() / progress.second.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        item {
            Button(
                onClick = ::beginReview,
                enabled = !working,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) {
                Text(stringResource(
                    if (session.localState.finished) R.string.shared_run_edit_ratings
                    else R.string.shared_run_start_ratings
                ))
            }
        }

        if (session.readyForResults()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SharedRunResultsStatus(syncCompleted)
                    Button(
                        onClick = onShowResults,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) {
                        Text(stringResource(R.string.shared_run_view_results))
                    }
                }
            }
        } else if (session.localState.finished) {
            item {
                Text(
                    if (session.partnerState?.finished == true) {
                        stringResource(R.string.shared_run_partner_finished)
                    } else {
                        stringResource(R.string.shared_run_partner_waiting)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (session.partnerState?.finished == true) {
                item { PairingActions(working, onScanQr, onReadNfc) }
            }
        }
    }
}

@Composable
internal fun SharedRunResultsStatus(syncCompleted: Boolean) {
    Text(
        stringResource(
            if (syncCompleted) R.string.shared_run_results_ready
            else R.string.shared_run_partner_finished
        ),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun SharedRunResultsContent(
    matches: List<SharedRunMatch>,
    judgmentMode: ReviewJudgmentMode,
    onSpeak: (String) -> Unit,
    onSearchWiktionary: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedMatch by remember(matches) { mutableStateOf<SharedRunMatch?>(null) }
    selectedMatch?.let { match ->
        val meaningDatabase = remember(match.candidate.id) {
            NameMeaningDatabase.load(context)
        }
        val score = requireNotNull(match.localRating.value) {
            "A shared result must have a local rating"
        }
        val babyName = remember(match.candidate.id) {
            BabyName(
                id = 0,
                name = match.candidate.name,
                origins = match.candidate.origins.map {
                    BabyName.Origin(it.name, it.gender, null)
                }.toTypedArray()
            )
        }
        ReviewDetailOverlay(
            item = ReviewListItem(
                id = 0,
                name = match.candidate.name,
                details = match.candidate.origins.joinToString(", ") { it.name },
                score = score,
                matchRanges = emptyList(),
                reaction = match.localRating.reaction ?: nearestRatingReaction(score),
                meaning = meaningDatabase.find(match.candidate.name),
                genderIcon = reviewGenderIcon(babyName)
            ),
            judgmentMode = judgmentMode,
            onDismiss = { selectedMatch = null },
            onSpeak = onSpeak,
            onRatingChange = {},
            onReactionChange = {},
            onSearchWiktionary = onSearchWiktionary,
            showJudgmentFooter = false
        )
    }
    val categories = remember(matches) {
        SharedMatchCategory.entries.filter { category ->
            matches.any { it.category == category }
        }
    }
    var selectedCategory by remember(categories) { mutableStateOf(categories.firstOrNull()) }
    val categoryMatches = remember(matches, selectedCategory) {
        matches.filter { it.category == selectedCategory }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(selectedCategory, matches.isNotEmpty()) {
        if (matches.isNotEmpty()) listState.scrollToItem(0)
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (matches.isEmpty()) {
            Text(
                stringResource(R.string.shared_run_no_matches),
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                categories.forEachIndexed { index, category ->
                    SegmentedButton(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = categories.size
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sharedRunCategory-${category.name}"),
                        label = {
                            Text(
                                text = stringResource(category.shortTitleResource),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val category = requireNotNull(selectedCategory)
                item(key = "header-${category.name}") {
                    Text(
                        stringResource(category.titleResource),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(categoryMatches, key = { it.candidate.id }) { match ->
                    SharedMatchRow(
                        match = match,
                        judgmentMode = judgmentMode,
                        onClick = { selectedMatch = match }
                    )
                }
            }
        }
    }
}

@Composable
internal fun PairingPanel(
    invite: SharedRunInvite?,
    listening: Boolean,
    working: Boolean,
    hasPartner: Boolean,
    readyForResults: Boolean,
    syncCompleted: Boolean,
    onStartPairing: () -> Unit,
    onSyncAgain: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.shared_run_pair_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.align(Alignment.Start)
        )
        if (invite == null || !listening) {
            Text(
                stringResource(R.string.shared_run_host_pairing_instructions),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Start)
            )
        }
        if (working) {
            SharedRunWorkingIndicator(stringResource(R.string.shared_run_host_working))
        } else if (syncCompleted && listening) {
            Text(
                stringResource(R.string.shared_run_sync_success),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Start)
            )
            OutlinedButton(
                onClick = onSyncAgain,
                enabled = !working,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) {
                Text(stringResource(R.string.shared_run_sync_again))
            }
        } else if (invite != null && listening) {
            QrInviteImage(invite.encode())
            if (SharedRunNfc.canHost(LocalContext.current)) {
                Text(
                    stringResource(R.string.shared_run_nfc_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                stringResource(
                    when {
                        readyForResults -> R.string.shared_run_host_ready_to_sync
                        hasPartner -> R.string.shared_run_partner_joined
                        else -> R.string.shared_run_host_instructions
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Button(
                onClick = onStartPairing,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) {
                Text(stringResource(R.string.shared_run_bluetooth_enable))
            }
        }
    }
}

@Composable
private fun SharedMatchRow(
    match: SharedRunMatch,
    judgmentMode: ReviewJudgmentMode,
    onClick: () -> Unit
) {
    AppSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("sharedMatch-${match.candidate.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                match.candidate.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SharedMatchRating(
                    rating = match.localRating,
                    name = match.candidate.name,
                    owner = stringResource(R.string.shared_run_you),
                    judgmentMode = judgmentMode,
                    tag = "sharedRunRating",
                    participant = "you",
                    modifier = Modifier.weight(1f)
                )
                SharedMatchRating(
                    rating = match.partnerRating,
                    name = match.candidate.name,
                    owner = stringResource(R.string.shared_run_partner),
                    judgmentMode = judgmentMode,
                    tag = "sharedRunRating",
                    participant = "partner",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SharedMatchRating(
    rating: SharedRunRating,
    name: String,
    owner: String,
    judgmentMode: ReviewJudgmentMode,
    tag: String,
    participant: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            owner,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        val reaction = rating.reaction ?: rating.value?.let(::nearestRatingReaction)
        if (judgmentMode == ReviewJudgmentMode.REACTIONS && reaction != null) {
            ReadOnlyReactionIcons(
                reaction = reaction,
                name = name,
                modifier = Modifier
                    .width(40.dp)
                    .testTag("$tag-reaction-$participant")
            )
        } else {
            ReadOnlyRatingStars(
                rating = requireNotNull(rating.value) { "A shared match must have a rating" },
                name = name,
                modifier = Modifier.testTag("$tag-stars-$participant")
            )
        }
    }
}

@Composable
private fun QrInviteImage(value: String) {
    val description = stringResource(R.string.shared_run_qr_description)
    val bitmap = remember(value) { createQrBitmap(value).asImageBitmap() }
    Image(
        bitmap = bitmap,
        contentDescription = description,
        modifier = Modifier
            .size(220.dp)
            .semantics { contentDescription = description }
    )
}

private fun createQrBitmap(value: String): Bitmap {
    val size = 640
    val matrix = QRCodeWriter().encode(
        value,
        BarcodeFormat.QR_CODE,
        size,
        size,
        mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1
        )
    )
    val pixels = IntArray(size * size)
    for (y in 0 until size) {
        for (x in 0 until size) {
            pixels[y * size + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
        }
    }
    return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, size, 0, 0, size, size)
    }
}

private val SharedMatchCategory.titleResource: Int
    get() = when (this) {
        SharedMatchCategory.MUTUAL_LIKE -> R.string.shared_run_mutual_likes
        SharedMatchCategory.MUTUAL_MAYBE -> R.string.shared_run_mutual_maybe
        SharedMatchCategory.ONE_SIDED -> R.string.shared_run_one_sided
    }

private val SharedMatchCategory.shortTitleResource: Int
    get() = when (this) {
        SharedMatchCategory.MUTUAL_LIKE -> R.string.shared_run_mutual_likes_short
        SharedMatchCategory.MUTUAL_MAYBE -> R.string.shared_run_mutual_maybe_short
        SharedMatchCategory.ONE_SIDED -> R.string.shared_run_one_sided_short
    }

private val Reaction.resource: Int
    get() = when (this) {
        Reaction.PASS -> R.string.reaction_pass
        Reaction.MAYBE -> R.string.reaction_maybe
        Reaction.LOVE -> R.string.reaction_love
    }
