/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

internal object SharedRunCodec {
    private const val MAX_JSON_BYTES = 64 * 1024 * 1024

    fun encodeManifest(manifest: SharedRunManifest): ByteArray {
        manifest.validate()
        return checkedBytes(manifest.toJson().toString())
    }

    fun decodeManifest(bytes: ByteArray): SharedRunManifest =
        JSONObject(checkedText(bytes)).toManifest().also(SharedRunManifest::validate)

    fun encodeSession(session: SharedRunSession): ByteArray {
        session.validate()
        val json = JSONObject()
            .put("version", SHARED_RUN_PROTOCOL_VERSION)
            .put("manifest", session.manifest.toJson())
            .put("localParticipantId", session.localParticipantId)
            .put("pairingSecret", session.pairingSecret)
            .put("sourceProjectId", session.sourceProjectId ?: JSONObject.NULL)
            .put("participants", participantsJson(session))
        return checkedBytes(json.toString())
    }

    fun encodeSessionState(session: SharedRunSession): ByteArray {
        session.validate()
        val json = JSONObject()
            .put("version", SHARED_RUN_PROTOCOL_VERSION)
            .put("sessionId", session.id)
            .put("localParticipantId", session.localParticipantId)
            .put("pairingSecret", session.pairingSecret)
            .put("sourceProjectId", session.sourceProjectId ?: JSONObject.NULL)
            .put("participants", participantsJson(session))
        return checkedBytes(json.toString())
    }

    fun decodeSessionState(bytes: ByteArray, manifest: SharedRunManifest): SharedRunSession {
        val json = JSONObject(checkedText(bytes))
        json.requireKeys(
            "version",
            "sessionId",
            "localParticipantId",
            "pairingSecret",
            "participants",
            optional = setOf("sourceProjectId")
        )
        require(json.int("version") == SHARED_RUN_PROTOCOL_VERSION) { "Unsupported shared-run version" }
        require(json.string("sessionId") == manifest.id) { "Shared-run state belongs to another manifest" }
        val participants = json.array("participants").objects().map { it.toParticipantState() }
        val states = participants.associateBy { it.participant.id }
        require(states.size == participants.size) { "Duplicate participant ID" }
        return SharedRunSession(
            manifest = manifest,
            localParticipantId = json.string("localParticipantId"),
            participantStates = states,
            pairingSecret = json.string("pairingSecret"),
            sourceProjectId = optionalString(json, "sourceProjectId")
        ).also { it.validate() }
    }

    fun decodeSession(bytes: ByteArray): SharedRunSession {
        val json = JSONObject(checkedText(bytes))
        json.requireKeys(
            "version",
            "manifest",
            "localParticipantId",
            "pairingSecret",
            "participants",
            optional = setOf("sourceProjectId")
        )
        require(json.int("version") == SHARED_RUN_PROTOCOL_VERSION) { "Unsupported shared-run version" }
        val manifest = json.obj("manifest").toManifest()
        val participants = json.array("participants").objects().map { it.toParticipantState() }
        val states = participants.associateBy { it.participant.id }
        require(states.size == participants.size) { "Duplicate participant ID" }
        return SharedRunSession(
            manifest = manifest,
            localParticipantId = json.string("localParticipantId"),
            participantStates = states,
            pairingSecret = json.string("pairingSecret"),
            sourceProjectId = optionalString(json, "sourceProjectId")
        ).also { it.validate() }
    }

    fun encodeSessions(sessions: List<SharedRunSession>): ByteArray {
        require(sessions.map { it.id }.distinct().size == sessions.size) { "Duplicate shared-run ID" }
        val json = JSONArray()
        sessions.sortedBy { it.id }.forEach { session ->
            json.put(JSONObject(encodeSession(session).toString(StandardCharsets.UTF_8)))
        }
        return checkedBytes(json.toString())
    }

    fun decodeSessions(bytes: ByteArray): List<SharedRunSession> {
        val json = JSONArray(checkedText(bytes))
        val sessions = List(json.length()) { index ->
            decodeSession(json.getJSONObject(index).toString().toByteArray(StandardCharsets.UTF_8))
        }
        require(sessions.map { it.id }.distinct().size == sessions.size) { "Duplicate shared-run ID" }
        return sessions
    }

