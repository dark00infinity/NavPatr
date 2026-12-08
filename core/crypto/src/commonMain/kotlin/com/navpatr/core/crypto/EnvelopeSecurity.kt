package com.navpatr.core.crypto

import com.navpatr.core.codec.EnvelopeCodec
import com.navpatr.core.codec.ExtensionCodec
import com.navpatr.core.common.Bytes
import com.navpatr.core.common.Sha256
import com.navpatr.core.model.Envelope

/** Signing and checking envelopes (Build Spec §5.1). */
class EnvelopeSecurity(
    private val sha256: Sha256,
    private val verifier: SignatureVerifier,
) {
    /** First 8 B of SHA-256 over the compressed public key. */
    fun deviceId(publicKey: Bytes): Bytes {
        val hash = Bytes.of(sha256.digest(publicKey.toByteArray()))
        return hash.take(Envelope.DEVICE_ID_BYTES)
    }

    /**
     * Returns [envelope] with its signature filled in. Null when the sender ID is not the signer's, when
     * an SOS or its acknowledgement does not carry the signer's key, or when signing fails.
     */
    fun sign(
        envelope: Envelope,
        signer: Signer,
    ): Envelope? {
        val ownId = envelope.senderDeviceId == deviceId(signer.publicKey)
        val carriesKey =
            envelope.type?.isSelfKeyed != true || ExtensionCodec.senderKey(envelope, sha256) == signer.publicKey
        if (!ownId || !carriesKey) return null
        val signature = signer.sign(EnvelopeCodec.signedBytes(envelope))
        return signature?.takeIf(EcdsaSignature::isCanonical)?.let { envelope.copy(signature = it) }
    }

    /**
     * True only when the sender signed this envelope. SOS and its acknowledgement are checked with the
     * key they carry. Every other type needs [knownKey] from the sender's certificate; a key carried
     * inside such an envelope counts for nothing. A true result does not say who the sender is.
     */
    fun verify(
        envelope: Envelope,
        knownKey: Bytes? = null,
    ): Boolean {
        val key =
            if (envelope.type?.isSelfKeyed == true) ExtensionCodec.senderKey(envelope, sha256) else knownKey
        return key != null &&
            envelope.senderDeviceId == deviceId(key) &&
            EcdsaSignature.isCanonical(envelope.signature) &&
            verifier.verify(key, EnvelopeCodec.signedBytes(envelope), envelope.signature)
    }
}
