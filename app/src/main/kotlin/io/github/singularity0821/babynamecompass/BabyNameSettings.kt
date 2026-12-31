/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class BabyNameSettings() {
    @Volatile var isLoaded = false
    var version = BuildConfig.VERSION_NAME
    var nextOnRating = true
    internal var judgmentMode = ReviewJudgmentMode.STARS
    var hideBelowRating = DEFAULT_HIDE_BELOW_RATING
    internal var defaultSort = ReviewSort.RANDOM

    @Synchronized
    fun load(ctx: Context) {
        if (isLoaded) return
        val settingsFile = File(ctx.filesDir, SETTINGS_FILE)
        if (!settingsFile.isFile && !File(ctx.filesDir, "$SETTINGS_FILE.bak").isFile) {
            judgmentMode = initialJudgmentMode(ctx.fileList().any { projectFileName(it) != null })
            isLoaded = save(ctx)
            return
        }

        try {
            val stringData = AtomicFile(settingsFile).openRead().use { it.readBytes() }
            val obj = JSONObject(
                String(stringData, Charsets.UTF_8)
            )
            nextOnRating = obj.optBoolean("next_on_rating", nextOnRating)
            version = obj.optString("version", version)
            judgmentMode = savedJudgmentMode(
                if (obj.has("judgment_mode")) obj.getString("judgment_mode") else null
            )
            hideBelowRating = obj.optDouble("hide_below_rating", DEFAULT_HIDE_BELOW_RATING.toDouble())
                .toFloat().takeIf(::isValidRatingCutoff) ?: DEFAULT_HIDE_BELOW_RATING
            defaultSort = ReviewSort.entries.firstOrNull { it.name == obj.optString("default_sort") }
                ?: ReviewSort.RANDOM
            isLoaded = true
        } catch (e: Exception) {
          e.printStackTrace()
        }
	}

    @Synchronized
    fun save(ctx: Context): Boolean {
        return try {
            val obj = JSONObject()
            obj.put("version", version)
            obj.put("next_on_rating", nextOnRating)
            obj.put("judgment_mode", judgmentMode.name)
            obj.put("hide_below_rating", hideBelowRating)
            obj.put("default_sort", defaultSort.name)
            val file = AtomicFile(File(ctx.filesDir, SETTINGS_FILE))
            val output = file.startWrite()
            try {
                output.write(obj.toString().toByteArray(Charsets.UTF_8))
                file.finishWrite(output)
            } catch (e: IOException) {
                file.failWrite(output)
                throw e
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
	}

    companion object {
        private const val SETTINGS_FILE = "settings.json"

        fun fileExists(ctx: Context, fileName: String) : Boolean {
            val file = File(ctx.filesDir, fileName)
            return file.isFile || File(ctx.filesDir, "$fileName.bak").isFile
        }

        fun writeInternalFile(ctx: Context, fileName: String, vararg dataArrays: ByteArray) {
            val file = File(ctx.filesDir, fileName)
            writeInternalFile(file) { output ->
                for (dataArray in dataArrays) {
                    output.write(dataArray)
                }
            }
        }

        internal fun writeInternalFile(file: File, write: (FileOutputStream) -> Unit) {
            val atomicFile = AtomicFile(file)
            val output = atomicFile.startWrite()
            try {
                write(output)
                atomicFile.finishWrite(output)
            } catch (e: Throwable) {
                try {
                    atomicFile.failWrite(output)
                } catch (cleanupError: Throwable) {
                    e.addSuppressed(cleanupError)
                }
                throw e
            }
        }

        fun readInternalFile(ctx: Context, fileName: String): ByteArray {
            val file = File(ctx.filesDir, fileName)
            if (!file.isFile && !File(ctx.filesDir, "$fileName.bak").isFile) {
                throw IOException("File does not exist: $fileName")
            }
            return AtomicFile(file).openRead().use { it.readBytes() }
        }
	}
}
