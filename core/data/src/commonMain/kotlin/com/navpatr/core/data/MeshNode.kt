// One class owns the node's state so that every change goes through the same refresh and save.
@file:Suppress("TooManyFunctions", "ReturnCount", "ComplexCondition")

package com.navpatr.core.data

import com.navpatr.core.codec.EnvelopeCodec
import com.navpatr.core.codec.ExtensionCodec
import com.navpatr.core.codec.PayloadCodec
import com.navpatr.core.common.Bytes
import com.navpatr.core.common.GeohashPacking
import com.navpatr.core.common.Sha256
import com.navpatr.core.crypto.EnvelopeSecurity
import com.navpatr.core.crypto.SignatureVerifier
import com.navpatr.core.crypto.Signer
import com.navpatr.core.model.AreaKind
import com.navpatr.core.model.Draft
import com.navpatr.core.model.Drop
import com.navpatr.core.model.DropKind
import com.navpatr.core.model.DropRepository
import com.navpatr.core.model.DropRules
import com.navpatr.core.model.Envelope
import com.navpatr.core.model.Extension
import com.navpatr.core.model.KeepPayload
import com.navpatr.core.model.Moderation
import com.navpatr.core.model.Patr
import com.navpatr.core.model.PatrMarkPayload
import com.navpatr.core.model.PatrPayload
import com.navpatr.core.model.PatrRepository
import com.navpatr.core.model.PatrRules
import com.navpatr.core.model.PatrSealPayload
import com.navpatr.core.model.Payload
import com.navpatr.core.model.PlanRosterPayload
import com.navpatr.core.model.PlanRsvpPayload
import com.navpatr.core.model.PollPayload
import com.navpatr.core.model.PostPayload
import com.navpatr.core.model.Reaction
import com.navpatr.core.model.ReactionPayload
import com.navpatr.core.model.Report
import com.navpatr.core.model.ReportReason
import com.navpatr.core.model.Stamp
import com.navpatr.core.model.TextRules
import com.navpatr.core.model.VotePayload
import com.navpatr.core.protocol.Held
import com.navpatr.core.protocol.Relay
import com.navpatr.core.protocol.RelayRules
import com.navpatr.core.protocol.Verdict
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val MS = 1_000L

/**
 * A phone on the mesh without a server: it signs what its user does, takes in what neighbours send,
 * and shows the result. Not thread safe; call it from one thread.
 *
 * There are no certificates yet, so each message carries its sender's key and no sender is verified.
 * That is for test builds only (ADR 0009).
 */
