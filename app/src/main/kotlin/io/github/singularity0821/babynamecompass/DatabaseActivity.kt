/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.mutableStateOf
import io.github.singularity0821.babynamecompass.BabyNameDatabase.Companion.DATABASE_PATH
import io.github.singularity0821.babynamecompass.BabyNameSettings.Companion.readInternalFile
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.concurrent.thread

internal fun readStreamFully(inputStream: InputStream): ByteArray =
    inputStream.use { it.readBytes() }

class DatabaseActivity : AppCompatActivity() {
    private val isBusy = mutableStateOf(false)
    private val messageDialog = mutableStateOf<MessageDialogRequest?>(null)

    private fun showErrorMessage(title: String, message: String) {
        messageDialog.value = MessageDialogRequest(
            title = title,
            message = message,
            confirmLabel = getString(android.R.string.ok),
            onConfirm = { messageDialog.value = null },
            onDismissRequest = { messageDialog.value = null }
        )
    }

    public override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        supportActionBar?.hide()

        setContent {
            io.github.singularity0821.babynamecompass.ui.theme.BabyNameTheme {
                DatabaseScreen(
                    busy = isBusy.value,
                    onBack = { finish() },
                    onAdd = { launchDatabasePicker(addFileLauncher) },
                    onReplace = { launchDatabasePicker(replaceFileLauncher) },
                    onExport = { launchExportPicker() },
                    onReset = { resetDatabase() }
                )
                messageDialog.value?.let { MessageDialog(it) }
            }
        }
    }

    private fun launchDatabasePicker(
        launcher: androidx.activity.result.ActivityResultLauncher<Intent>
    ) {
        val intent = Intent(Intent.ACTION_GET_CONTENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "text/*"
        launcher.launch(intent)
    }

    private fun launchExportPicker() {
        val timestamp = SimpleDateFormat("yyyy-MM-dd-hh-mm").format(Date())
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.putExtra(Intent.EXTRA_TITLE, "baby-names-${timestamp}.csv")
        intent.type = "text/*"
        exportFileLauncher.launch(intent)
    }

    private var addFileLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val intent = result.data ?: return@registerForActivityResult
            val uri = intent.data ?: return@registerForActivityResult

            setBusy(true)

            thread(start = true) {
                importDatabase(uri, true)
                runOnUiThread { setBusy(false) }
            }
        }
    }

    private var replaceFileLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val intent = result.data ?: return@registerForActivityResult
            val uri = intent.data ?: return@registerForActivityResult

            setBusy(true)

            thread(start = true) {
                importDatabase(uri, false)
                runOnUiThread { setBusy(false) }
            }
        }
    }

    private var exportFileLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val intent = result.data ?: return@registerForActivityResult
            val uri: Uri = intent.data ?: return@registerForActivityResult

            setBusy(true)

            thread(start = true) {
                try {
                    val csv = readInternalFile(applicationContext, DATABASE_PATH)
                    val fos = contentResolver.openOutputStream(uri)
                    fos!!.write(csv)
                    fos.close()

                    runOnUiThread {
                        Toast.makeText(
                            this,
                            getString(R.string.database_export_success, csv.size),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        showErrorMessage(getString(R.string.database_error_title), e.toString())
                    }
                }

                runOnUiThread {
                    setBusy(false)
                }
            }
        }
    }

    private fun resetDatabase() {
        setBusy(true)

        thread(start = true) {
            try {
                MainActivity.database.resetDatabase(applicationContext)
                MainActivity.storeProjects(this)
                runOnUiThread {
                    Toast.makeText(
                        this,
                        getString(R.string.database_reset_success),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    showErrorMessage(getString(R.string.database_error_title), e.toString())
                }
            }

            runOnUiThread {
                setBusy(false)
            }
        }
    }

    private fun setBusy(busy: Boolean) {
        isBusy.value = busy
    }

    private fun importDatabase(uri: Uri, doAdd: Boolean) {
        try {
            val byteData = readFile(this, uri)
            val oldCount = MainActivity.database.size()
            if (doAdd) {
                MainActivity.database.addDatabase(applicationContext, byteData)
                val newCount = MainActivity.database.size()
                MainActivity.storeProjects(this)
                runOnUiThread {
                    Toast.makeText(
                        this,
                        getString(R.string.database_add_success, newCount - oldCount, newCount),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } else {
                MainActivity.database.setDatabase(applicationContext, byteData)
                MainActivity.storeProjects(this)
                val newCount = MainActivity.database.size()
                runOnUiThread {
                    Toast.makeText(
                        this,
                        getString(R.string.database_replace_success, newCount),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        } catch (e: Exception) {
            runOnUiThread {
                showErrorMessage(getString(R.string.database_error_title), e.toString())
            }
        }
    }

    companion object {
        private fun readFile(ctx: Context, uri: Uri): ByteArray {
            val inputStream = ctx.contentResolver.openInputStream(uri)
                ?: throw IOException("Unable to open database file")
            return readStreamFully(inputStream)
        }
    }
}
