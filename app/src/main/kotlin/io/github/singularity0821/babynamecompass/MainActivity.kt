/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.app.Activity
import android.content.Intent
import android.content.Context
import android.os.Bundle
import android.util.AtomicFile
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import io.github.singularity0821.babynamecompass.ui.theme.BabyNameTheme
import java.io.File
import java.io.ByteArrayInputStream
import java.io.ObjectInputStream
import kotlin.concurrent.thread

interface UpdateViewListener {
    fun updateView()
    fun reloadProjects()
}

private data class PendingDestructiveConfirmation(
    val titleResId: Int,
    val messageResId: Int,
    val confirmLabelResId: Int,
    val onConfirm: () -> Unit
)

class MainActivity : UpdateViewListener, AppCompatActivity() {
    private val projectRevision = mutableIntStateOf(0)
    private val sharedRuns = mutableStateOf<List<SharedRunSession>>(emptyList())
    private val destructiveConfirmation = mutableStateOf<PendingDestructiveConfirmation?>(null)
    private val messageDialog = mutableStateOf<MessageDialogRequest?>(null)
    private val recoveryLayoutChoice = mutableStateOf<NameIdRecoveryLayoutChoice?>(null)
    private val recoveryConfirmation = mutableStateOf<NameIdRecoveryConfirmation?>(null)
    private var sharedRunLoadVersion = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!restoreInProgress.value) {
            try {
                BackupRestoreTransaction.recover(filesDir)
                SharedRunStore.applyPendingRestore(applicationContext)
            } catch (e: Exception) {
                restoreNeedsReload.value = true
                enableEdgeToEdge()
                supportActionBar?.hide()
                setContent {
                    BabyNameTheme {
                        MessageDialog(
                            MessageDialogRequest(
                                title = getString(R.string.backup_error_title),
                                message = e.localizedMessage,
                                confirmLabel = getString(android.R.string.ok),
                                onConfirm = { finish() },
                                onDismissRequest = { finish() },
                                properties = DialogProperties(
                                    dismissOnBackPress = false,
                                    dismissOnClickOutside = false
                                )
                            )
                        )
                    }
                }
                return
            }
        }
        enableEdgeToEdge()
        supportActionBar?.hide()

        setContent {
            BabyNameTheme {
                LaunchedEffect(restoreInProgress.value, restoreNeedsReload.value) {
                    if (!restoreInProgress.value && restoreNeedsReload.value) {
                        reloadRestoredData()
                    }
                }
                if (restoreInProgress.value || restoreNeedsReload.value) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        AppLoadingIndicator()
                    }
                } else {
                    SavedRunsScreen(
                        projects = projects,
                        projectRevision = projectRevision.intValue,
                        projectsLoaded = projects_isLoaded,
                        sharedRuns = sharedRuns.value,
                        onReviewNames = { project ->
                            if (settingsReady()) {
                                doReviewNames(project)
                            }
                        },
                        onEditFilters = { project -> doEditProject(project) },
                        onClone = { project -> doCloneProject(project) },
                        onResetScores = { project -> if (settingsReady()) doResetScores(project) },
                        onDelete = { project -> doDeleteProject(project) },
                        onShowTopNames = { project, sharedSession ->
                            if (settingsReady()) {
                                if (sharedSession != null) {
                                    startActivity(
                                        SharedRunActivity.topNamesIntent(this, sharedSession.id)
                                    )
                                } else {
                                    doShowTop10(project)
                                }
                            }
                        },
                        onCompareTogether = { project ->
                            val position = projects.indexOf(project)
                            if (position >= 0) {
                                startActivity(SharedRunActivity.createIntent(this, position))
                            }
                        },
                        onReviewSharedRun = { session ->
                            startActivity(SharedRunActivity.reviewIntent(this, session.id))
                        },
                        onSharedRuns = {
                            startActivity(SharedRunActivity.listIntent(this))
                        },
                        onOpenSharedRun = { session ->
                            startActivity(SharedRunActivity.openIntent(this, session.id))
                        },
                        onNewRun = { if (settingsReady()) doNewBaby() },
                        onSettings = {
                            startActivity(Intent(applicationContext, SettingsHubActivity::class.java))
                        },
                        onBackup = {
                            startActivity(Intent(applicationContext, BackupActivity::class.java))
                        },
                        onAbout = {
                            startActivity(Intent(applicationContext, AboutActivity::class.java))
                        }
                    )
                }
                destructiveConfirmation.value?.let { request ->
                    DestructiveConfirmationDialog(
                        title = stringResource(request.titleResId),
                        message = stringResource(request.messageResId),
                        confirmLabel = stringResource(request.confirmLabelResId),
                        cancelLabel = stringResource(R.string.cancel),
                        onDismissRequest = { destructiveConfirmation.value = null },
                        onConfirm = {
                            destructiveConfirmation.value = null
                            request.onConfirm()
                        }
                    )
                }
                recoveryConfirmation.value?.let { request ->
                    NameIdRecoveryPreviewDialog(
                        request = request,
                        onChooseAgain = {
                            recoveryConfirmation.value = null
                            request.onChooseAgain()
                        },
                        onFinished = { recovered ->
                            recoveryConfirmation.value = null
                            request.onFinished(recovered)
                        }
                    )
                }
                recoveryLayoutChoice.value?.let { choice ->
                    NameIdRecoveryLayoutDialog(
                        choice = choice,
                        onPreview = {
                            recoveryLayoutChoice.value = null
                            recoveryConfirmation.value = it
                        },
                        onChooseAgain = {
                            recoveryConfirmation.value = null
                            recoveryLayoutChoice.value = choice
                        },
                        onFinished = { recovered ->
                            recoveryLayoutChoice.value = null
                            choice.onFinished(recovered)
                        }
                    )
                }
                messageDialog.value?.let { MessageDialog(it) }
            }
        }

        if (!restoreInProgress.value && !restoreNeedsReload.value &&
            (!database.isLoaded || !settings.isLoaded || !projects_isLoaded)
        ) {
            thread(start = true) {
                if (!settings.isLoaded) {
                    settings.load(applicationContext)
                }

                if (!database.isLoaded) {
                    try {
                        synchronized(database) {
                            DatabaseUpgrade.run(applicationContext, settings)
                            database.initialize(this)
                        }
                    } catch (e: Exception) {
                        runOnUiThread {
                            Toast.makeText(applicationContext, e.message, Toast.LENGTH_LONG).show()
                        }
                        // continue with crash
                        throw e
                    }
                }

                if (!projects_isLoaded) {
                    initializeProjects()
                }

                runOnUiThread { updateView() }
            }
        }

        instance = this
    }

    override fun updateView() {
        projectRevision.intValue += 1
    }

    override fun reloadProjects() {
        thread(start = true) { initializeProjects() }
    }

    private fun settingsReady(): Boolean {
        if (settings.isLoaded) return true
        Toast.makeText(this, R.string.settings_load_failed, Toast.LENGTH_LONG).show()
        return false
    }

    override fun onResume() {
        updateView()
        if (!restoreInProgress.value && !restoreNeedsReload.value) {
            storeProjects(this)
            reloadSharedRuns()
        }
        super.onResume()
    }

    private fun reloadSharedRuns() {
        if (!projects_isLoaded) return
        val loadVersion = ++sharedRunLoadVersion
        val projectSnapshot = projects.toList()
        thread(name = "shared-run-home-load") {
            try {
                val loaded = linkLegacySharedRunSources(
                    SharedRunStore.loadAll(applicationContext),
                    projectSnapshot
                )
                runOnUiThread {
                    if (loadVersion == sharedRunLoadVersion && !isFinishing && !isDestroyed) {
                        sharedRuns.value = loaded
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (loadVersion == sharedRunLoadVersion && !isFinishing && !isDestroyed) {
                        messageDialog.value = MessageDialogRequest(
                            title = getString(R.string.shared_runs_load_error_title),
                            message = getString(
                                R.string.shared_runs_load_error_message,
                                e.localizedMessage ?: e.javaClass.simpleName
                            ),
                            confirmLabel = getString(android.R.string.ok),
                            onConfirm = { messageDialog.value = null },
                            onDismissRequest = { messageDialog.value = null }
                        )
                    }
                }
            }
        }
    }

    private fun linkLegacySharedRunSources(
        sessions: List<SharedRunSession>,
        availableProjects: List<BabyNameProject>
    ): List<SharedRunSession> = sessions.map { session ->
        if (session.sourceProjectId != null ||
            session.localParticipantId != session.manifest.owner.id
        ) {
            return@map session
        }
        val matches = availableProjects.filter { project ->
            projectMatchesSharedManifest(project, session.manifest)
        }
        val sourceProject = matches.singleOrNull() ?: return@map session
        session.copy(sourceProjectId = sourceProject.iD).also {
            SharedRunStore.saveMetadata(applicationContext, it)
        }
    }

    private fun projectMatchesSharedManifest(
        project: BabyNameProject,
        manifest: SharedRunManifest
    ): Boolean {
        if (project.getDisplayTitle(this) != manifest.title) return false
        val names = project.nexts.distinct().map { database.getName(it) }
        return names.size == manifest.candidates.size &&
            names.zip(manifest.candidates).all { (name, candidate) ->
                name.name == candidate.name &&
                    name.origins.map { SharedRunOrigin(it.name, it.gender) } == candidate.origins
            }
    }

    private fun reloadRestoredData() {
        try {
            reloadData(applicationContext)
            updateView()
            restoreNeedsReload.value = false
        } catch (e: Exception) {
            messageDialog.value = MessageDialogRequest(
                title = getString(R.string.backup_error_title),
                message = e.localizedMessage,
                confirmLabel = getString(android.R.string.ok),
                onConfirm = { finish() },
                onDismissRequest = { finish() },
                properties = DialogProperties(
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false
                )
            )
        }
    }

    override fun onPause() {
        super.onPause()
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    private fun initializeProjects() {
        val loaded = mutableListOf<BabyNameProject>()
        val pending = mutableListOf<Triple<String, BabyNameProject, PendingNameIdRecovery>>()
        for (filename in this.fileList().mapNotNull(::projectFileName).distinct()) {
            try {
                val original = AtomicFile(File(filesDir, filename)).openRead().use { it.readBytes() }
                val project = ObjectInputStream(ByteArrayInputStream(original))
                    .use { it.readObject() as BabyNameProject }
                if (project.nameIdLayoutVersion > BabyNameProject.CURRENT_NAME_ID_LAYOUT_VERSION) {
                    throw IllegalStateException("Unsupported name ID layout")
                } else if (project.nameIdLayoutVersion == 0 &&
                    (database.hasCustomNames || hasPendingNameIdRecovery(this, filename))
                ) {
                    val snapshot = loadOrCreatePendingRecovery(
                        this, filename, original, database.namesInIdOrder(), database.legacyReloadNames
                    )
                    pending.add(Triple(filename, project, snapshot))
                } else {
                    if (hasPendingNameIdRecovery(this, filename)) {
                        clearPendingNameIdRecovery(this, filename)
                    }
                    if (project.nameIdLayoutVersion == 0) {
                        project.nameIdLayoutVersion = BabyNameProject.CURRENT_NAME_ID_LAYOUT_VERSION
                    }
                    loaded.add(project)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    Toast.makeText(this, getString(R.string.recovery_read_failed, filename), Toast.LENGTH_LONG).show()
                    finish()
                }
                return
            }
        }
        runOnUiThread {
            fun recoverNext(index: Int) {
                if (isFinishing || isDestroyed) return
                if (index == pending.size) {
                    projects.addAll(loaded)
                    projects_isLoaded = true
                    updateView()
                    reloadSharedRuns()
                    return
                }
                val (filename, project, snapshot) = pending[index]
                recoveryLayoutChoice.value = NameIdRecoveryLayoutChoice(
                    activity = this,
                    filename = filename,
                    project = project,
                    beforeReload = snapshot.beforeReload,
                    afterReload = snapshot.afterReload,
                    target = database.namesInIdOrder(),
                    originalSha256 = snapshot.originalSha256
                ) { recovered ->
                    if (recovered != null) {
                        try {
                            clearPendingNameIdRecovery(this, filename)
                            loaded.add(recovered)
                        } catch (e: Exception) {
                            Toast.makeText(this, getString(R.string.recovery_save_failed, e.localizedMessage), Toast.LENGTH_LONG).show()
                            finish()
                            return@NameIdRecoveryLayoutChoice
                        }
                    } else {
                        Toast.makeText(this, R.string.recovery_deferred, Toast.LENGTH_LONG).show()
                    }
                    recoverNext(index + 1)
                }
            }
            recoverNext(0)
        }
    }

    private fun doResetScores(project: BabyNameProject) {
        destructiveConfirmation.value = PendingDestructiveConfirmation(
            titleResId = R.string.reset_question_title,
            messageResId = R.string.reset_stars_message,
            confirmLabelResId = R.string.reset_reactions_action
        ) {
            project.resetScores()
            project.needSaving = true
            updateView()
            if (!BabyNameProject.storeProject(project, this@MainActivity)) {
                Toast.makeText(
                    this@MainActivity,
                    "Error: could not save reset changes to babyname project: $project",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun doCloneProject(project: BabyNameProject) {
        val cloned = project.cloneProject()
        cloned.needSaving = true
        projects.add(cloned)
        updateView()
    }

    fun doDeleteProject(project: BabyNameProject) {
        destructiveConfirmation.value = PendingDestructiveConfirmation(
            titleResId = R.string.delete_question_title,
            messageResId = R.string.delete_question_content,
            confirmLabelResId = R.string.delete_question_confirm
        ) {
            projects.remove(project)
            AtomicFile(File(filesDir, project.iD + ".baby")).delete()
            ShortlistSortPreference.remove(this, project.iD)
            ShortlistFilterPreference.remove(this, project.iD)
            updateView()
        }
    }

    fun doShowTop10(project: BabyNameProject) {
        startActivity(TopNamesActivity.createIntent(this, project))
    }

    private fun doReviewNames(project: BabyNameProject) {
        val intent = Intent(this, ReviewActivity::class.java)
        intent.putExtra(PROJECT_EXTRA, projects.indexOf(project))
        startActivity(intent)
    }

    fun doEditProject(project: BabyNameProject?) {
        val intent = Intent(this, EditActivity::class.java)
        if (project != null) {
            intent.putExtra(PROJECT_EXTRA, projects.indexOf(project))
        }
        startActivity(intent)
    }

    private fun doNewBaby() {
        doEditProject(null)
    }

    companion object {
        const val PROJECT_EXTRA = "project_position"
        val settings = BabyNameSettings()
        val database = BabyNameDatabase()
        val projects = ArrayList<BabyNameProject>()
        var projects_isLoaded = false
        var instance: UpdateViewListener? = null
        val restoreInProgress = mutableStateOf(false)
        val restoreNeedsReload = mutableStateOf(false)

        fun reloadData(context: Context) {
            BackupRestoreTransaction.recover(context.filesDir)
            SharedRunStore.applyPendingRestore(context)
            projects_isLoaded = false
            projects.clear()
            settings.isLoaded = false
            settings.load(context)
            check(settings.isLoaded) { "Cannot load restored settings" }
            synchronized(database) {
                DatabaseUpgrade.run(context, settings)
                database.loadDatabase(context)
            }
            instance?.reloadProjects()
        }

        fun storeProjects(ctx: Activity) {
            if (restoreInProgress.value || restoreNeedsReload.value) return
            for (project in projects) {
                if (!project.needSaving) {
                    continue
                }

                if (!BabyNameProject.storeProject(project, ctx)) {
                    ctx.runOnUiThread {
                        Toast.makeText(
                            ctx,
                            "Error: could not save changes to babyname project: $project",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }
}