class MeshNode(
    private val signer: Signer,
    sha256: Sha256,
    verifier: SignatureVerifier,
    private val store: SnapshotStore,
    private val nowMs: () -> Long,
) {
    private val security = EnvelopeSecurity(sha256, verifier)
    private val self: Bytes = security.deviceId(signer.publicKey)
    private val relay =
        Relay(self, security, sha256, { ExtensionCodec.senderKey(it, sha256) }, { nowMs() / MS })

    private var counter = 0L
    private val hidden = mutableSetOf<String>()
    private val blocked = mutableSetOf<String>()
    private val reportList = MutableStateFlow(emptyList<Report>())
    private val dropList = MutableStateFlow(emptyList<Drop>())
    private val patrList = MutableStateFlow(emptyList<Patr>())

    /** The name this phone goes by. */
    val tag: String = tagOf(self)

    init {
        load()
        refresh(save = false)
    }

    // What a transport needs.

    fun inventory(): ByteArray = relay.inventory()

    /** Messages to send to a peer that holds [peerInventory]. */
    fun offer(peerInventory: ByteArray): List<ByteArray> {
        val skip = blocked.mapNotNull { Bytes.fromHex(it) }.toSet()
        return relay.offer(peerInventory, skip)
    }

    /** @return true when the message was new and passed every check */
    fun receive(data: ByteArray): Boolean {
        val accepted = relay.accept(data) == Verdict.Accepted
        if (accepted) {
            answer()
            refresh()
        }
        return accepted
    }

    /** Drops what has expired. Call now and then. */
    fun tidy() = refresh()

    val drops: DropRepository =
        object : DropRepository {
            override val drops: StateFlow<List<Drop>> = dropList.asStateFlow()
            override val canPost = true

            override fun post(
                draft: Draft,
                author: String?,
            ): Boolean = draft.isComplete && publishDraft(draft)

            override fun react(
                id: String,
                reaction: Reaction,
            ) {
                val drop = drop(id) ?: return
                val kind = if (drop.myReaction == reaction) 0 else reaction.ordinal + 1
                act { ReactionPayload(it, kind) }.on(id)
            }

            override fun vote(
                id: String,
                option: Int,
            ) {
                if (drop(id)?.poll?.myVote == null) act { VotePayload(it, option) }.on(id)
            }

            override fun toggleJoin(id: String) {
                val drop = drop(id) ?: return
                val plan = drop.plan ?: return
                val leaving = plan.joinedByMe || plan.requested
                if (!drop.mine && (leaving || !plan.isFull)) act { PlanRsvpPayload(it, !leaving) }.on(id)
            }

            /** A Keep cannot be taken back (§5.17). */
            override fun toggleKeep(id: String) {
                val drop = drop(id) ?: return
                if (!drop.mine && !drop.keptByMe) act { KeepPayload(it) }.on(id)
            }

            /** There is no message for this yet, so the app does not offer it. */
            override fun offerHelp(id: String) = Unit

            override fun hide(id: String) = hideItem(id)
        }

    val patrs: PatrRepository =
        object : PatrRepository {
            override val patrs: StateFlow<List<Patr>> = patrList.asStateFlow()

            override fun start(title: String): String? {
                val name = TextRules.limitLine(title.trim(), PatrRules.MAX_TITLE, PatrRules.MAX_TITLE_BYTES)
                if (name.isEmpty()) return null
                val expires = seconds() + DropRules.MAX_LIFE_MS / MS
                return publish(PatrPayload(name, expires, GEOHASH))?.toHex()
            }

            override fun sign(
                id: String,
                stamp: Stamp,
                line: String,
                author: String?,
            ) {
                val clean = TextRules.limitLine(line.trim(), PatrRules.MAX_LINE, PatrRules.MAX_LINE_BYTES)
                val patr = patrList.value.firstOrNull { it.id == id }
                if (patr == null || patr.unlocked || patr.signedByMe || clean.isEmpty()) return
                act { PatrMarkPayload(it, stamp.ordinal + 1, clean) }.on(id)
            }

            /** Marks arrive through [receive]. */
            override fun receive(
                id: String,
                mark: com.navpatr.core.model.Mark,
            ) = Unit

            override fun hide(id: String) = hideItem(id)
        }

    val moderation: Moderation =
        object : Moderation {
            override val reports: StateFlow<List<Report>> = reportList.asStateFlow()

            override fun report(
                itemId: String,
                reason: ReportReason,
            ) {
                val message = message(itemId) ?: return
                val report =
                    Report(itemId, message.sender.toHex(), message.type.name, textOf(message), reason, nowMs())
                reportList.value = reportList.value + report
                hideItem(itemId)
            }

            override fun block(itemId: String) {
                val message = message(itemId) ?: return
                if (message.sender != self) {
                    blocked += message.sender.toHex()
                    refresh()
                }
            }

            override val blockedCount: Int get() = blocked.size

            override fun unblockAll() {
                blocked.clear()
                refresh()
            }
        }

    private fun drop(id: String) = dropList.value.firstOrNull { it.id == id }

    private fun message(id: String): Held? = Bytes.fromHex(id)?.let { relay[it] }

    private fun textOf(message: Held): String = when (val payload = message.payload) {
        is PostPayload -> payload.text.orEmpty()
        is PollPayload -> (listOf(payload.question) + payload.options).joinToString(" / ")
        is PatrPayload -> payload.title
        is PatrMarkPayload -> payload.line
        else -> ""
    }

    private fun hideItem(id: String) {
        hidden += id
        refresh()
    }

    private fun seconds() = nowMs() / MS

    private fun publishDraft(draft: Draft): Boolean {
        val text = DropRules.limitText(draft.text.trim(), DropRules.maxTextBytes(draft.kind))
        val expires = seconds() + DropRules.baseMs(draft.kind) / MS
        val payload: Payload =
            when (draft.kind) {
                DropKind.Poll -> {
                    val options =
                        draft.options.map {
                            TextRules.limitLine(it.trim(), DropRules.MAX_OPTION, DropRules.MAX_OPTION_BYTES)
                        }
                    // A question may have line breaks; the choices may not.
                    PollPayload(text, options, expires, GEOHASH)
                }

                DropKind.Plan -> {
                    val spots = draft.spots.coerceIn(DropRules.MIN_SPOTS, DropRules.MAX_SPOTS)
                    PostPayload(PostPayload.PLAN, text, expiresAt = expires, geohash = GEOHASH, spots = spots)
                }

                DropKind.Help -> PostPayload(PostPayload.HELP, text, expiresAt = expires, geohash = GEOHASH)

                DropKind.Lost -> PostPayload(PostPayload.LOST, text, expiresAt = expires, geohash = GEOHASH)

                DropKind.Chat -> PostPayload(PostPayload.CHAT, text, expiresAt = expires, geohash = GEOHASH)

                // Civic reports have no agreed format yet.
                DropKind.Fix -> return false
            }
        return publish(payload) != null
    }

    private fun interface Action {
        fun on(id: String)
    }

    /** Publishes a message about another one. */
    private fun act(payload: (Bytes) -> Payload) = Action { id ->
        Bytes.fromHex(id)?.takeIf { relay[it] != null }?.let { publish(payload(it)) }
    }

    /** Signs, stores and shows one message of mine. @return its ID, or null when it was refused */
    private fun publish(payload: Payload): Bytes? {
        val id = emit(payload) ?: return null
        answer()
        refresh()
        return id
    }

    private fun emit(payload: Payload): Bytes? {
        if (!payload.isValid) return null
        val type = PayloadCodec.typeOf(payload)
        val unsigned =
            Envelope(
                typeCode = type.code,
                flags = 0,
                hopLimit = RelayRules.hopLimit(type),
                hopCount = 0,
                senderDeviceId = self,
                ledgerSeq = 0,
                timestamp = seconds(),
                monoCounter = counter + 1,
                areaKind = AreaKind.Geohash,
                area = checkNotNull(GeohashPacking.pack(GEOHASH.dropLast(1))),
                groupId = Bytes.zeros(Envelope.GROUP_ID_BYTES),
                epochId = 0,
                payload = Bytes.of(PayloadCodec.encode(payload)),
                extensions = listOf(Extension(Extension.SENDER_KEY, signer.publicKey)),
                signature = Bytes.zeros(Envelope.SIGNATURE_BYTES),
            )
        val signed = security.sign(unsigned, signer) ?: return null
        if (relay.accept(EnvelopeCodec.encode(signed)) != Verdict.Accepted) return null
        counter++
        return relay.held.last().id
    }

    /** What this phone owes others without being asked: rosters for my plans, seals for my posters. */
    private fun answer() {
        val view = Projection(relay, self, hidden, blocked, seconds())
        val mine = relay.held.filter { it.sender == self && relay.expiresAt(it) > seconds() }
        for (message in mine) {
            when (val payload = message.payload) {
                is PostPayload -> if (payload.subtype == PostPayload.PLAN) updateRoster(view, message, payload)
                is PatrPayload -> seal(view, message)
                else -> Unit
            }
        }
    }

    private fun updateRoster(
        view: Projection,
        plan: Held,
        payload: PostPayload,
    ) {
        val current = view.roster(plan)
        val asking = view.requests(plan)
        val staying = current.filter { it in asking }
        val places = (payload.spots ?: 0) - 1
        val members = (staying + asking.filterNot { it in staying }).take(places.coerceAtLeast(0))
        if (members != current) emit(PlanRosterPayload(plan.id, members))
    }

    private fun seal(
        view: Projection,
        patr: Held,
    ) {
        val already = relay.held.any { it.payload is PatrSealPayload && it.target == patr.id && it.sender == self }
        val marks = view.marks(patr)
        if (!already && marks.size >= PatrRules.GOAL) {
            emit(PatrSealPayload(patr.id, marks.take(PatrRules.GOAL).map { it.id }))
        }
    }

    private fun refresh(save: Boolean = true) {
        val view = Projection(relay, self, hidden, blocked, seconds())
        relay.prune(view.pinned())
        dropList.value = view.drops()
        patrList.value = view.patrs()
        if (save) save()
    }

    private fun save() {
        val messages = relay.held.map { SavedMessage(it.receivedAt, EnvelopeCodec.encode(it.envelope)) }
        val reports =
            reportList.value.map { SavedReport(it.itemId, it.sender, it.kind, it.text, it.reason, it.atMs) }
        store.save(Snapshot(counter, messages, hidden.toSet(), blocked.toSet(), reports).encode())
    }

    private fun load() {
        val saved = store.load()?.let(Snapshot::decode) ?: return
        counter = saved.counter
        // Signatures and payloads are checked again.
        saved.messages.forEach { relay.restore(it.data, it.receivedAt) }
        hidden += saved.hidden
        blocked += saved.blocked
        reportList.value =
            saved.reports.map { Report(it.itemId, it.sender, it.kind, it.text, it.reason, it.atMs) }
    }

    private companion object {
        /** A made-up place. Real location arrives with the location work package. */
        const val GEOHASH = "s000000"
    }
}
