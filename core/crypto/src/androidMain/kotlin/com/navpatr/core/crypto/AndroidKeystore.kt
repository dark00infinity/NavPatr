package com.navpatr.core.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.ProviderException
import java.security.spec.ECGenParameterSpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val PROVIDER = "AndroidKeyStore"

private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

/** Returns null instead of throwing for the ways the Keystore can fail on real phones. */
private inline fun <T> keystoreCall(block: () -> T?): T? = try {
    block()
} catch (_: GeneralSecurityException) {
    null
} catch (_: ProviderException) {
    null
} catch (_: IOException) {
    null
}

/**
 * The device signing key (Build Spec §6.1): P-256, never exportable, in StrongBox where the phone has
 * one and otherwise wherever the Keystore puts it. It needs no screen unlock, so SOS can always be signed.
 */
object KeystoreSigningKey {
    /** The existing key under [alias], or null when there is none. */
    fun load(alias: String): Signer? = keystoreCall {
        val store = keyStore()
        val private = store.getKey(alias, null) as? PrivateKey
        val certificate = store.getCertificate(alias)
        if (private == null || certificate == null) {
            null
        } else {
            JcaSigner(private, P256.compress(certificate.publicKey))
        }
    }

    /**
     * Loads the key, creating it on first use. [attestationChallenge] is recorded only when the key is
     * created; it comes from the server and is read back through [attestationChain].
     */
    fun loadOrCreate(
        alias: String,
        attestationChallenge: ByteArray? = null,
    ): Signer? = load(alias) ?: run {
        val strongBox =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && generate(alias, attestationChallenge, strongBox = true)
        if (strongBox || generate(alias, attestationChallenge, strongBox = false)) load(alias) else null
    }

    /** The attestation certificates, leaf first, DER encoded. Empty when unavailable. */
    fun attestationChain(alias: String): List<ByteArray> {
        val chain = keystoreCall { keyStore().getCertificateChain(alias) }
        return chain.orEmpty().map { it.encoded }
    }

    private fun generate(
        alias: String,
        challenge: ByteArray?,
        strongBox: Boolean,
    ): Boolean = keystoreCall {
        val spec =
            KeyGenParameterSpec
                .Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
        if (challenge != null) spec.setAttestationChallenge(challenge)
        if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) spec.setIsStrongBoxBacked(true)
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, PROVIDER)
        generator.initialize(spec.build())
        generator.generateKeyPair()
    } != null
}

/**
 * Wraps local secrets with an AES-256-GCM key that stays in the Keystore. The result is
 * `version(1) ‖ iv(12) ‖ ciphertext ‖ tag(16)` and survives the app being closed or killed.
 */
class KeystoreKeyWrapper(
    private val alias: String,
) : KeyWrapper {
    override fun wrap(
        secret: ByteArray,
        purpose: String,
    ): ByteArray? = keystoreCall {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, existingKey() ?: createKey())
        cipher.updateAAD(purpose.encodeToByteArray())
        val sealed = cipher.doFinal(secret)
        cipher.iv.takeIf { it.size == IV_BYTES }?.let { byteArrayOf(VERSION) + it + sealed }
    }

    override fun unwrap(
        wrapped: ByteArray,
        purpose: String,
    ): ByteArray? {
        if (wrapped.size < HEADER_BYTES + TAG_BYTES || wrapped[0] != VERSION) return null
        return keystoreCall {
            existingKey()?.let { key ->
                val iv = GCMParameterSpec(TAG_BYTES * Byte.SIZE_BITS, wrapped, 1, IV_BYTES)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, iv)
                cipher.updateAAD(purpose.encodeToByteArray())
                cipher.doFinal(wrapped, HEADER_BYTES, wrapped.size - HEADER_BYTES)
            }
        }
    }

    private fun existingKey(): SecretKey? = keyStore().getKey(alias, null) as? SecretKey

    private fun createKey(): SecretKey {
        val spec =
            KeyGenParameterSpec
                .Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val VERSION: Byte = 1
        const val IV_BYTES = 12
        const val HEADER_BYTES = 1 + IV_BYTES
        const val TAG_BYTES = 16
        const val KEY_BITS = 256
    }
}
