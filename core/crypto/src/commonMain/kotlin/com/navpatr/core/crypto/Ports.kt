package com.navpatr.core.crypto

import com.navpatr.core.common.Bytes

/** A device signing key (Build Spec §6.1). The private half never leaves the implementation. */
interface Signer {
    /** P-256 public key, SEC1 compressed (33 B). */
    val publicKey: Bytes

    /** ECDSA over SHA-256 of [message] as 64 B `r‖s` with a low S, or null when the key cannot sign. */
    fun sign(message: ByteArray): Bytes?
}

fun interface SignatureVerifier {
    /** False for a bad key, a bad or high-S signature, or a signature that does not match. */
    fun verify(
        publicKey: Bytes,
        message: ByteArray,
        signature: Bytes,
    ): Boolean
}

/** Authenticated encryption under one 32 B key (AES-256-GCM). */
interface Aead {
    fun seal(
        plaintext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray?

    /** Null when the data, the associated data or the key is wrong. */
    fun open(
        sealed: ByteArray,
        associatedData: ByteArray,
    ): ByteArray?
}

/** Protects small local secrets (database key, account pickle key) with a key the platform holds. */
interface KeyWrapper {
    /** @param purpose bound to the result, so a blob made for one purpose does not open for another */
    fun wrap(
        secret: ByteArray,
        purpose: String,
    ): ByteArray?

    fun unwrap(
        wrapped: ByteArray,
        purpose: String,
    ): ByteArray?
}
