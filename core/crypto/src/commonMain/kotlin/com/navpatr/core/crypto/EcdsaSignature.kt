@file:Suppress("ReturnCount") // A strict parser leaves at the first fault.

package com.navpatr.core.crypto

import com.navpatr.core.common.Bytes

/**
 * Signature encodings of Build Spec §5.2. This is byte formatting only; signing and checking are done
 * by the platform. The wire form is 64 B `r‖s`, with r and s below the group order and s in the lower
 * half, so that a signature cannot be rewritten into a second valid one.
 */
object EcdsaSignature {
    private const val SCALAR = 32
    private const val SIZE = SCALAR * 2
    private const val SEQUENCE = 0x30
    private const val INTEGER = 0x02
    private const val SHORT_FORM_LIMIT = 0x80
    private const val SIGN_BIT = 0x80

    /** Order of the P-256 base point. */
    private val order = hex("ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551")

    /** The largest accepted S: the order halved, rounding down. */
    private val halfOrder = hex("7fffffff800000007fffffffffffffffde737d56d38bcf4279dce5617e3192a8")

    /** True when [signature] is in the only form the network accepts. */
    fun isCanonical(signature: Bytes): Boolean {
        if (signature.size != SIZE) return false
        val raw = signature.toByteArray()
        return isScalar(raw.copyOfRange(0, SCALAR)) &&
            isScalar(raw.copyOfRange(SCALAR, SIZE)) &&
            compare(raw.copyOfRange(SCALAR, SIZE), halfOrder) <= 0
    }

    /**
     * Converts a strict DER signature to the wire form, replacing a high S with `order - S`.
     * @return null when the input is not canonical DER or holds a value outside 1 until the order
     */
    fun fromDer(der: ByteArray): Bytes? {
        if (der.size < 2 || der[0].toInt() != SEQUENCE) return null
        val length = der[1].toInt() and 0xFF
        if (length >= SHORT_FORM_LIMIT || length != der.size - 2) return null
        val first = readInteger(der, 2) ?: return null
        val second = readInteger(der, first.second) ?: return null
        if (second.second != der.size) return null
        val r = first.first
        val s = second.first
        if (!isScalar(r) || !isScalar(s)) return null
        val low = if (compare(s, halfOrder) > 0) subtract(order, s) else s
        return Bytes.of(r + low)
    }

    /** DER form of a wire signature, for platform verifiers. */
    fun toDer(signature: Bytes): ByteArray? {
        if (signature.size != SIZE) return null
        val raw = signature.toByteArray()
        val body = writeInteger(raw.copyOfRange(0, SCALAR)) + writeInteger(raw.copyOfRange(SCALAR, SIZE))
        return byteArrayOf(SEQUENCE.toByte(), body.size.toByte()) + body
    }

    /** @return the value padded to 32 B and the offset after it */
    private fun readInteger(
        der: ByteArray,
        at: Int,
    ): Pair<ByteArray, Int>? {
        if (at + 2 > der.size || der[at].toInt() != INTEGER) return null
        val length = der[at + 1].toInt() and 0xFF
        val start = at + 2
        if (length == 0 || length > SCALAR + 1 || start + length > der.size) return null
        val lead = der[start].toInt() and 0xFF
        // Negative numbers and unneeded leading zeros are not canonical.
        val negative = lead and SIGN_BIT != 0
        val padded = lead == 0 && length > 1
        val needless = padded && der[start + 1].toInt() and SIGN_BIT == 0
        if (negative || needless) return null
        val skip = if (padded) 1 else 0
        val size = length - skip
        if (size > SCALAR) return null
        val value = ByteArray(SCALAR)
        der.copyInto(value, SCALAR - size, start + skip, start + length)
        return value to start + length
    }

    private fun writeInteger(value: ByteArray): ByteArray {
        var start = 0
        while (start < value.size - 1 && value[start].toInt() == 0) start++
        val digits = value.copyOfRange(start, value.size)
        val body = if (digits[0].toInt() and SIGN_BIT != 0) byteArrayOf(0) + digits else digits
        return byteArrayOf(INTEGER.toByte(), body.size.toByte()) + body
    }

    /** True from 1 up to, not including, the order. */
    private fun isScalar(value: ByteArray): Boolean = value.any { it.toInt() != 0 } && compare(value, order) < 0

    /** Unsigned comparison of equally long big-endian numbers. Signatures are public, so timing leaks nothing. */
    private fun compare(
        left: ByteArray,
        right: ByteArray,
    ): Int {
        for (index in left.indices) {
            val difference = (left[index].toInt() and 0xFF) - (right[index].toInt() and 0xFF)
            if (difference != 0) return difference
        }
        return 0
    }

    private fun subtract(
        from: ByteArray,
        value: ByteArray,
    ): ByteArray {
        val out = ByteArray(from.size)
        var borrow = 0
        for (index in from.indices.reversed()) {
            val difference = (from[index].toInt() and 0xFF) - (value[index].toInt() and 0xFF) - borrow
            borrow = if (difference < 0) 1 else 0
            out[index] = difference.toByte()
        }
        return out
    }

    private fun hex(text: String): ByteArray = checkNotNull(Bytes.fromHex(text)).toByteArray()
}
