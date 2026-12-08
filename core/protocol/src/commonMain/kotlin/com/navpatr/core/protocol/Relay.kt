@file:Suppress("TooManyFunctions") // The relay's checks and queries stay together.

package com.navpatr.core.protocol

import com.navpatr.core.codec.EnvelopeCodec
import com.navpatr.core.codec.PayloadCodec
import com.navpatr.core.common.Bytes
import com.navpatr.core.common.Sha256
import com.navpatr.core.crypto.EnvelopeSecurity
import com.navpatr.core.model.Envelope
import com.navpatr.core.model.EnvelopeType
import com.navpatr.core.model.KeepPayload
import com.navpatr.core.model.PatrMarkPayload
import com.navpatr.core.model.PatrPayload
import com.navpatr.core.model.PatrSealPayload
import com.navpatr.core.model.Payload
import com.navpatr.core.model.PlanRosterPayload
import com.navpatr.core.model.PlanRsvpPayload
import com.navpatr.core.model.PollPayload
import com.navpatr.core.model.PostPayload
import com.navpatr.core.model.ReactionPayload
import com.navpatr.core.model.VotePayload
import kotlin.random.Random

/** A message that passed every check. */
data class Held(
    val id: Bytes,
    val type: EnvelopeType,
    val envelope: Envelope,
    val payload: Payload,
    val receivedAt: Long,
) {
    val sender: Bytes get() = envelope.senderDeviceId

    /** The message this one is about, if any. */
    val target: Bytes?
        get() =
            when (payload) {
                is ReactionPayload -> payload.targetId
                is VotePayload -> payload.pollId
                is KeepPayload -> payload.targetId
                is PlanRsvpPayload -> payload.planId
                is PlanRosterPayload -> payload.planId
                is PatrMarkPayload -> payload.patrId
                is PatrSealPayload -> payload.patrId
                else -> null
            }
}

enum class Verdict { Accepted, Duplicate, Malformed, Unverified, OutOfDate, OverLimit }

/**
 * Decides what a phone keeps and passes on (Build Spec §5.6, §5.13, §5.14). Times are in seconds.
 * Not thread safe.
 *
 * @param keyFor the public key to check an envelope with, or null when it is unknown
 */