    fun encodePacket(packet: SharedRunPacket): ByteArray {
        packet.validate()
        val json = JSONObject()
            .put("protocolVersion", packet.protocolVersion)
            .put("sessionId", packet.sessionId)
            .put("manifest", packet.manifest?.toJson() ?: JSONObject.NULL)
            .put("ratingsIncluded", packet.ratingsIncluded)
            .put("sender", packet.sender.toJson())
        return checkedBytes(json.toString())
    }

    private fun participantsJson(session: SharedRunSession) = JSONArray().apply {
        session.participantStates.values
            .sortedBy { it.participant.id }
            .forEach { put(it.toJson()) }
    }

    private fun optionalString(json: JSONObject, name: String): String? =
        if (!json.has(name) || json.isNull(name)) null else json.string(name)

    fun decodePacket(bytes: ByteArray): SharedRunPacket {
        val json = JSONObject(checkedText(bytes))
        json.requireKeys("protocolVersion", "sessionId", "manifest", "ratingsIncluded", "sender")
        val manifestValue = json.get("manifest")
        val packet = SharedRunPacket(
            protocolVersion = json.int("protocolVersion"),
            sessionId = json.string("sessionId"),
            manifest = if (manifestValue === JSONObject.NULL) null else
                (manifestValue as? JSONObject ?: error("Invalid packet manifest")).toManifest(),
            ratingsIncluded = json.bool("ratingsIncluded"),
            sender = json.obj("sender").toParticipantState()
        )
        packet.validate()
        return packet
    }

    private fun SharedRunManifest.toJson(): JSONObject = JSONObject()
        .put("protocolVersion", protocolVersion)
        .put("id", id)
        .put("title", title)
        .put("createdAtMillis", createdAtMillis)
        .put("owner", owner.toJson())
        .put("candidates", JSONArray().apply {
            candidates.forEach { candidate ->
                put(JSONObject()
                    .put("id", candidate.id)
                    .put("name", candidate.name)
                    .put("origins", JSONArray().apply {
                        candidate.origins.forEach { origin ->
                            put(JSONObject()
                                .put("name", origin.name)
                                .put("gender", origin.gender.name))
                        }
                    }))
            }
        })

    private fun JSONObject.toManifest(): SharedRunManifest {
        requireKeys("protocolVersion", "id", "title", "createdAtMillis", "owner", "candidates")
        val candidates = array("candidates").objects().map { candidate ->
            candidate.requireKeys("id", "name", "origins")
            SharedRunCandidate(
                id = candidate.string("id"),
                name = candidate.string("name"),
                origins = candidate.array("origins").objects().map { origin ->
                    origin.requireKeys("name", "gender")
                    SharedRunOrigin(
                        name = origin.string("name"),
                        gender = enumValueOf(origin.string("gender"))
                    )
                }
            )
        }
        return SharedRunManifest(
            protocolVersion = int("protocolVersion"),
            id = string("id"),
            title = string("title"),
            createdAtMillis = long("createdAtMillis"),
            owner = obj("owner").toParticipant(),
            candidates = candidates
        )
    }

    private fun SharedRunParticipant.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("label", label)

    private fun JSONObject.toParticipant(): SharedRunParticipant {
        requireKeys("id", "label")
        return SharedRunParticipant(string("id"), string("label"))
    }

    private fun SharedRunParticipantState.toJson(): JSONObject = JSONObject()
        .put("participant", participant.toJson())
        .put("revision", revision)
        .put("finished", finished)
        .put("ratings", JSONArray().apply {
            ratings.toSortedMap().forEach { (candidateId, rating) ->
                put(JSONObject()
                    .put("candidateId", candidateId)
                    .put("value", rating.value ?: JSONObject.NULL)
                    .put("reaction", rating.reaction?.name ?: JSONObject.NULL)
                    .put("revision", rating.revision))
            }
        })

