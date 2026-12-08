package com.navpatr.core.crypto

import com.google.crypto.tink.subtle.EllipticCurves
import com.navpatr.core.common.Bytes
import com.navpatr.core.common.Sha256
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPublicKeySpec

private const val ALGORITHM = "SHA256withECDSA"
private const val COMPRESSED_BYTES = 33

val platformSha256 = Sha256 { MessageDigest.getInstance("SHA-256").digest(it) }

/** P-256 keys and signatures through the platform's own providers. */
object P256 {
    fun compress(publicKey: PublicKey): Bytes = Bytes.of(
        EllipticCurves.pointEncode(
            EllipticCurves.CurveType.NIST_P256,
            EllipticCurves.PointFormatType.COMPRESSED,
            (publicKey as ECPublicKey).w,
        ),
    )

    /** @return null when the bytes are not a compressed point on the curve */
    fun publicKey(compressed: Bytes): PublicKey? {
        if (compressed.size != COMPRESSED_BYTES) return null
        return try {
            val point =
                EllipticCurves.pointDecode(
                    EllipticCurves.CurveType.NIST_P256,
                    EllipticCurves.PointFormatType.COMPRESSED,
                    compressed.toByteArray(),
                )
            val curve = EllipticCurves.getCurveSpec(EllipticCurves.CurveType.NIST_P256)
            KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, curve))
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    /** A key held in memory, for the simulator, the server and tests. Phones use the Android Keystore. */
    fun generateSoftwareSigner(): Signer {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val pair = generator.generateKeyPair()
        return JcaSigner(pair.private, compress(pair.public))
    }
}

/** Signs with any JCA private key, including one that lives in the Android Keystore. */
class JcaSigner(
    private val privateKey: PrivateKey,
    override val publicKey: Bytes,
) : Signer {
    override fun sign(message: ByteArray): Bytes? = try {
        val signature = Signature.getInstance(ALGORITHM)
        signature.initSign(privateKey)
        signature.update(message)
        EcdsaSignature.fromDer(signature.sign())
    } catch (_: GeneralSecurityException) {
        null
    }
}

object JcaVerifier : SignatureVerifier {
    override fun verify(
        publicKey: Bytes,
        message: ByteArray,
        signature: Bytes,
    ): Boolean {
        val der = EcdsaSignature.toDer(signature)?.takeIf { EcdsaSignature.isCanonical(signature) }
        val key = P256.publicKey(publicKey)
        if (der == null || key == null) return false
        return try {
            val check = Signature.getInstance(ALGORITHM)
            check.initVerify(key)
            check.update(message)
            check.verify(der)
        } catch (_: GeneralSecurityException) {
            false
        }
    }
}
