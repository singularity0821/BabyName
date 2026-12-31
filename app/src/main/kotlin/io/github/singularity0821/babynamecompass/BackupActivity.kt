/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import io.github.singularity0821.babynamecompass.ui.theme.BabyNameTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

internal class BackupViewModel(application: Application) : AndroidViewModel(application) {
    var busy by mutableStateOf(false)
        private set
    var preview by mutableStateOf<BackupSnapshot?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var success by mutableStateOf(false)
        private set
    var returnToMain by mutableStateOf(false)
        private set
    private val context = application.applicationContext
    private val operationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun captureSnapshot(): BackupSnapshot = synchronized(MainActivity.database) {
        SharedRunStore.applyPendingRestore(context)
        check(MainActivity.projects_isLoaded && MainActivity.database.isLoaded && MainActivity.settings.isLoaded) {
            "App data is still loading"
        }
        val projects = MainActivity.projects.map { source ->
            source.cloneProject().apply { iD = source.iD; needSaving = source.needSaving }
        }.toMutableList()
        BackupRestoreTransaction.requireSupportedFiles(context.filesDir)
        val (pending, history) = BackupRecoveryData.read(context.filesDir)
        pending.forEach { item ->
            val project = BackupRecoveryData.readLocalProject(java.io.File(context.filesDir, "${item.projectId}.baby"))
            check(project.iD == item.projectId && project.nameIdLayoutVersion == 0) { "Invalid pending run" }
            projects.add(project)
        }
        val files = context.fileList().filter { it.endsWith(".baby") }.toSet()
        val projectFiles = projects.map { "${it.iD}.baby" }.toSet()
        check(files.all { it in projectFiles }) { "Some saved runs were not loaded" }
        files.forEach { BackupRecoveryData.readLocalProject(java.io.File(context.filesDir, it)) }
        if (BabyNameSettings.fileExists(context, "settings.json")) {
            val settingsBytes = BabyNameSettings.readInternalFile(context, "settings.json")
            val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(settingsBytes)).toString()
            val settings = JSONObject(text)
            check(settings.keys().asSequence().all {
                it == "version" || it == "next_on_rating" || it == "judgment_mode" ||
                    it == "hide_below_rating" || it == "default_sort"
            } &&
                (!settings.has("version") || settings.get("version") is String) &&
                (!settings.has("next_on_rating") || settings.get("next_on_rating") is Boolean) &&
                (!settings.has("judgment_mode") ||
                    (settings.get("judgment_mode") is String &&
                        ReviewJudgmentMode.entries.any { it.name == settings.getString("judgment_mode") })) &&
                (!settings.has("hide_below_rating") ||
                    (settings.get("hide_below_rating") is Number &&
                        isValidRatingCutoff(settings.getDouble("hide_below_rating").toFloat()))) &&
                (!settings.has("default_sort") ||
                    (settings.get("default_sort") is String &&
                        ReviewSort.entries.any { it.name == settings.getString("default_sort") }))) {
                "Unsupported or invalid settings"
            }
        }
        val snapshot = BackupSnapshot(
            BabyNameSettings.readInternalFile(context, BabyNameDatabase.DATABASE_PATH),
            MainActivity.settings.nextOnRating,
            MainActivity.settings.version,
            projects,
            MainActivity.database.customNamesSnapshot(),
            MainActivity.settings.judgmentMode,
            pending,
            history,
            MainActivity.settings.hideBelowRating,
            SharedRunStore.loadAll(context),
            MainActivity.settings.defaultSort
        )
        BackupArchive.validate(snapshot)
        snapshot
    }

    private fun runOperation(operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        success = false
        operationScope.launch {
            try {
                operation()
            } catch (e: Exception) {
                error = e.localizedMessage ?: e.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    fun export(uri: Uri) {
        val data = try { captureSnapshot() } catch (e: Exception) {
            error = e.localizedMessage ?: e.javaClass.simpleName
            return
        }
        runOperation {
            withContext(Dispatchers.IO) {
                BackupArchive.writePrepared(data, context.cacheDir) {
                    context.contentResolver.openOutputStream(uri)
                        ?: error("Cannot open the selected file")
                }
            }
            success = true
        }
    }

    fun inspect(uri: Uri) {
        runOperation {
            preview = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { BackupArchive.read(it) }
                    ?: error("Cannot open the selected file")
            }
        }
    }

    fun restore() {
        val incoming = preview ?: return
        preview = null
        runOperation {
            returnToMain = true
            MainActivity.restoreInProgress.value = true
            try {
                val current = captureSnapshot()
                withContext(Dispatchers.IO) {
                    synchronized(MainActivity.database) {
                        BackupRestoreTransaction.restore(context.filesDir, incoming, current)
                    }
                    SharedRunStore.applyPendingRestore(context)
                }
                MainActivity.restoreNeedsReload.value = true
                MainActivity.reloadData(context)
                MainActivity.restoreNeedsReload.value = false
                success = true
            } catch (e: RestoreUncertainException) {
                MainActivity.restoreNeedsReload.value = true
                throw e
            } finally {
                MainActivity.restoreInProgress.value = false
            }
        }
    }

    fun dismissPreview() { preview = null }
    fun dismissError() { error = null }
    fun dismissSuccess() { success = false }
}

class BackupActivity : AppCompatActivity() {
    private val model: BackupViewModel by viewModels()
    private val createBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        it?.let(model::export)
    }
    private val openBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(model::inspect)
    }

    private fun dismissResult() {
        model.dismissError()
        model.dismissSuccess()
        if (model.returnToMain) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            ))
            finish()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        supportActionBar?.hide()
        setContent {
            BabyNameTheme {
                BackHandler(enabled = model.busy) { }
                ManagementPageScaffold(
                    title = stringResource(R.string.backup_title),
                    onBack = { finish() },
                    backEnabled = !model.busy
                ) { padding ->
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (model.busy) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                contentAlignment = androidx.compose.ui.Alignment.Center
                            ) {
                                AppLoadingIndicator()
                            }
                        }
                        Text(
                            text = stringResource(R.string.backup_description),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            enabled = !model.busy,
                            onClick = { createBackup.launch("baby-name-backup.zip") }
                        ) { Text(stringResource(R.string.backup_create)) }
                        OutlinedButton(
                            enabled = !model.busy,
                            onClick = { openBackup.launch(arrayOf("application/zip", "application/octet-stream")) }
                        ) { Text(stringResource(R.string.backup_restore)) }
                    }
                }
                model.preview?.let { preview ->
                    DestructiveConfirmationDialog(
                        onDismissRequest = model::dismissPreview,
                        title = stringResource(R.string.backup_confirm_title),
                        message = buildString {
                            append(pluralStringResource(
                                R.plurals.backup_confirm_message, preview.projects.size, preview.projects.size
                            ))
                            append("\n\n")
                            append(pluralStringResource(
                                R.plurals.backup_shared_run_count,
                                preview.sharedRuns.size,
                                preview.sharedRuns.size
                            ))
                        },
                        confirmLabel = stringResource(R.string.backup_restore),
                        cancelLabel = stringResource(android.R.string.cancel),
                        onConfirm = model::restore
                    )
                }
                model.error?.let { error ->
                    AlertDialog(
                        onDismissRequest = ::dismissResult,
                        title = { Text(stringResource(R.string.backup_error_title)) },
                        text = { Text(error) },
                        confirmButton = { TextButton(onClick = ::dismissResult) { Text(stringResource(android.R.string.ok)) } }
                    )
                }
                if (model.success) {
                    AlertDialog(
                        onDismissRequest = ::dismissResult,
                        title = { Text(stringResource(R.string.backup_success_title)) },
                        confirmButton = { TextButton(onClick = ::dismissResult) { Text(stringResource(android.R.string.ok)) } }
                    )
                }
            }
        }
    }
}
