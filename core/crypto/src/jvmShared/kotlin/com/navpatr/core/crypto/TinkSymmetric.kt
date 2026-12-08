package com.navpatr.core.crypto

import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.AesGcmKey
import com.google.crypto.tink.aead.AesGcmParameters
import com.google.crypto.tink.subtle.Hkdf
import com.google.crypto.tink.util.SecretBytes
import java.security.GeneralSecurityException
import com.google.crypto.tink.Aead as TinkPrimitive

private const val KEY_BYTES = 32
private const val IV_BYTES = 12
private const val TAG_BYTES = 16

/** HKDF-SHA256 (RFC 5869). */
fun hkdfSha256(
    inputKey: ByteArray,
    salt: ByteArray,
    info: ByteArray,
    size: Int,
): ByteArray = Hkdf.computeHkdf("HMACSHA256", inputKey, salt, info, size)

/** AES-256-GCM through Tink. Output is `iv(12) ‖ ciphertext ‖ tag(16)`; Tink picks a fresh IV each time. */
class TinkAead private constructor(
    private val primitive: TinkPrimitive,
) : Aead {
    override fun seal(
        plaintext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray? = try {
        primitive.encrypt(plaintext, associatedData)
    } catch (_: GeneralSecurityException) {
        null
    }

    override fun open(
        sealed: ByteArray,
        associatedData: ByteArray,
    ): ByteArray? = try {
        primitive.decrypt(sealed, associatedData)
    } catch (_: GeneralSecurityException) {
        null
    }

    companion object {
        fun of(key: ByteArray): TinkAead {
            require(key.size == KEY_BYTES) { "key size" }
            AeadConfig.register()
            val parameters =
                AesGcmParameters
                    .builder()
                    .setKeySizeBytes(KEY_BYTES)
                    .setIvSizeBytes(IV_BYTES)
                    .setTagSizeBytes(TAG_BYTES)
                    .setVariant(AesGcmParameters.Variant.NO_PREFIX)
                    .build()
            val imported =
                AesGcmKey
                    .builder()
                    .setParameters(parameters)
                    .setKeyBytes(SecretBytes.copyFrom(key, InsecureSecretKeyAccess.get()))
                    .build()
            val handle =
                KeysetHandle
                    .newBuilder()
                    .addEntry(KeysetHandle.importKey(imported).withRandomId().makePrimary())
                    .build()
            return TinkAead(handle.getPrimitive(RegistryConfiguration.get(), TinkPrimitive::class.java))
        }
    }
}
