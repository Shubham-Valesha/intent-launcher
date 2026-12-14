package com.intentlauncher.app.memory

import com.intentlauncher.app.execution.ActionDestination
import com.intentlauncher.app.execution.ActionKind
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * Encodes memory records as opaque preference strings.
 *
 * Ids and labels are Base64-URL encoded, so a record can never be read back as a
 * sentence, and the codec tolerates any characters in an app label.
 * Malformed or unknown values are ignored instead of failing startup.
 */
object MemoryCodec {

    private const val VERSION = "v1"
    private const val SEPARATOR = "|"

    private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder: Base64.Decoder = Base64.getUrlDecoder()

    fun encode(record: ActionRecord): String = listOf(
        VERSION,
        record.destination.kind.name,
        encoder.encodeToString(record.destination.id.toByteArray(StandardCharsets.UTF_8)),
        encoder.encodeToString(record.destination.label.toByteArray(StandardCharsets.UTF_8)),
        record.lastUsedAt.toString(),
        record.count.toString(),
    ).joinToString(SEPARATOR)

    fun decode(value: String): ActionRecord? {
        val parts = value.split(SEPARATOR)
        if (parts.size != 6 || parts[0] != VERSION) return null

        val kind = runCatching { ActionKind.valueOf(parts[1]) }.getOrNull() ?: return null
        val id = decodeText(parts[2]) ?: return null
        val label = decodeText(parts[3]) ?: return null
        val lastUsedAt = parts[4].toLongOrNull() ?: return null
        val count = parts[5].toIntOrNull() ?: return null
        if (id.isBlank() || label.isBlank() || lastUsedAt < 0L || count < 1) return null

        return ActionRecord(
            destination = ActionDestination(kind, id, label),
            lastUsedAt = lastUsedAt,
            count = count,
        )
    }

    fun encodeAll(records: List<ActionRecord>): Set<String> =
        records.mapTo(LinkedHashSet()) { encode(it) }

    fun decodeAll(values: Set<String>): List<ActionRecord> =
        values.mapNotNull { decode(it) }
            .sortedByDescending { it.lastUsedAt }

    private fun decodeText(value: String): String? = runCatching {
        String(decoder.decode(value), StandardCharsets.UTF_8)
    }.getOrNull()
}
