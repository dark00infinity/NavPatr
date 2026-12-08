package com.navpatr.core.codec

import com.navpatr.core.common.Bytes
import com.navpatr.core.common.GeohashPacking
import com.navpatr.core.common.Lgd
import com.navpatr.core.model.AreaKind
import com.navpatr.core.model.BoundingBox
import com.navpatr.core.model.Envelope
import com.navpatr.core.model.EnvelopeFlags
import com.navpatr.core.model.Extension
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Seeded random inputs, so any failure repeats exactly. */
class PropertyTest {
    private val box = BoundingBox(-0.01, 0.01, -0.01, 0.01)

    private fun Random.blob(size: Int) = Bytes.of(nextBytes(size))

    private fun Random.u32() = nextLong(0, 0x1_0000_0000L)

    private fun Random.envelope(): Envelope {
        val extensions =
            if (nextBoolean()) {
                List(nextInt(0, 4)) { Extension(nextInt(0x20, 0x100), blob(nextInt(0, 40))) }
            } else {
                null
            }
        val flags = nextInt(0, 0x100) and EnvelopeFlags.HAS_EXTENSIONS.inv()
        return Envelope(
            typeCode = nextInt(0, 0x100),
            flags = if (extensions == null) flags else flags or EnvelopeFlags.HAS_EXTENSIONS,
            hopLimit = nextInt(0, 0x100),
            hopCount = nextInt(0, 0x100),
            senderDeviceId = blob(8),
            ledgerSeq = u32(),
            timestamp = u32(),
            monoCounter = u32(),
            areaKind = AreaKind.entries.random(this),
            area = u32(),
            groupId = blob(8),
            epochId = u32(),
            payload = blob(nextInt(0, Envelope.MAX_BLE_PAYLOAD + 1)),
            extensions = extensions,
            signature = blob(Envelope.SIGNATURE_BYTES),
        )
    }

    @Test
    fun envelopesRoundTrip() {
        val random = Random(1)
        repeat(2_000) {
            val envelope = random.envelope()
            assertEquals(envelope, EnvelopeCodec.decode(EnvelopeCodec.encode(envelope)))
        }
    }

    @Test
    fun truncatedOrPaddedEnvelopesAreRefused() {
        val random = Random(2)
        repeat(50) {
            val bytes = EnvelopeCodec.encode(random.envelope())
            for (length in 0 until bytes.size) assertNull(EnvelopeCodec.decode(bytes.copyOf(length)))
            assertNull(EnvelopeCodec.decode(bytes.copyOf(bytes.size + 1)))
        }
    }

    @Test
    fun oversizePayloadIsRefusedOverBluetoothOnly() {
        val big = Random(3).envelope().copy(payload = Bytes.zeros(Envelope.MAX_BLE_PAYLOAD + 1))
        val bytes = EnvelopeCodec.encode(big)
        assertNull(EnvelopeCodec.decode(bytes))
        assertNotNull(EnvelopeCodec.decode(bytes, Envelope.MAX_PAYLOAD))
    }

    @Test
    fun randomAndDamagedInputNeverThrows() {
        val random = Random(4)
        val reassembler = Reassembler()
        repeat(20_000) { round ->
            val noise = random.nextBytes(random.nextInt(0, 700))
            val damaged = EnvelopeCodec.encode(random.envelope())
            repeat(random.nextInt(1, 8)) { damaged[random.nextInt(damaged.size)] = random.nextInt().toByte() }
            for (input in listOf(noise, damaged)) {
                EnvelopeCodec.decode(input)?.let { assertContentEquals(input, EnvelopeCodec.encode(it)) }
                BeaconCodec.decodeLite(input, box)
                BeaconCodec.decode(input)
                CertCodec.decode(input)
                reassembler.accept(input, round.toLong())
                assertTrue(reassembler.bufferedBytes <= 16 * 1024)
            }
            BeaconCodec.decodeLite(random.nextBytes(BeaconCodec.LITE_BYTES), box)
            BeaconCodec.decode(random.nextBytes(BeaconCodec.FULL_BYTES))
            val word = random.u32()
            GeohashPacking.unpack(word)?.let { assertEquals(word, GeohashPacking.pack(it)) }
            Lgd.unpack(word)?.let { assertEquals(word, it.pack()) }
        }
    }

    @Test
    fun chunksReassembleInAnyOrderWithRepeats() {
        val random = Random(5)
        repeat(500) {
            val message = random.nextBytes(random.nextInt(1, 3_000))
            val chunks = assertNotNull(Chunker.split(message, random.blob(16), random.nextInt(20, 517)))
            val reassembler = Reassembler()
            var out: ByteArray? = null
            val order = chunks.shuffled(random)
            for (chunk in order.dropLast(1)) {
                assertNull(reassembler.accept(chunk, 0))
                assertNull(reassembler.accept(chunk, 0))
            }
            out = reassembler.accept(order.last(), 0)
            assertContentEquals(message, assertNotNull(out))
            assertEquals(0, reassembler.bufferedBytes)
        }
    }

    @Test
    fun unfinishedMessagesExpireAndMemoryStaysCapped() {
        val id = Random(6).blob(16)
        val chunks = assertNotNull(Chunker.split(ByteArray(100) { 1 }, id, 54))
        val slow = Reassembler()
        assertNull(slow.accept(chunks[0], 0))
        assertNull(slow.accept(chunks[1], 10_000))
        val small = Reassembler(maxBytes = 64)
        assertNull(small.accept(chunks[0], 0))
        assertNull(small.accept(chunks[1], 0))
        assertTrue(small.bufferedBytes <= 64)
    }

    @Test
    fun badAreasAreRefused() {
        assertNull(GeohashPacking.pack("abc"))
        assertNull(GeohashPacking.pack("s00a"))
        assertNull(GeohashPacking.unpack(3))
        assertNull(Lgd.unpack(0))
        assertNull(Lgd.unpack(6L shl 28 or 1))
    }
}
