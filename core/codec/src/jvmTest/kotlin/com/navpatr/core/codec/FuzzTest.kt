package com.navpatr.core.codec

import com.navpatr.core.common.GeohashPacking
import com.navpatr.core.common.Lgd
import com.navpatr.core.common.Sha256
import com.navpatr.core.model.BoundingBox
import java.security.MessageDigest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Random and damaged input into every decoder. It runs for a few seconds in a normal build.
 * Set NAVPATR_FUZZ_SECONDS (WP1 asks for 600) for a long run and NAVPATR_FUZZ_SEED to repeat one.
 * This is random testing, not coverage-guided fuzzing.
 */
class FuzzTest {
    private val box = BoundingBox(-0.01, 0.01, -0.01, 0.01)
    private val sha256 = Sha256 { MessageDigest.getInstance("SHA-256").digest(it) }

    private val corpus: List<ByteArray> by lazy {
        val names =
            listOf(
                "envelope_post", "envelope_sos", "beacon_lite_fix", "beacon_full", "cert_v2", "chunk_first",
                "payload_sos", "payload_post", "payload_post_plan_max", "payload_reaction", "payload_poll",
                "payload_poll_max", "payload_vote", "payload_keep", "payload_plan_rsvp", "payload_plan_roster_max",
                "payload_patr", "payload_patr_max", "payload_patr_mark", "payload_patr_mark_max", "payload_patr_seal",
            )
        names.map { vector(it) }
    }

    /** Flips, inserts, deletes, truncates and splices a valid message. */
    private fun Random.mutate(source: ByteArray): ByteArray {
        var out = source.copyOf()
        repeat(nextInt(1, 6)) {
            val at = if (out.isEmpty()) 0 else nextInt(out.size)
            out =
                when (nextInt(6)) {
                    0 -> out.also { if (it.isNotEmpty()) it[at] = nextInt().toByte() }
                    1 -> out.also { if (it.isNotEmpty()) it[at] = (it[at].toInt() xor (1 shl nextInt(8))).toByte() }
                    2 -> out.copyOf(at)
                    3 -> out.copyOfRange(0, at) + nextBytes(nextInt(1, 12)) + out.copyOfRange(at, out.size)
                    4 -> if (out.isEmpty()) out else out.copyOfRange(0, at) + out.copyOfRange(at + 1, out.size)
                    else -> out.copyOfRange(0, at) + corpus.random(this).let { it.copyOfRange(nextInt(it.size), it.size) }
                }
        }
        return out
    }

    private fun attack(
        input: ByteArray,
        reassembler: Reassembler,
        clock: Long,
    ) {
        EnvelopeCodec.decode(input)?.let {
            check(EnvelopeCodec.encode(it).contentEquals(input)) { "envelope changed on re-encode" }
            ExtensionCodec.senderKey(it, sha256)
        }
        EnvelopeCodec.decode(input, 65_535)
        BeaconCodec.decodeLite(input, box)
        BeaconCodec.decode(input)
        CertCodec.decode(input)
        reassembler.accept(input, clock)
        check(reassembler.bufferedBytes <= 16 * 1024) { "reassembly cap broken" }
        for (type in PayloadCodec.supportedTypes) {
            val payload = PayloadCodec.decode(type, input) ?: continue
            // Whatever is accepted must be something we could have sent ourselves.
            check(PayloadCodec.decode(type, PayloadCodec.encode(payload)) == payload) { "payload changed: $type" }
        }
    }

    @Test
    fun decodersSurviveHostileInput() {
        val seconds = System.getenv("NAVPATR_FUZZ_SECONDS")?.toLongOrNull() ?: 3
        val seed = System.getenv("NAVPATR_FUZZ_SEED")?.toLongOrNull() ?: 7
        val random = Random(seed)
        val reassembler = Reassembler()
        val end = System.nanoTime() + seconds * 1_000_000_000
        var rounds = 0L
        while (System.nanoTime() < end) {
            repeat(200) {
                val input =
                    if (random.nextInt(4) == 0) random.nextBytes(random.nextInt(0, 520)) else random.mutate(corpus.random(random))
                try {
                    attack(input, reassembler, rounds)
                } catch (error: Throwable) {
                    val hex = input.joinToString("") { "%02x".format(it) }
                    throw AssertionError("seed $seed round $rounds input $hex", error)
                }
                val word = random.nextLong(0, 0x1_0000_0000L)
                GeohashPacking.unpack(word)?.let { check(GeohashPacking.pack(it) == word) }
                Lgd.unpack(word)?.let { check(it.pack() == word) }
                rounds += 1
            }
        }
        println("fuzz: $rounds inputs in $seconds s, seed $seed")
        assertTrue(rounds > 0)
    }
}