    private fun JSONObject.toParticipantState(): SharedRunParticipantState {
        requireKeys("participant", "revision", "finished", "ratings")
        val ratings = array("ratings").objects().associate { rating ->
            rating.requireKeys("candidateId", "value", "reaction", "revision")
            val rawValue = rating.get("value")
            val rawReaction = rating.get("reaction")
            val value = if (rawValue === JSONObject.NULL) null else rawValue.float()
            val reaction = if (rawReaction === JSONObject.NULL) null else
                enumValueOf<Reaction>(rawReaction.stringValue())
            val parsed = SharedRunRating(value, reaction, rating.long("revision"))
            parsed.validate()
            rating.string("candidateId") to parsed
        }.also { require(it.size == array("ratings").length()) { "Duplicate candidate rating" } }
        return SharedRunParticipantState(
            participant = obj("participant").toParticipant(),
            revision = long("revision"),
            finished = bool("finished"),
            ratings = ratings
        )
    }

    private fun SharedRunPacket.validate() {
        require(protocolVersion == SHARED_RUN_PROTOCOL_VERSION) { "Unsupported sync packet version" }
        require(isUuid(sessionId)) { "Invalid sync packet session ID" }
        manifest?.validate()
        manifest?.let { require(it.id == sessionId) { "Packet manifest ID does not match" } }
        sender.validate(manifest?.candidates?.map { it.id }?.toSet() ?: sender.ratings.keys)
    }

    private fun SharedRunSession.validate() {
        manifest.validate()
        require(pairingSecret.matches(Regex("[0-9a-f]{64}"))) { "Invalid pairing secret" }
        require(participantStates.size in 1..2) { "Invalid shared-run participant count" }
        require(localParticipantId in participantStates) { "Local participant is missing" }
        val ownerState = participantStates[manifest.owner.id]
        require(ownerState != null && ownerState.participant == manifest.owner) { "Shared-run owner is missing" }
        if (participantStates.size == 1) {
            require(localParticipantId == manifest.owner.id) { "A joined run must retain both participants" }
        }
        val candidateIds = manifest.candidates.map { it.id }.toSet()
        participantStates.forEach { (id, state) ->
            require(id == state.participant.id) { "Participant map key mismatch" }
            state.validate(candidateIds)
        }
    }

    private fun JSONObject.requireKeys(
        vararg expected: String,
        optional: Set<String> = emptySet()
    ) {
        val actual = keys().asSequence().toSet()
        val required = expected.toSet()
        require(actual.containsAll(required) && actual.all { it in required || it in optional }) {
            "Unexpected or missing JSON fields"
        }
    }

    private fun JSONObject.string(key: String): String =
        (get(key) as? String) ?: error("Expected string field: $key")

    private fun Any.stringValue(): String =
        (this as? String) ?: error("Expected string value")

    private fun JSONObject.int(key: String): Int {
        val value = number(key).toDouble()
        require(value.isFinite() && value % 1.0 == 0.0 && value in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble()) {
            "Invalid integer field: $key"
        }
        return value.toInt()
    }

    private fun JSONObject.long(key: String): Long {
        val value = number(key).toDouble()
        require(value.isFinite() && value % 1.0 == 0.0 && value in Long.MIN_VALUE.toDouble()..Long.MAX_VALUE.toDouble()) {
            "Invalid long field: $key"
        }
        return value.toLong()
    }

    private fun JSONObject.bool(key: String): Boolean =
        get(key) as? Boolean ?: error("Expected boolean field: $key")

    private fun JSONObject.number(key: String): Number =
        get(key) as? Number ?: error("Expected numeric field: $key")

    private fun Any.float(): Float {
        val number = this as? Number ?: error("Expected numeric value")
        val double = number.toDouble()
        val float = double.toFloat()
        require(double.isFinite() && float.isFinite() && float.toDouble() == double) { "Invalid rating value" }
        return float
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { index ->
        get(index) as? JSONObject ?: error("Expected JSON object")
    }

    private fun JSONObject.obj(key: String): JSONObject =
        get(key) as? JSONObject ?: error("Expected object field: $key")

    private fun JSONObject.array(key: String): JSONArray =
        get(key) as? JSONArray ?: error("Expected array field: $key")

    private fun checkedBytes(value: String): ByteArray =
        value.toByteArray(StandardCharsets.UTF_8).also {
            require(it.size <= MAX_JSON_BYTES) { "Shared-run data is too large" }
        }

    private fun checkedText(bytes: ByteArray): String {
        require(bytes.size <= MAX_JSON_BYTES) { "Shared-run data is too large" }
        return bytes.toString(StandardCharsets.UTF_8)
    }
}
