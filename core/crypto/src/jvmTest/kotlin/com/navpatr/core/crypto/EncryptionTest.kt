package com.navpatr.core.crypto

import com.google.crypto.tink.hybrid.HpkeParameters
import com.google.crypto.tink.hybrid.internal.HpkeContext
import com.google.crypto.tink.hybrid.internal.HpkeKemPrivateKey
import com.google.crypto.tink.hybrid.internal.HpkePrimitiveFactory
import com.navpatr.core.common.Bytes
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import com.google.crypto.tink.util.Bytes as TinkBytes

class EncryptionTest {
    private val serverKey = Bytes.of(vector("report_key"))
    private val serverPrivate = vector("report_private")

    /**
     * RFC 9180 appendix A.3.1 (P-256, HKDF-SHA256, AES-128-GCM). The RFC's messages carry associated
     * data, which Tink's public API does not take, so this uses Tink's HPKE core directly.
     */
    @Test
    fun tinkOpensTheRfc9180Vector() {
        val enc =
            hex(
                "04a92719c6195d5085104f469a8b9814d5838ff72b60501e2c4466e5e67b325ac98536d7b61a1af4b78e5b7f951c0900" +
                    "be863c403ce65c9bfcb9382657222d18c4",
            )
        val publicKey =
            hex(
                "04fe8c19ce0905191ebc298a9245792531f26f0cece2460639e8bc39cb7f706a826a779b4cf969b8a0e539c7f62fb3d3" +
                    "0ad6aa8f80e30f1d128aafd68a2ce72ea0",
            )
        val privateKey = hex("f3ce7fdae57e1a310d87f1ebbde6f328be0a99cdbcadf4d6589cf29de4b8ffd2")
        val context =
            HpkeContext.createRecipientContext(
                enc,
                HpkeKemPrivateKey(TinkBytes.copyFrom(privateKey), TinkBytes.copyFrom(publicKey)),
                HpkePrimitiveFactory.createKem(HpkeParameters.KemId.DHKEM_P256_HKDF_SHA256),
                HpkePrimitiveFactory.createKdf(HpkeParameters.KdfId.HKDF_SHA256),
                HpkePrimitiveFactory.createAead(HpkeParameters.AeadId.AES_128_GCM),
                hex("4f6465206f6e2061204772656369616e2055726e"),
            )
        val messages =
            listOf(
                "436f756e742d30" to
                    "5ad590bb8baa577f8619db35a36311226a896e7342a6d836d8b7bcd2f20b6c7f9076ac232e3ab2523f39513434",
                "436f756e742d31" to
                    "fa6f037b47fc21826b610172ca9637e82d6e5801eb31cbd3748271affd4ecb06646e0329cbdf3c3cd655b28e82",
                "436f756e742d32" to
                    "895cabfac50ce6c6eb02ffe6c048bf53b7f7be9a91fc559402cbc5b8dcaeb52b2ccc93e466c28fb55fed7a7fec",
            )
        for ((aad, ciphertext) in messages) {
            val opened = context.open(hex(ciphertext), hex(aad))
            assertEquals("Beauty is truth, truth beauty", opened.decodeToString())
        }
    }

    @Test
    fun aReportSealedByAnotherImplementationOpens() {
        val opened = ReportHpke.open(serverKey, serverPrivate, vector("report_sealed"))
        assertEquals("synthetic report", assertNotNull(opened).decodeToString())
    }

    @Test
    fun reportsRoundTripAndRejectChanges() {
        val report = "synthetic report".encodeToByteArray()
        val sealed = assertNotNull(ReportHpke.seal(serverKey, report))
        assertEquals(65 + report.size + 16, sealed.size)
        assertFalse(sealed.contentEquals(ReportHpke.seal(serverKey, report)))
        assertContentEquals(report, ReportHpke.open(serverKey, serverPrivate, sealed))
        for (at in listOf(0, 1, 64, 65, sealed.size - 1)) {
            val damaged = sealed.copyOf().also { it[at] = (it[at].toInt() xor 1).toByte() }
            assertNull(ReportHpke.open(serverKey, serverPrivate, damaged), "byte $at")
        }
        assertNull(ReportHpke.open(serverKey, serverPrivate, sealed.copyOf(40)))
        assertNull(ReportHpke.seal(Bytes.zeros(65), report))
    }

    @Test
    fun aeadBindsTheDataAndTheKey() {
        val aead = TinkAead.of(ByteArray(32) { 1 })
        val aad = "database".encodeToByteArray()
        val secret = "synthetic secret".encodeToByteArray()
        val sealed = assertNotNull(aead.seal(secret, aad))
        assertEquals(12 + secret.size + 16, sealed.size)
        assertFalse(sealed.contentEquals(aead.seal(secret, aad)))
        assertContentEquals(secret, aead.open(sealed, aad))
        assertNull(aead.open(sealed, "ledger".encodeToByteArray()))
        assertNull(TinkAead.of(ByteArray(32) { 2 }).open(sealed, aad))
        assertNull(aead.open(sealed.copyOf(sealed.size - 1), aad))
        assertFailsWith<IllegalArgumentException> { TinkAead.of(ByteArray(16)) }
    }

    /** RFC 5869 appendix A.1. */
    @Test
    fun hkdfMatchesTheRfc() {
        val output =
            hkdfSha256(
                ByteArray(22) { 0x0b },
                hex("000102030405060708090a0b0c"),
                hex("f0f1f2f3f4f5f6f7f8f9"),
                42,
            )
        val expected = "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865"
        assertContentEquals(hex(expected), output)
    }
}
