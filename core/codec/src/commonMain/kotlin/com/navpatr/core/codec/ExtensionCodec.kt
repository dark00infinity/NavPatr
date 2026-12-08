package com.navpatr.core.codec

import com.navpatr.core.common.ByteReader
import com.navpatr.core.common.ByteWriter
import com.navpatr.core.common.Bytes
import com.navpatr.core.common.Sha256
import com.navpatr.core.model.Envelope
import com.navpatr.core.model.Extension

/** The extension list: a total length, then type, length and value for each (Build Spec §5.5). */
object ExtensionCodec {
    private const val ENTRY_HEADER = 3
    private const val KEY_BYTES = 33

    private val fixedSizes =
        mapOf(Extension.REPLY_TO to 16, Extension.ACK_FOR to 16, Extension.MEDIA_REF to 37, Extension.SENDER_KEY to KEY_BYTES)

    internal fun encode(
        writer: ByteWriter,
        extensions: List<Extension>,
    ) {
        val total = extensions.sumOf { ENTRY_HEADER + it.value.size }
        require(total <= Envelope.MAX_EXTENSION_BYTES) { "extensions too large" }
        writer.u16(total)
        extensions.forEach {
            require(it.type in 0..0xFF && hasValidSize(it.type, it.value.size)) { "bad extension" }
            writer.u8(it.type).u16(it.value.size).bytes(it.value)
        }
    }

    internal fun decode(reader: ByteReader): List<Extension>? {
        val total = reader.u16() ?: return null
        if (total > Envelope.MAX_EXTENSION_BYTES || total > reader.remaining) return null
        val end = reader.position + total
        val out = mutableListOf<Extension>()
        while (reader.position < end) {
            if (end - reader.position < ENTRY_HEADER) return null
            val type = reader.u8() ?: return null
            val length = reader.u16() ?: return null
            if (length > end - reader.position || !hasValidSize(type, length)) return null
            out += Extension(type, reader.bytes(length) ?: return null)
        }
        return out
    }

    private fun hasValidSize(
        type: Int,
        size: Int,
    ): Boolean = fixedSizes[type]?.let { it == size } ?: true

    /**
     * The key a self-keyed envelope carries (Build Spec §5.1): exactly one compressed P-256 key whose
     * hash matches the sender's device ID. Decoding the point and verifying the signature are the
     * crypto layer's job; this alone proves nothing.
     */
    fun senderKey(
        envelope: Envelope,
        sha256: Sha256,
    ): Bytes? {
        val keys = envelope.extensions.orEmpty().filter { it.type == Extension.SENDER_KEY }
        val key = keys.singleOrNull()?.value ?: return null
        if (key.size != KEY_BYTES || key[0].toInt() !in 2..3) return null
        val id = Bytes.of(sha256.digest(key.toByteArray())).take(Envelope.DEVICE_ID_BYTES)
        return key.takeIf { id == envelope.senderDeviceId }
    }
}
