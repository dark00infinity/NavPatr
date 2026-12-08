package com.navpatr.core.codec

import com.navpatr.core.common.ByteReader
import com.navpatr.core.common.ByteWriter
import com.navpatr.core.model.DeviceCert

/** Device certificate v2 (Build Spec §5.15). Checking the server signature is the crypto layer's job. */
object CertCodec {
    private const val U32_MAX = 0xFFFF_FFFFL

    /** The bytes the server signs: everything before its signature. */
    fun signedBytes(cert: DeviceCert): ByteArray {
        require(cert.serverKeyId in 0..0xFF && cert.flags in 0..0xFFFF)
        require(cert.issuedAt in 0..U32_MAX && cert.expiresAt in 0..U32_MAX)
        require(cert.userId.size == 8 && cert.signingKey.size == 33)
        require(cert.encryptionKey.size == 32 && cert.bindingId.size == 8)
        return ByteWriter(DeviceCert.BYTES)
            .u8(DeviceCert.VERSION)
            .u8(cert.serverKeyId)
            .bytes(cert.userId)
            .bytes(cert.signingKey)
            .bytes(cert.encryptionKey)
            .bytes(cert.bindingId)
            .u16(cert.flags)
            .u32(cert.issuedAt)
            .u32(cert.expiresAt)
            .toByteArray()
    }

    fun encode(cert: DeviceCert): ByteArray {
        require(cert.serverSignature.size == 64)
        return ByteWriter(DeviceCert.BYTES).raw(signedBytes(cert)).bytes(cert.serverSignature).toByteArray()
    }

    fun decode(data: ByteArray): DeviceCert? {
        if (data.size != DeviceCert.BYTES) return null
        val reader = ByteReader(data)
        if (reader.u8() != DeviceCert.VERSION) return null
        return DeviceCert(
            serverKeyId = reader.u8() ?: return null,
            userId = reader.bytes(8) ?: return null,
            signingKey = reader.bytes(33) ?: return null,
            encryptionKey = reader.bytes(32) ?: return null,
            bindingId = reader.bytes(8) ?: return null,
            flags = reader.u16() ?: return null,
            issuedAt = reader.u32() ?: return null,
            expiresAt = reader.u32() ?: return null,
            serverSignature = reader.bytes(64) ?: return null,
        )
    }
}
