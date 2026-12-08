package com.navpatr.core.codec

import com.navpatr.core.common.ByteReader
import com.navpatr.core.common.ByteWriter
import com.navpatr.core.common.Bytes
import com.navpatr.core.common.Sha256
import com.navpatr.core.model.AreaKind
import com.navpatr.core.model.Envelope
import com.navpatr.core.model.EnvelopeFlags
import com.navpatr.core.model.Extension

/**
 * Binary form of Envelope v1 (Build Spec §5.1). Decoding is strict: it returns null for anything
 * malformed and never reads outside the input. It does not check signatures; relays must do that
 * before they look at the payload.
 */
object EnvelopeCodec {
    private const val HOP_COUNT_OFFSET = 4
    private const val U32_MAX = 0xFFFF_FFFFL

    fun encode(envelope: Envelope): ByteArray {
        require(envelope.signature.size == Envelope.SIGNATURE_BYTES)
        return ByteWriter().raw(unsigned(envelope)).bytes(envelope.signature).toByteArray()
    }

    /** The bytes a signature covers: everything before it, with the hop count set to zero. */
    fun signedBytes(envelope: Envelope): ByteArray = unsigned(envelope).also { it[HOP_COUNT_OFFSET] = 0 }

    /** First 16 bytes of SHA-256 over the signed bytes. Never derived from the signature. */
    fun messageId(
        envelope: Envelope,
        sha256: Sha256,
    ): Bytes = Bytes.of(sha256.digest(signedBytes(envelope))).take(Envelope.MESSAGE_ID_BYTES)

    fun decode(
        data: ByteArray,
        maxPayload: Int = Envelope.MAX_BLE_PAYLOAD,
    ): Envelope? {
        val reader = ByteReader(data)
        if (reader.u8() != Envelope.VERSION) return null
        val type = reader.u8() ?: return null
        val flags = reader.u8() ?: return null
        val hopLimit = reader.u8() ?: return null
        val hopCount = reader.u8() ?: return null
        if (reader.u8() != Envelope.SIG_ALG_ECDSA_P256) return null
        val sender = reader.bytes(Envelope.DEVICE_ID_BYTES) ?: return null
        val ledgerSeq = reader.u32() ?: return null
        val timestamp = reader.u32() ?: return null
        val counter = reader.u32() ?: return null
        val areaCode = reader.u8() ?: return null
        val areaKind = AreaKind.entries.firstOrNull { it.code == areaCode } ?: return null
        val area = reader.u32() ?: return null
        val group = reader.bytes(Envelope.GROUP_ID_BYTES) ?: return null
        val epoch = reader.u32() ?: return null
        val length = reader.u16() ?: return null
        if (length > maxPayload) return null
        val payload = reader.bytes(length) ?: return null
        val extensions =
            if (flags and EnvelopeFlags.HAS_EXTENSIONS != 0) {
                ExtensionCodec.decode(reader) ?: return null
            } else {
                null
            }
        if (reader.remaining != Envelope.SIGNATURE_BYTES) return null
        val signature = reader.bytes(Envelope.SIGNATURE_BYTES) ?: return null
        return Envelope(
            typeCode = type,
            flags = flags,
            hopLimit = hopLimit,
            hopCount = hopCount,
            senderDeviceId = sender,
            ledgerSeq = ledgerSeq,
            timestamp = timestamp,
            monoCounter = counter,
            areaKind = areaKind,
            area = area,
            groupId = group,
            epochId = epoch,
            payload = payload,
            extensions = extensions,
            signature = signature,
        )
    }

    private fun unsigned(envelope: Envelope): ByteArray {
        validate(envelope)
        val extensionBit = EnvelopeFlags.HAS_EXTENSIONS
        val flags = if (envelope.extensions == null) envelope.flags and extensionBit.inv() else envelope.flags or extensionBit
        val writer =
            ByteWriter(Envelope.HEADER_BYTES + envelope.payload.size)
                .u8(Envelope.VERSION)
                .u8(envelope.typeCode)
                .u8(flags)
                .u8(envelope.hopLimit)
                .u8(envelope.hopCount)
                .u8(Envelope.SIG_ALG_ECDSA_P256)
                .bytes(envelope.senderDeviceId)
                .u32(envelope.ledgerSeq)
                .u32(envelope.timestamp)
                .u32(envelope.monoCounter)
                .u8(envelope.areaKind.code)
                .u32(envelope.area)
                .bytes(envelope.groupId)
                .u32(envelope.epochId)
                .u16(envelope.payload.size)
                .bytes(envelope.payload)
        envelope.extensions?.let { ExtensionCodec.encode(writer, it) }
        return writer.toByteArray()
    }

    private fun validate(envelope: Envelope) {
        val bytes = listOf(envelope.typeCode, envelope.flags, envelope.hopLimit, envelope.hopCount)
        require(bytes.all { it in 0..0xFF }) { "byte field out of range" }
        val words =
            listOf(envelope.ledgerSeq, envelope.timestamp, envelope.monoCounter, envelope.area, envelope.epochId)
        require(words.all { it in 0..U32_MAX }) { "u32 field out of range" }
        require(envelope.senderDeviceId.size == Envelope.DEVICE_ID_BYTES) { "device id size" }
        require(envelope.groupId.size == Envelope.GROUP_ID_BYTES) { "group id size" }
        require(envelope.payload.size <= Envelope.MAX_PAYLOAD) { "payload too large" }
    }
}
