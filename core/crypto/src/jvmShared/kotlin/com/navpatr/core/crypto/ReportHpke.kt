package com.navpatr.core.crypto

import com.google.crypto.tink.HybridDecrypt
import com.google.crypto.tink.HybridEncrypt
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.Key
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.hybrid.HpkeParameters
import com.google.crypto.tink.hybrid.HpkePrivateKey
import com.google.crypto.tink.hybrid.HpkePublicKey
import com.google.crypto.tink.hybrid.HybridConfig
import com.google.crypto.tink.util.SecretBytes
import com.navpatr.core.common.Bytes
import java.security.GeneralSecurityException
import com.google.crypto.tink.util.Bytes as TinkBytes

/**
 * Reports to the server (Build Spec §7): HPKE base mode with DHKEM(P-256, HKDF-SHA256), HKDF-SHA256 and
 * AES-256-GCM, through Tink. The result is `enc(65) ‖ ciphertext ‖ tag(16)`.
 */
object ReportHpke {
    /** Keeps these ciphertexts apart from any other use of HPKE. */
    private val info = "NavPatr report v1".encodeToByteArray()

    private val parameters: HpkeParameters by lazy {
        HybridConfig.register()
        HpkeParameters
            .builder()
            .setKemId(HpkeParameters.KemId.DHKEM_P256_HKDF_SHA256)
            .setKdfId(HpkeParameters.KdfId.HKDF_SHA256)
            .setAeadId(HpkeParameters.AeadId.AES_256_GCM)
            .setVariant(HpkeParameters.Variant.NO_PREFIX)
            .build()
    }

    /**
     * Used on the phone.
     * @param serverKey the server's report key, an uncompressed P-256 point (65 B)
     */
    fun seal(
        serverKey: Bytes,
        report: ByteArray,
    ): ByteArray? = try {
        handle(publicKey(serverKey))
            .getPrimitive(RegistryConfiguration.get(), HybridEncrypt::class.java)
            .encrypt(report, info)
    } catch (_: GeneralSecurityException) {
        null
    }

    /** Used by the server and by tests. Phones never hold the private half. */
    fun open(
        serverKey: Bytes,
        serverPrivateKey: ByteArray,
        sealed: ByteArray,
    ): ByteArray? = try {
        val secret = SecretBytes.copyFrom(serverPrivateKey, InsecureSecretKeyAccess.get())
        handle(HpkePrivateKey.create(publicKey(serverKey), secret))
            .getPrimitive(RegistryConfiguration.get(), HybridDecrypt::class.java)
            .decrypt(sealed, info)
    } catch (_: GeneralSecurityException) {
        null
    }

    private fun publicKey(bytes: Bytes): HpkePublicKey {
        val point = TinkBytes.copyFrom(bytes.toByteArray())
        return HpkePublicKey.create(parameters, point, null)
    }

    private fun handle(key: Key): KeysetHandle = KeysetHandle
        .newBuilder()
        .addEntry(KeysetHandle.importKey(key).withRandomId().makePrimary())
        .build()
}
