package com.navpatr.core.protocol

import com.navpatr.core.codec.EnvelopeCodec
import com.navpatr.core.codec.ExtensionCodec
import com.navpatr.core.codec.PayloadCodec
import com.navpatr.core.common.Bytes
import com.navpatr.core.common.GeohashPacking
import com.navpatr.core.crypto.EnvelopeSecurity
import com.navpatr.core.crypto.JcaVerifier
import com.navpatr.core.crypto.P256
import com.navpatr.core.crypto.Signer
import com.navpatr.core.crypto.platformSha256
import com.navpatr.core.model.AreaKind
import com.navpatr.core.model.Envelope
import com.navpatr.core.model.EnvelopeType
import com.navpatr.core.model.Extension
import com.navpatr.core.model.PostPayload
import com.navpatr.core.model.ReactionPayload
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RelayTest {
    private val security = EnvelopeSecurity(platformSha256, JcaVerifier)
    private var now = 1_800_000_000L

    private fun relayFor(signer: Signer): Relay = Relay(
        self = security.deviceId(signer.publicKey),
        security = security,
        sha256 = platformSha256,
        keyFor = { ExtensionCodec.senderKey(it, platformSha256) },
        now = { now },
    )

    private fun signedPost(
        signer: Signer,
        text: String,
        counter: Long,
        timestamp: Long = now,
    ): Envelope {
        val payload = PostPayload(PostPayload.CHAT, text, expiresAt = timestamp + RelayRules.HOUR, geohash = "s000000")
        val unsigned =
            Envelope(
                typeCode = EnvelopeType.Post.code,
                flags = 0,
                hopLimit = RelayRules.hopLimit(EnvelopeType.Post),
                hopCount = 0,
                senderDeviceId = security.deviceId(signer.publicKey),
                ledgerSeq = 0,
                timestamp = timestamp,
                monoCounter = counter,
                areaKind = AreaKind.Geohash,
                area = checkNotNull(GeohashPacking.pack("s00000")),
                groupId = Bytes.zeros(Envelope.GROUP_ID_BYTES),
                epochId = 0,
                payload = Bytes.of(PayloadCodec.encode(payload)),
                extensions = listOf(Extension(Extension.SENDER_KEY, signer.publicKey)),
                signature = Bytes.zeros(Envelope.SIGNATURE_BYTES),
            )
        return checkNotNull(security.sign(unsigned, signer))
    }

    @Test
    fun rejectsEnvelopesAtOrBeyondHopLimit() {
        val sender = P256.generateSoftwareSigner()
        val receiver = relayFor(P256.generateSoftwareSigner())
        val base = signedPost(sender, "hello", 1L)
        assertEquals(Verdict.Malformed, receiver.accept(EnvelopeCodec.encode(base.copy(hopCount = 2))))
        assertEquals(Verdict.Malformed, receiver.accept(EnvelopeCodec.encode(base.copy(hopCount = 5))))
        assertEquals(Verdict.Accepted, receiver.accept(EnvelopeCodec.encode(base.copy(hopCount = 1))))
    }

    @Test
    fun inventoryPrioritizesNewestRealIdsOverFiller() {
        val receiver = relayFor(P256.generateSoftwareSigner())
        val senders = List(60) { P256.generateSoftwareSigner() }
        val ids = mutableListOf<Bytes>()
        repeat(550) { index ->
            val signer = senders[index % senders.size]
            val env = signedPost(signer, "post $index", counter = (index + 1).toLong(), timestamp = now + index)
            assertEquals(Verdict.Accepted, receiver.accept(EnvelopeCodec.encode(env)))
            ids += EnvelopeCodec.messageId(env, platformSha256)
        }
        now += 550
        val decoded = assertNotNull(Inventory.decode(receiver.inventory(), platformSha256))
        // The newest 400 IDs must all be present in the inventory instead of being pushed out by filler.
        assertTrue(ids.takeLast(400).all(decoded::probablyHas))
    }

    @Test
    fun reactionFloodIsRateLimited() {
        val sender = P256.generateSoftwareSigner()
        val receiver = relayFor(P256.generateSoftwareSigner())
        val target = Bytes.zeros(Envelope.MESSAGE_ID_BYTES)
        repeat(30) { index ->
            val unsigned =
                Envelope(
                    typeCode = EnvelopeType.Reaction.code,
                    flags = 0,
                    hopLimit = RelayRules.hopLimit(EnvelopeType.Reaction),
                    hopCount = 0,
                    senderDeviceId = security.deviceId(sender.publicKey),
                    ledgerSeq = 0,
                    timestamp = now,
                    monoCounter = (index + 1).toLong(),
                    areaKind = AreaKind.Geohash,
                    area = checkNotNull(GeohashPacking.pack("s00000")),
                    groupId = Bytes.zeros(Envelope.GROUP_ID_BYTES),
                    epochId = 0,
                    payload = Bytes.of(PayloadCodec.encode(ReactionPayload(target, (index % 4) + 1))),
                    extensions = listOf(Extension(Extension.SENDER_KEY, sender.publicKey)),
                    signature = Bytes.zeros(Envelope.SIGNATURE_BYTES),
                )
            val signed = checkNotNull(security.sign(unsigned, sender))
            assertEquals(Verdict.Accepted, receiver.accept(EnvelopeCodec.encode(signed)))
        }
        val extra =
            Envelope(
                typeCode = EnvelopeType.Reaction.code,
                flags = 0,
                hopLimit = RelayRules.hopLimit(EnvelopeType.Reaction),
                hopCount = 0,
                senderDeviceId = security.deviceId(sender.publicKey),
                ledgerSeq = 0,
                timestamp = now,
                monoCounter = 31L,
                areaKind = AreaKind.Geohash,
                area = checkNotNull(GeohashPacking.pack("s00000")),
                groupId = Bytes.zeros(Envelope.GROUP_ID_BYTES),
                epochId = 0,
                payload = Bytes.of(PayloadCodec.encode(ReactionPayload(target, 1))),
                extensions = listOf(Extension(Extension.SENDER_KEY, sender.publicKey)),
                signature = Bytes.zeros(Envelope.SIGNATURE_BYTES),
            )
        assertEquals(Verdict.OverLimit, receiver.accept(EnvelopeCodec.encode(checkNotNull(security.sign(extra, sender)))))
    }
}
