package com.navpatr.core.crypto

import com.navpatr.core.common.Bytes
import java.math.BigInteger
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val ORDER = "ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551"
private const val HALF = "7fffffff800000007fffffffffffffffde737d56d38bcf4279dce5617e3192a8"

class SignatureTest {
    // RFC 6979 appendix A.2.5, P-256 with SHA-256.
    private val key = bytes("0360fed4ba255a9d31c961eb74c6356d68c049b8923b61fa6ce669622e60f29fb6")
    private val sampleR = "efd48b2aacb6a8fd1140dd9cd45e81d69d2c877b56aaf991c34d0ea84eaf3716"
    private val sampleHighS = "f7cb1c942d657c41d436c7a1b6e29f65f3e900dbb9aff4064dc4ab2f843acda8"
    private val testSignature =
        "f1abb023518351cd71d881567b1ea663ed3efcf6c5132b354f28d3b0b7d38367" +
            "019f4113742a2b14bd25926b49c649155f267e60d3814b4c0cc84250e46f0083"

    private fun order() = BigInteger(ORDER, 16)

    @Test
    fun publishedSignatureVerifies() {
        assertTrue(JcaVerifier.verify(key, "test".encodeToByteArray(), bytes(testSignature)))
        assertFalse(JcaVerifier.verify(key, "tesT".encodeToByteArray(), bytes(testSignature)))
    }

    @Test
    fun highSIsRefusedAndNormalisingFixesIt() {
        val high = bytes(sampleR + sampleHighS)
        val message = "sample".encodeToByteArray()
        assertFalse(EcdsaSignature.isCanonical(high))
        assertFalse(JcaVerifier.verify(key, message, high))
        val der = assertNotNull(EcdsaSignature.toDer(high))
        val low = assertNotNull(EcdsaSignature.fromDer(der))
        val expected = order().subtract(BigInteger(sampleHighS, 16)).toString(16).padStart(64, '0')
        assertEquals(sampleR + expected, low.toHex())
        assertTrue(JcaVerifier.verify(key, message, low))
    }

    @Test
    fun theHalfOrderIsTheLimit() {
        val one = "00".repeat(31) + "01"
        val above = BigInteger(HALF, 16).add(BigInteger.ONE).toString(16)
        assertEquals(order().shiftRight(1).toString(16), HALF)
        assertTrue(EcdsaSignature.isCanonical(bytes(one + HALF)))
        assertFalse(EcdsaSignature.isCanonical(bytes(one + above)))
        assertFalse(EcdsaSignature.isCanonical(bytes(ORDER + one)))
        assertFalse(EcdsaSignature.isCanonical(bytes("00".repeat(32) + one)))
        assertFalse(EcdsaSignature.isCanonical(bytes(one + "00".repeat(32))))
        assertFalse(EcdsaSignature.isCanonical(bytes(one)))
    }

    @Test
    fun derIsReadStrictly() {
        assertNotNull(EcdsaSignature.fromDer(hex("3006020101020101")))
        val bad =
            mapOf(
                "empty" to "",
                "not a sequence" to "3106020101020101",
                "long form length" to "308106020101020101",
                "wrong length" to "3007020101020101",
                "trailing byte" to "300602010102010100",
                "extra byte inside" to "300702010102010100",
                "not an integer" to "3006030101020101",
                "empty integer" to "30050200020101",
                "negative" to "3006020181020101",
                "padded zero" to "300702020001020101",
                "zero r" to "3006020100020101",
                "integer past the end" to "3006020101020501",
                "one integer" to "3003020101",
                "r equals the order" to "3026022100${ORDER}020101",
                "oversized integer" to "3027022201${"00".repeat(33)}020101",
            )
        for ((name, text) in bad) assertNull(EcdsaSignature.fromDer(hex(text)), name)
    }

    @Test
    fun derAndWireFormsRoundTrip() {
        val random = Random(5)
        val order = order()
        repeat(2_000) {
            // Shifting makes short numbers common, which exercises padding.
            val r = BigInteger(1, random.nextBytes(32)).shiftRight(random.nextInt(0, 250)).mod(order).max(BigInteger.ONE)
            val s = BigInteger(1, random.nextBytes(32)).shiftRight(random.nextInt(0, 250)).mod(order).max(BigInteger.ONE)
            val wire = Bytes.of(fixed(r) + fixed(s))
            val back = assertNotNull(EcdsaSignature.fromDer(assertNotNull(EcdsaSignature.toDer(wire))))
            assertContentEquals(fixed(r) + fixed(s.min(order.subtract(s))), back.toByteArray())
        }
    }

    private fun fixed(value: BigInteger): ByteArray = hex(value.toString(16).padStart(64, '0'))

    @Test
    fun softwareKeySignsInTheWireForm() {
        val signer = P256.generateSoftwareSigner()
        val message = "synthetic".encodeToByteArray()
        repeat(200) {
            val signature = assertNotNull(signer.sign(message))
            assertTrue(EcdsaSignature.isCanonical(signature))
            assertTrue(JcaVerifier.verify(signer.publicKey, message, signature))
        }
        val other = P256.generateSoftwareSigner()
        assertFalse(JcaVerifier.verify(other.publicKey, message, assertNotNull(signer.sign(message))))
    }

    @Test
    fun keysThatAreNotPointsAreRefused() {
        assertNotNull(P256.publicKey(key))
        assertEquals(key, P256.compress(assertNotNull(P256.publicKey(key))))
        val bad =
            listOf(
                "04" + "11".repeat(32),
                "02" + "ff".repeat(32),
                // x = 1 has no point on P-256.
                "02" + "00".repeat(31) + "01",
                "02" + "11".repeat(31),
            )
        for (text in bad) assertNull(P256.publicKey(bytes(text)), text)
    }
}
