package com.navpatr.core.codec

import com.navpatr.core.common.Bytes
import com.navpatr.core.model.EnvelopeType
import com.navpatr.core.model.PatrMarkPayload
import com.navpatr.core.model.PatrSealPayload
import com.navpatr.core.model.Payload
import com.navpatr.core.model.PostPayload
import com.navpatr.core.model.ReactionPayload
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PayloadTest {
    private val vectors =
        mapOf(
            "sos" to EnvelopeType.Sos,
            "post" to EnvelopeType.Post,
            "post_plan_max" to EnvelopeType.Post,
            "reaction" to EnvelopeType.Reaction,
            "poll" to EnvelopeType.Poll,
            "poll_max" to EnvelopeType.Poll,
            "vote" to EnvelopeType.Vote,
            "keep" to EnvelopeType.Keep,
            "plan_rsvp" to EnvelopeType.PlanRsvp,
            "plan_roster_max" to EnvelopeType.PlanRoster,
            "patr" to EnvelopeType.Patr,
            "patr_max" to EnvelopeType.Patr,
            "patr_mark" to EnvelopeType.PatrMark,
            "patr_mark_max" to EnvelopeType.PatrMark,
            "patr_seal" to EnvelopeType.PatrSeal,
        )

    private fun hex(text: String) = assertNotNull(Bytes.fromHex(text)).toByteArray()

    private fun decode(name: String): Payload {
        val bytes = vector("payload_$name")
        return assertNotNull(PayloadCodec.decode(vectors.getValue(name), bytes), name)
    }

    @Test
    fun everyVectorDecodesAndEncodesToTheSameBytes() {
        for ((name, type) in vectors) {
            val payload = decode(name)
            assertEquals(type, PayloadCodec.typeOf(payload), name)
            assertContentEquals(vector("payload_$name"), PayloadCodec.encode(payload), name)
        }
        assertEquals(PayloadCodec.supportedTypes, vectors.values.toSet())
    }

    @Test
    fun fieldsLandWhereTheSpecSaysTheyDo() {
        val post = assertIs<PostPayload>(decode("post"))
        assertEquals("need a pump", post.text)
        assertEquals(PostPayload.HELP, post.subtype)
        assertEquals(false, post.showName)
        assertEquals(5, assertIs<PatrSealPayload>(decode("patr_seal")).markIds.size)
        assertEquals("The bass drop", assertIs<PatrMarkPayload>(decode("patr_mark")).line)
    }

    @Test
    fun unknownKeysAreSkipped() {
        // The reaction vector with an extra key 9.
        val bytes = vector("payload_reaction")
        val extended = byteArrayOf(0xA3.toByte()) + bytes.copyOfRange(1, bytes.size) + byteArrayOf(0x09, 0x01)
        assertEquals(decode("reaction"), PayloadCodec.decode(EnvelopeType.Reaction, extended))
    }

    @Test
    fun forbiddenCborIsRefused() {
        val id = "01".repeat(16)
        val bad =
            mapOf(
                "indefinite map" to "bf0150${id}0203ff",
                "tag" to "a20150${id}02c103",
                "float" to "a20150${id}02f93c00",
                "duplicate key" to "a30150${id}02030203",
                "text key" to "a2616150${id}0203",
                "trailing byte" to "a20150${id}020300",
                "huge integer" to "a20150${id}021b0000000100000001",
                "not a map" to "820150",
                "missing field" to "a10150$id",
                "length past the end" to "a2015bffffffffffffffff",
                "five levels deep" to "a30150${id}020309818181818101",
            )
        for ((name, text) in bad) assertNull(PayloadCodec.decode(EnvelopeType.Reaction, hex(text)), name)
        // The same shape, written correctly, is accepted.
        assertNotNull(PayloadCodec.decode(EnvelopeType.Reaction, hex("a20150${id}0203")))
    }

    @Test
    fun badUtf8IsRefused() {
        val good = vector("payload_patr_mark")
        val bad = good.copyOf().also { it[it.size - 1] = 0xFF.toByte() }
        assertNull(PayloadCodec.decode(EnvelopeType.PatrMark, bad))
    }

    @Test
    fun limitsApplyBothWays() {
        val id = Bytes.zeros(16)
        val tooMany = ReactionPayload(id, 5)
        assertFailsWith<IllegalArgumentException> { PayloadCodec.encode(tooMany) }
        val broken =
            listOf(
                PatrMarkPayload(id, 0, "x"),
                PatrMarkPayload(id, 1, "two\nlines"),
                PatrMarkPayload(id, 1, "a".repeat(25)),
                PatrSealPayload(id, List(5) { id }),
                PostPayload(PostPayload.CHAT, "x", expiresAt = 1, geohash = "s000000", spots = 4),
                PostPayload(PostPayload.PLAN, "x", expiresAt = 1, geohash = "s000000"),
                PostPayload(PostPayload.CHAT, " ", expiresAt = 1, geohash = "s000000"),
                PostPayload(PostPayload.CHAT, "x", expiresAt = 1, geohash = "s0000a0"),
            )
        for (payload in broken) assertEquals(false, payload.isValid, payload.toString())
    }

    @Test
    fun typesWithoutADefinedPayloadAreRefused() {
        assertNull(PayloadCodec.decode(EnvelopeType.Dm, vector("payload_keep")))
    }

    @Test
    fun wrongTypeForTheBytesIsRefused() {
        assertNull(PayloadCodec.decode(EnvelopeType.Vote, vector("payload_keep")))
    }
}
