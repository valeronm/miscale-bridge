package com.miscalebridge.app.backup

import com.miscalebridge.app.db.WeighInEntity
import com.miscalebridge.app.profile.UserProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull

@Serializable
data class BackupSettings(val profile: UserProfile, val autoWrite: Boolean)

/** [settings] is null when the app had none saved. */
data class BackupContent(val settings: BackupSettings?, val weighIns: List<WeighInEntity>)

sealed interface BackupRead {
    data class Restorable(val content: BackupContent) : BackupRead
    data object Newer : BackupRead
    data object Damaged : BackupRead
    data object NotOurs : BackupRead
}

object BackupFile {
    private const val FORMAT = "miscale-bridge-backup"

    /** Stays when a field is added: the reader skips an unknown field, and older files need a default for it. */
    private const val VERSION = 1

    /** Far inside what java.time can show in every time zone. */
    private val TIMESTAMPS = -253_402_300_799L..253_402_300_799L

    /** Has to stay above any text the app stores, or the app refuses its own export. */
    private const val MAX_TEXT = 10_000

    @Serializable
    private data class Document(
        val format: String,
        val version: Int,
        val settings: BackupSettings?,
        val weighIns: List<WeighInEntity>,
    )

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun write(content: BackupContent): ByteArray =
        json.encodeToString(Document(FORMAT, VERSION, content.settings, content.weighIns.map { it.writable() }))
            .encodeToByteArray()

    /** JSON has no infinite number, and a row imported with a weight of 0 can have an infinite share of water. */
    private fun WeighInEntity.writable() = copy(waterPercent = waterPercent?.takeIf(Double::isFinite))

    fun read(bytes: ByteArray): BackupRead {
        val text = bytes.decodeToString()
        // Parsing takes several times the size of the text, and the user can pick any file.
        if (FORMAT !in text) return BackupRead.NotOurs
        val root = try {
            json.parseToJsonElement(text)
        } catch (_: SerializationException) {
            return BackupRead.Damaged
        }
        if (root !is JsonObject || (root["format"] as? JsonPrimitive)?.content != FORMAT) return BackupRead.NotOurs
        val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: return BackupRead.Damaged
        if (version > VERSION) return BackupRead.Newer
        val document = try {
            json.decodeFromJsonElement<Document>(root)
        } catch (_: IllegalArgumentException) {
            return BackupRead.Damaged
        }
        val content = BackupContent(document.settings, document.weighIns)
        return if (content.isUsable()) BackupRead.Restorable(content) else BackupRead.Damaged
    }

    /** Android can't read back a row over 2 MB. */
    private fun WeighInEntity.fitsInACursor(): Boolean =
        listOfNotNull(rawHex, dataOriginPackageName, dataOriginAppLabel).all { it.length <= MAX_TEXT }

    /** A stored bad key or time would crash the app each time it starts. */
    private fun BackupContent.isUsable(): Boolean =
        settings?.profile?.problems().isNullOrEmpty() &&
            weighIns.all { it.timestampEpochSec in TIMESTAMPS && it.fitsInACursor() } &&
            weighIns.distinctBy { it.key }.size == weighIns.size
}