class Relay(
    private val self: Bytes,
    private val security: EnvelopeSecurity,
    private val sha256: Sha256,
    private val keyFor: (Envelope) -> Bytes?,
    private val now: () -> Long,
    private val capacity: Int = DEFAULT_CAPACITY,
    private val random: Random = Random.Default,
) {
    private val store = LinkedHashMap<Bytes, Held>()

    val held: Collection<Held> get() = store.values

    operator fun get(id: Bytes): Held? = store[id]

    /** Checks a message and keeps it. The signature is checked before the payload is read. */
    fun accept(data: ByteArray): Verdict = admit(data, now(), restoring = false)

    /** Takes back a message this phone had already accepted. Age and rate limits were checked then. */
    fun restore(
        data: ByteArray,
        receivedAt: Long,
    ): Verdict = admit(data, receivedAt, restoring = true)

    @Suppress("ReturnCount") // Each check leaves at once, in the order of the Build Spec.
    private fun admit(
        data: ByteArray,
        receivedAt: Long,
        restoring: Boolean,
    ): Verdict {
        val envelope = EnvelopeCodec.decode(data) ?: return Verdict.Malformed
        val type = envelope.type?.takeIf { it in RelayRules.carried } ?: return Verdict.Malformed
        if (!restoring && exceedsHopLimit(type, envelope)) return Verdict.Malformed
        val id = EnvelopeCodec.messageId(envelope, sha256)
        if (id in store) return Verdict.Duplicate
        val key = if (type.isSelfKeyed) null else keyFor(envelope)
        if (!security.verify(envelope, key)) return Verdict.Unverified
        if (!restoring && isOutOfDate(type, envelope.timestamp)) return Verdict.OutOfDate
        val payload = PayloadCodec.decode(type, envelope.payload.toByteArray()) ?: return Verdict.Malformed
        val message = Held(id, type, envelope, payload, receivedAt)
        if (!restoring && isOverLimit(message)) return Verdict.OverLimit
        store[id] = message
        evict()
        return if (id in store) Verdict.Accepted else Verdict.OverLimit
    }

    private fun exceedsHopLimit(
        type: EnvelopeType,
        envelope: Envelope,
    ): Boolean {
        val maxHops = minOf(envelope.hopLimit, RelayRules.hopLimit(type))
        return maxHops <= 0 || envelope.hopCount >= maxHops
    }

    /** SOS is never refused because of a clock. */
    private fun isOutOfDate(
        type: EnvelopeType,
        timestamp: Long,
    ): Boolean {
        val age = now() - timestamp
        val outside = age < -RelayRules.CLOCK_SLACK || age > RelayRules.DAY + RelayRules.CLOCK_SLACK
        return type != EnvelopeType.Sos && outside
    }

    private fun isOverLimit(message: Held): Boolean = RelayRules.limits(message.type).any { limit ->
        val near =
            store.values.count { other ->
                other.sender == message.sender &&
                    RelayRules.limits(other.type).any { it.group == limit.group } &&
                    kotlin.math.abs(other.envelope.timestamp - message.envelope.timestamp) < limit.seconds
            }
        near >= limit.count
    }

    /** When a message stops being shown and passed on. */
    fun expiresAt(message: Held): Long {
        if (message.type == EnvelopeType.Sos) return message.receivedAt + RelayRules.SOS_WINDOW
        val cap = message.envelope.timestamp + RelayRules.DAY
        val own =
            when (val payload = message.payload) {
                is PostPayload -> payload.expiresAt + keepers(message) * RelayRules.KEEP_BONUS
                is PollPayload -> payload.expiresAt + keepers(message) * RelayRules.KEEP_BONUS
                is PatrPayload -> payload.expiresAt
                else -> message.target?.let { store[it] }?.let(::expiresAt) ?: cap
            }
        return minOf(own, cap)
    }

    /** People who kept a post alive, not counting its author. */
    fun keepers(target: Held): Int = store.values
        .filter { it.payload is KeepPayload && it.target == target.id && it.sender != target.sender }
        .distinctBy { it.sender }
        .size

    private fun ordered(): List<Held> {
        val time = now()
        return store.values
            .filter { expiresAt(it) > time }
            .sortedWith(compareBy<Held> { RelayRules.priority(it.type) }.thenByDescending { it.envelope.timestamp })
    }

    /**
     * What this phone holds, to tell a peer. A few made-up IDs are added, a different number each time:
     * the set's size feeds its hash, so a message that looked held by mistake does not look held for
     * ever (Build Spec §5.12). Not a secret, so an ordinary random source is enough.
     */
    fun inventory(): ByteArray {
        val filler = List(random.nextInt(1, MAX_FILLER + 1)) { Bytes.of(random.nextBytes(Envelope.MESSAGE_ID_BYTES)) }
        val maxBytes = Inventory.MAX_BYTES - random.nextInt(0, MAX_JITTER_BYTES)
        return Inventory.encode(ordered().map { it.id } + filler, sha256, maxBytes)
    }

    /**
     * Messages a peer with [peerInventory] lacks, most urgent first, ready to send. Other people's
     * messages go out with one more hop and only while the hop limit allows it.
     *
     * @param skip senders this phone has blocked
     */
    fun offer(
        peerInventory: ByteArray,
        skip: Set<Bytes> = emptySet(),
    ): List<ByteArray> {
        val peer = Inventory.decode(peerInventory, sha256) ?: return emptyList()
        return ordered().filterNot { peer.probablyHas(it.id) || it.sender in skip }.mapNotNull(::outgoing)
    }

    private fun outgoing(message: Held): ByteArray? {
        val envelope = message.envelope
        if (message.sender == self) return EnvelopeCodec.encode(envelope.copy(hopCount = 0))
        val limit = minOf(envelope.hopLimit, RelayRules.hopLimit(message.type))
        val next = envelope.hopCount + 1
        return if (next < limit) EnvelopeCodec.encode(envelope.copy(hopCount = next)) else null
    }

    /** Forgets what is too old to matter, except [pinned] messages. */
    fun prune(pinned: Set<Bytes> = emptySet()) {
        val time = now()
        val dead =
            store.values.filter { message ->
                val sos = message.type == EnvelopeType.Sos
                val start = if (sos) message.receivedAt else message.envelope.timestamp
                message.id !in pinned && time - start > RelayRules.DAY + RelayRules.CLOCK_SLACK
            }
        dead.forEach { store.remove(it.id) }
    }

    /** Over capacity, the least urgent and oldest message of someone else goes first. SOS stays. */
    private fun evict() {
        while (store.size > capacity) {
            val victim =
                store.values
                    .filter { it.sender != self && it.type != EnvelopeType.Sos }
                    .maxWithOrNull(
                        compareBy<Held> { RelayRules.priority(it.type) }.thenByDescending { it.envelope.timestamp },
                    ) ?: return
            store.remove(victim.id)
        }
    }

    private companion object {
        const val DEFAULT_CAPACITY = 2_000
        const val MAX_FILLER = 32
        const val MAX_JITTER_BYTES = 8
    }
}
