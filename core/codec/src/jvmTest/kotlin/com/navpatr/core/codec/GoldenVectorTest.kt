package com.navpatr.core.codec

import com.navpatr.core.common.Bytes
import com.navpatr.core.common.GeohashPacking
import com.navpatr.core.common.Lgd
import com.navpatr.core.common.LgdLevel
import com.navpatr.core.common.Sha256
import com.navpatr.core.model.BoundingBox
import com.navpatr.core.model.DeviceCert
import com.navpatr.core.model.Envelope
import com.navpatr.core.model.EnvelopeType
import com.navpatr.core.model.Extension
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val sha256 = Sha256 { MessageDigest.getInstance("SHA-256").digest(it) }

// Synthetic frame around (0, 0), Build Spec §15.3.
private val testBox = BoundingBox(-0.01, 0.01, -0.01, 0.01)

internal fun vector(name: String): ByteArray {
    val stream = assertNotNull(GoldenVectorTest::class.java.getResourceAsStream("/vectors/$name.hex"), name)
    val hex = stream.bufferedReader().use { it.readText().trim() }
    return assertNotNull(Bytes.fromHex(hex), name).toByteArray()
}

private fun Long.asHex() = toString(16).padStart(8, '0')

class GoldenVectorTest {
    @Test
    fun postEnvelopeMatchesByteForByte() {
        val bytes = vector("envelope_post")
        val envelope = assertNotNull(EnvelopeCodec.decode(bytes))
        assertEquals(EnvelopeType.Post, envelope.type)
        assertEquals(1, envelope.hopCount)
        assertEquals("golden post", envelope.payload.toByteArray().decodeToString())
        assertNull(envelope.extensions)
        assertContentEquals(bytes, EnvelopeCodec.encode(envelope))
        assertContentEquals(vector("envelope_post_signed_bytes"), EnvelopeCodec.signedBytes(envelope))
        assertContentEquals(vector("envelope_post_message_id"), EnvelopeCodec.messageId(envelope, sha256).toByteArray())
    }

    @Test
    fun messageIdIgnoresHopCountAndSignature() {
        val envelope = assertNotNull(EnvelopeCodec.decode(vector("envelope_post")))
        val relayed = envelope.copy(hopCount = 9, signature = Bytes.zeros(Envelope.SIGNATURE_BYTES))
        assertEquals(EnvelopeCodec.messageId(envelope, sha256), EnvelopeCodec.messageId(relayed, sha256))
    }

    @Test
    fun sosCarriesItsOwnKey() {
        val bytes = vector("envelope_sos")
        val envelope = assertNotNull(EnvelopeCodec.decode(bytes))
        assertContentEquals(bytes, EnvelopeCodec.encode(envelope))
        val key = assertNotNull(ExtensionCodec.senderKey(envelope, sha256))
        assertEquals(33, key.size)
        // 45 header + 64 signature + 38 for the key, plus the payload (§5.1).
        assertEquals(147 + envelope.payload.size, bytes.size)
    }

    @Test
    fun senderKeyIsRefusedWhenMissingDuplicatedOrNotTheSenders() {
        val sos = assertNotNull(EnvelopeCodec.decode(vector("envelope_sos")))
        val key = sos.extensions.orEmpty().single()
        assertNull(ExtensionCodec.senderKey(sos.copy(extensions = null), sha256))
        assertNull(ExtensionCodec.senderKey(sos.copy(extensions = listOf(key, key)), sha256))
        assertNull(ExtensionCodec.senderKey(sos.copy(senderDeviceId = Bytes.zeros(8)), sha256))
        val uncompressed = Extension(Extension.SENDER_KEY, Bytes.zeros(33))
        assertNull(ExtensionCodec.senderKey(sos.copy(extensions = listOf(uncompressed)), sha256))
    }

    @Test
    fun beaconLiteMatchesWithAndWithoutPosition() {
        val withFix = vector("beacon_lite_fix")
        val decoded = assertNotNull(BeaconCodec.decodeLite(withFix, testBox))
        assertContentEquals(withFix, BeaconCodec.encodeLite(decoded, testBox))
        assertTrue(kotlin.math.abs(assertNotNull(decoded.position).latitude) < 0.000_001)

        val without = vector("beacon_lite_no_fix")
        val silent = assertNotNull(BeaconCodec.decodeLite(without, testBox))
        assertNull(silent.position)
        assertContentEquals(without, BeaconCodec.encodeLite(silent, testBox))
    }

    @Test
    fun fullBeaconMatchesIncludingNegativeValues() {
        val bytes = vector("beacon_full")
        val beacon = assertNotNull(BeaconCodec.decode(bytes))
        assertTrue(beacon.pole)
        assertEquals(-59, beacon.txPowerDbm)
        assertTrue(assertNotNull(beacon.position).latitude < 0)
        assertContentEquals(bytes, BeaconCodec.encode(beacon))
    }

    @Test
    fun certificateMatches() {
        val bytes = vector("cert_v2")
        val cert = assertNotNull(CertCodec.decode(bytes))
        assertEquals(DeviceCert.BYTES, bytes.size)
        assertTrue(cert.isAdult && cert.isSocial18)
        assertContentEquals(bytes, CertCodec.encode(cert))
        assertContentEquals(bytes.copyOf(DeviceCert.BYTES - 64), CertCodec.signedBytes(cert))
    }

    @Test
    fun areasMatch() {
        for ((name, text) in listOf("geohash_4" to "s000", "geohash_6" to "s00twy")) {
            val packed = assertNotNull(GeohashPacking.pack(text))
            assertEquals(Bytes.of(vector(name)).toHex(), packed.asHex())
            assertEquals(text, GeohashPacking.unpack(packed))
        }
        val ward = Lgd(LgdLevel.Ward, 90_000_001)
        assertEquals(Bytes.of(vector("lgd_ward")).toHex(), ward.pack().asHex())
        assertEquals(ward, Lgd.unpack(ward.pack()))
    }

    @Test
    fun chunkHeaderMatches() {
        val id = assertNotNull(Bytes.fromHex("aabbccdd"))
        val chunks = assertNotNull(Chunker.split("0123456789".encodeToByteArray(), id, 8))
        assertEquals(3, chunks.size)
        assertContentEquals(vector("chunk_first"), chunks.first())
    }
}
