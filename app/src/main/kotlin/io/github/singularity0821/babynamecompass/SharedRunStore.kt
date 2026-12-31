/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.AtomicFile
import java.io.File
import java.io.IOException

internal object SharedRunStore {
    private const val DIRECTORY_NAME = "shared-runs"
    private const val MANIFEST_SUFFIX = ".manifest.json"
    internal const val BACKUP_STATE_FILE = "shared_runs.json"
    private const val DATABASE_NAME = "shared-runs.db"
    private const val DATABASE_VERSION = 2
    private const val TABLE_RUNS = "shared_runs"
    private const val TABLE_PARTICIPANTS = "shared_participants"
    private const val TABLE_RATINGS = "shared_ratings"

    @Volatile
    private var database: SharedRunDatabase? = null

    fun save(context: Context, session: SharedRunSession) {
        session.validateForStorage()
        ensureManifest(context, session.manifest)
        val db = database(context).writableDatabase
        db.beginTransaction()
        try {
            writeSessionMetadata(db, session)
            db.delete(TABLE_PARTICIPANTS, "session_id=?", arrayOf(session.id))
            db.delete(TABLE_RATINGS, "session_id=?", arrayOf(session.id))
            session.participantStates.values.forEach { state ->
                writeParticipant(db, session.id, state)
                state.ratings.forEach { (candidateId, rating) ->
                    writeRating(db, session.id, state.participant.id, candidateId, rating)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun saveMetadata(context: Context, session: SharedRunSession) {
        session.validateForStorage()
        ensureManifest(context, session.manifest)
        val db = database(context).writableDatabase
        db.beginTransaction()
        try {
            writeSessionMetadata(db, session)
            session.participantStates.values.forEach { writeParticipant(db, session.id, it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun saveRating(context: Context, session: SharedRunSession, candidateId: String) {
        session.validateForStorage()
        require(session.manifest.candidates.any { it.id == candidateId }) { "Unknown shared-run candidate" }
        val rating = requireNotNull(session.localState.ratings[candidateId]) { "Rating is missing" }
        ensureManifest(context, session.manifest)
        val db = database(context).writableDatabase
        db.beginTransaction()
        try {
            writeSessionMetadata(db, session)
            session.participantStates.values.forEach { writeParticipant(db, session.id, it) }
            writeRating(db, session.id, session.localParticipantId, candidateId, rating)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun load(context: Context, id: String): SharedRunSession? {
        require(isUuid(id)) { "Invalid shared-run ID" }
        val db = database(context).readableDatabase
        val run = db.query(
            TABLE_RUNS,
            arrayOf("local_participant_id", "pairing_secret", "source_project_id"),
            "session_id=?",
            arrayOf(id),
            null,
            null,
            null
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            Triple(
                cursor.getString(0),
                cursor.getString(1),
                if (cursor.isNull(2)) null else cursor.getString(2)
            )
        }
        val manifest = readManifest(context, id)
        val participants = mutableMapOf<String, SharedRunParticipantState>()
        db.query(
            TABLE_PARTICIPANTS,
            arrayOf("participant_id", "label", "revision", "finished"),
            "session_id=?",
            arrayOf(id),
            null,
            null,
            "participant_id"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val participantId = cursor.getString(0)
                participants[participantId] = SharedRunParticipantState(
                    participant = SharedRunParticipant(participantId, cursor.getString(1)),
                    revision = cursor.getLong(2),
                    finished = cursor.getInt(3) != 0
                )
            }
        }
        val ratings = participants.keys.associateWith { mutableMapOf<String, SharedRunRating>() }
        db.query(
            TABLE_RATINGS,
            arrayOf("participant_id", "candidate_id", "value", "reaction", "revision"),
            "session_id=?",
            arrayOf(id),
            null,
            null,
            "participant_id, candidate_id"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val participantId = cursor.getString(0)
                val values = ratings[participantId]
                    ?: throw IOException("A shared rating has no participant")
                val value = if (cursor.isNull(2)) null else cursor.getDouble(2).toFloat()
                val reaction = if (cursor.isNull(3)) null else enumValueOf<Reaction>(cursor.getString(3))
                values[cursor.getString(1)] = SharedRunRating(value, reaction, cursor.getLong(4))
            }
        }
        val states = participants.mapValues { (id, state) ->
            state.copy(ratings = ratings.getValue(id))
        }
        return SharedRunSession(
            manifest = manifest,
            localParticipantId = run.first,
            participantStates = states,
            pairingSecret = run.second,
            sourceProjectId = run.third
        ).also { it.validateForStorage() }
    }

    fun loadAll(context: Context): List<SharedRunSession> {
        val db = database(context).readableDatabase
        val ids = db.query(
            TABLE_RUNS,
            arrayOf("session_id"),
            null,
            null,
            null,
            null,
            "session_id"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }
        return ids.map { id ->
            load(context, id) ?: throw IOException("Shared-run state disappeared while loading")
        }
    }

    fun replaceAll(context: Context, sessions: List<SharedRunSession>) {
        require(sessions.map { it.id }.distinct().size == sessions.size) { "Duplicate shared-run ID" }
        sessions.forEach {
            it.validateForStorage()
            ensureManifest(context, it.manifest)
        }
        val db = database(context).writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_RATINGS, null, null)
            db.delete(TABLE_PARTICIPANTS, null, null)
            db.delete(TABLE_RUNS, null, null)
            sessions.forEach { session ->
                writeSessionMetadata(db, session)
                session.participantStates.values.forEach { state ->
                    writeParticipant(db, session.id, state)
                    state.ratings.forEach { (candidateId, rating) ->
                        writeRating(db, session.id, state.participant.id, candidateId, rating)
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        val retainedManifestNames = sessions.map { "${it.id}$MANIFEST_SUFFIX" }.toSet()
        directory(context).listFiles()?.filter {
            it.isFile && it.name.endsWith(MANIFEST_SUFFIX) && it.name !in retainedManifestNames
        }?.forEach { AtomicFile(it).delete() }
    }

    fun applyPendingRestore(context: Context) {
        val stateFile = File(context.filesDir, BACKUP_STATE_FILE)
        if (!stateFile.exists()) return
        replaceAll(context, SharedRunCodec.decodeSessions(stateFile.readBytes()))
        if (!stateFile.delete()) throw IOException("Could not remove restored shared-run state")
    }

    fun delete(context: Context, id: String) {
        require(isUuid(id)) { "Invalid shared-run ID" }
        val db = database(context).writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_RATINGS, "session_id=?", arrayOf(id))
            db.delete(TABLE_PARTICIPANTS, "session_id=?", arrayOf(id))
            db.delete(TABLE_RUNS, "session_id=?", arrayOf(id))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        AtomicFile(File(directory(context), "$id$MANIFEST_SUFFIX")).delete()
    }

    private fun writeSessionMetadata(db: SQLiteDatabase, session: SharedRunSession) {
        val values = ContentValues().apply {
            put("session_id", session.id)
            put("local_participant_id", session.localParticipantId)
            put("pairing_secret", session.pairingSecret)
            put("source_project_id", session.sourceProjectId)
        }
        db.insertWithOnConflict(TABLE_RUNS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun writeParticipant(db: SQLiteDatabase, sessionId: String, state: SharedRunParticipantState) {
        val values = ContentValues().apply {
            put("session_id", sessionId)
            put("participant_id", state.participant.id)
            put("label", state.participant.label)
            put("revision", state.revision)
            put("finished", if (state.finished) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_PARTICIPANTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun writeRating(
        db: SQLiteDatabase,
        sessionId: String,
        participantId: String,
        candidateId: String,
        rating: SharedRunRating
    ) {
        val values = ContentValues().apply {
            put("session_id", sessionId)
            put("participant_id", participantId)
            put("candidate_id", candidateId)
            if (rating.value == null) putNull("value") else put("value", rating.value)
            if (rating.reaction == null) putNull("reaction") else put("reaction", rating.reaction.name)
            put("revision", rating.revision)
        }
        db.insertWithOnConflict(TABLE_RATINGS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun ensureManifest(context: Context, manifest: SharedRunManifest) {
        val directory = directory(context)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create shared-run storage")
        }
        val path = File(directory, "${manifest.id}$MANIFEST_SUFFIX")
        val atomicFile = AtomicFile(path)
        if (path.exists()) {
            val existing = SharedRunCodec.decodeManifest(atomicFile.openRead().use { it.readBytes() })
            require(existing == manifest) { "Shared-run manifest cannot be changed" }
        } else {
            writeAtomically(atomicFile, SharedRunCodec.encodeManifest(manifest))
        }
    }

    private fun readManifest(context: Context, id: String): SharedRunManifest {
        val file = File(directory(context), "$id$MANIFEST_SUFFIX")
        require(file.exists()) { "Shared-run manifest is missing" }
        return SharedRunCodec.decodeManifest(AtomicFile(file).openRead().use { it.readBytes() })
    }

    private fun writeAtomically(file: AtomicFile, bytes: ByteArray) {
        val output = file.startWrite()
        try {
            output.write(bytes)
            file.finishWrite(output)
        } catch (error: IOException) {
            file.failWrite(output)
            throw error
        }
    }

    private fun directory(context: Context) = File(context.filesDir, DIRECTORY_NAME)

    private fun database(context: Context): SharedRunDatabase {
        database?.let { return it }
        return synchronized(this) {
            database ?: SharedRunDatabase(context.applicationContext).also { database = it }
        }
    }

    private fun SharedRunSession.validateForStorage() {
        manifest.validate()
        require(pairingSecret.matches(Regex("[0-9a-f]{64}"))) { "Invalid pairing secret" }
        require(participantStates.size in 1..2) { "Invalid shared-run participant count" }
        require(localParticipantId in participantStates) { "Local participant is missing" }
        require(participantStates[manifest.owner.id]?.participant == manifest.owner) {
            "Shared-run owner is missing"
        }
        val candidateIds = manifest.candidates.map { it.id }.toSet()
        participantStates.forEach { (id, state) ->
            require(id == state.participant.id) { "Participant map key mismatch" }
            state.validate(candidateIds)
        }
    }

    private class SharedRunDatabase(context: Context) :
        SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE $TABLE_RUNS (" +
                    "session_id TEXT PRIMARY KEY NOT NULL," +
                    "local_participant_id TEXT NOT NULL," +
                    "pairing_secret TEXT NOT NULL," +
                    "source_project_id TEXT)"
            )
            db.execSQL(
                "CREATE TABLE $TABLE_PARTICIPANTS (" +
                    "session_id TEXT NOT NULL," +
                    "participant_id TEXT NOT NULL," +
                    "label TEXT NOT NULL," +
                    "revision INTEGER NOT NULL," +
                    "finished INTEGER NOT NULL," +
                    "PRIMARY KEY(session_id, participant_id))"
            )
            db.execSQL(
                "CREATE TABLE $TABLE_RATINGS (" +
                    "session_id TEXT NOT NULL," +
                    "participant_id TEXT NOT NULL," +
                    "candidate_id TEXT NOT NULL," +
                    "value REAL," +
                    "reaction TEXT," +
                    "revision INTEGER NOT NULL," +
                    "PRIMARY KEY(session_id, participant_id, candidate_id))"
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                db.execSQL("ALTER TABLE $TABLE_RUNS ADD COLUMN source_project_id TEXT")
            }
        }
    }
}
