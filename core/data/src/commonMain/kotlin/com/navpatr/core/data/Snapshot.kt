@file:OptIn(ExperimentalSerializationApi::class)

package com.navpatr.core.data

import com.navpatr.core.model.ReportReason
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.cbor.ByteString
import kotlinx.serialization.cbor.Cbor

/** Where a node keeps its state. The implementation encrypts it and writes it safely. */
interface SnapshotStore {
    /** Null when nothing was saved or it cannot be read. */
    fun load(): ByteArray?

    fun save(data: ByteArray)
}

@Serializable
internal class SavedMessage(
    val receivedAt: Long,
    @ByteString val data: ByteArray,
)

@Serializable
internal class SavedReport(
    val itemId: String,
    val sender: String,
    val kind: String,
    val text: String,
    val reason: ReportReason,
    val atMs: Long,
)

/** Everything a node remembers across restarts. */
@Serializable
internal class Snapshot(
    val counter: Long = 0,
    val messages: List<SavedMessage> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val blocked: Set<String> = emptySet(),
    val reports: List<SavedReport> = emptyList(),
) {
    fun encode(): ByteArray = Cbor.encodeToByteArray(serializer(), this)

    companion object {
        fun decode(data: ByteArray): Snapshot? = try {
            Cbor.decodeFromByteArray(serializer(), data)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
