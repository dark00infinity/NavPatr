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
private const val U32_MAX = 0xFFFF_FFFFL
private const val COUNTER_HEADROOM = 1_000_000L

/**
 * A phone on the mesh without a server: it signs what its user does, takes in what neighbours send,
 * and shows the result. Thread safe; state changes run under an internal lock.
 *
 * There are no certificates yet, so each message carries its sender's key and no sender is verified.
 * That is for test builds only (ADR 0009).
 */
class MeshNode(
    private val signer: Signer,
    private val sha256: Sha256,
    verifier: SignatureVerifier,
    private val store: SnapshotStore,
    private val autoSave: Boolean = true,
    private val nowMs: () -> Long,
) {
    private val security = EnvelopeSecurity(sha256, verifier)
    private val self: Bytes = security.deviceId(signer.publicKey)
    private val relay =
        Relay(self, security, sha256, { ExtensionCodec.senderKey(it, sha256) }, { seconds() })

    private val lock = createNodeLock()
    private var counter = 0L
    private var dirty = false
    private val encoded = HashMap<Bytes, SavedMessage>()
    private val hidden = mutableSetOf<String>()
    private val blocked = mutableSetOf<String>()
    private val reportList = MutableStateFlow(emptyList<Report>())
    private val dropList = MutableStateFlow(emptyList<Drop>())
    private val patrList = MutableStateFlow(emptyList<Patr>())

    /** Called after this phone publishes a new message of its own. */
    @kotlin.concurrent.Volatile
    var onOutboundChange: (() -> Unit)? = null

    /** The name this phone goes by. */
    val tag: String = tagOf(self)

    init {
        lock.use {
            load()
            refresh(save = false)
        }
    }

    // What a transport needs.

    fun inventory(): ByteArray = lock.use { relay.inventory() }

    /** Messages to send to a peer that holds [peerInventory]. */
    fun offer(peerInventory: ByteArray): List<ByteArray> = lock.use {
        val skip = blocked.mapNotNull { Bytes.fromHex(it) }.toSet()
        relay.offer(peerInventory, skip)
    }

    /** @return true when the message was new and passed every check */
    fun receive(data: ByteArray): Boolean = lock.use {
        val accepted = relay.accept(data) == Verdict.Accepted
        if (accepted) {
            answer()
            refresh(save = autoSave)
        }
        accepted
    }

    /** Drops what has expired. Call now and then. */
    fun tidy() = lock.use { refresh(save = autoSave) }

    /** Writes any deferred state changes to [store]. */
    fun flush() = lock.use {
        if (dirty) save()
    }

    val drops: DropRepository =
        object : DropRepository {
            override val drops: StateFlow<List<Drop>> = dropList.asStateFlow()
            override val canPost = true

            override fun post(
                draft: Draft,
                author: String?,
            ): Boolean {
                val ok = lock.use { draft.isComplete && publishDraft(draft) }
                if (ok) onOutboundChange?.invoke()
                return ok
            }

            override fun react(
                id: String,
                reaction: Reaction,
            ) {
                val sent =
                    lock.use {
                        val drop = drop(id) ?: return@use false
                        val kind = if (drop.myReaction == reaction) 0 else reaction.ordinal + 1
                        act { ReactionPayload(it, kind) }.on(id)
                    }
                if (sent) onOutboundChange?.invoke()
            }

            override fun vote(
                id: String,
                option: Int,
            ) {
                val sent =
                    lock.use {
                        drop(id)?.poll?.myVote == null && act { VotePayload(it, option) }.on(id)
                    }
                if (sent) onOutboundChange?.invoke()
            }

            override fun toggleJoin(id: String) {
                val sent =
                    lock.use {
                        val drop = drop(id) ?: return@use false
                        val plan = drop.plan ?: return@use false
                        val leaving = plan.joinedByMe || plan.requested
                        (!drop.mine && (leaving || !plan.isFull)) && act { PlanRsvpPayload(it, !leaving) }.on(id)
                    }
                if (sent) onOutboundChange?.invoke()
            }

            /** A Keep cannot be taken back (§5.17). */
            override fun toggleKeep(id: String) {
                val sent =
                    lock.use {
                        val drop = drop(id) ?: return@use false
                        (!drop.mine && !drop.keptByMe) && act { KeepPayload(it) }.on(id)
                    }
                if (sent) onOutboundChange?.invoke()
            }

            /** There is no message for this yet, so the app does not offer it. */
            override fun offerHelp(id: String) = Unit

            override fun hide(id: String) = lock.use { hideItem(id) }
        }

    val patrs: PatrRepository =
        object : PatrRepository {
            override val patrs: StateFlow<List<Patr>> = patrList.asStateFlow()

            override fun start(title: String): String? {
                val id =
                    lock.use {
                        val name = TextRules.limitLine(title.trim(), PatrRules.MAX_TITLE, PatrRules.MAX_TITLE_BYTES)
                        if (name.isEmpty()) return@use null
                        val expires = (seconds() + DropRules.MAX_LIFE_MS / MS).coerceAtMost(U32_MAX)
                        publish(PatrPayload(name, expires, GEOHASH))?.toHex()
                    }
                if (id != null) onOutboundChange?.invoke()
                return id
            }

            override fun sign(
                id: String,
                stamp: Stamp,
                line: String,
                author: String?,
            ) {
                val sent =
                    lock.use {
                        val clean = TextRules.limitLine(line.trim(), PatrRules.MAX_LINE, PatrRules.MAX_LINE_BYTES)
                        val patr = patrList.value.firstOrNull { it.id == id }
                        if (patr == null || patr.unlocked || patr.signedByMe || clean.isEmpty()) return@use false
                        act { PatrMarkPayload(it, stamp.ordinal + 1, clean) }.on(id)
                    }
                if (sent) onOutboundChange?.invoke()
            }

            /** Marks arrive through [receive]. */
            override fun receive(
                id: String,
                mark: com.navpatr.core.model.Mark,
            ) = Unit

            override fun hide(id: String) = lock.use { hideItem(id) }
        }

    val moderation: Moderation =
        object : Moderation {
            override val reports: StateFlow<List<Report>> = reportList.asStateFlow()

            override fun report(
                itemId: String,
                reason: ReportReason,
            ) = lock.use {
                val message = message(itemId) ?: return@use
                val report =
                    Report(itemId, message.sender.toHex(), message.type.name, textOf(message), reason, nowMs())
                reportList.value = reportList.value + report
                hideItem(itemId)
            }

            override fun block(itemId: String) = lock.use {
                val message = message(itemId) ?: return@use
                if (message.sender != self) {
                    blocked += message.sender.toHex()
                    refresh(save = true)
                }
            }

            override val blockedCount: Int get() = lock.use { blocked.size }

            override fun unblockAll() = lock.use {
                blocked.clear()
                refresh(save = true)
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
        refresh(save = true)
    }

    private fun seconds() = (nowMs() / MS).coerceIn(1L, U32_MAX)

    private fun publishDraft(draft: Draft): Boolean {
        val text = DropRules.limitText(draft.text.trim(), DropRules.maxTextBytes(draft.kind))
        val expires = (seconds() + DropRules.baseMs(draft.kind) / MS).coerceAtMost(U32_MAX)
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
        fun on(id: String): Boolean
    }

    /** Publishes a message about another one. */
    private fun act(payload: (Bytes) -> Payload) = Action { id ->
        Bytes.fromHex(id)?.takeIf { relay[it] != null }?.let { publish(payload(it)) } != null
    }

    /** Signs, stores and shows one message of mine. @return its ID, or null when it was refused */
    private fun publish(payload: Payload): Bytes? {
        val id = emit(payload) ?: return null
        answer()
        refresh(save = true)
        return id
    }

    private fun emit(payload: Payload): Bytes? {
        if (!payload.isValid || counter >= U32_MAX) return null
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
        val raw = EnvelopeCodec.encode(signed)
        if (relay.accept(raw) != Verdict.Accepted) return null
        counter++
        val id = EnvelopeCodec.messageId(signed, sha256)
        encoded[id] = SavedMessage(seconds(), raw)
        return id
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

    private fun refresh(save: Boolean = autoSave) {
        val view = Projection(relay, self, hidden, blocked, seconds())
        relay.prune(view.pinned())
        dropList.value = view.drops()
        patrList.value = view.patrs()
        if (save) {
            save()
        } else {
            dirty = true
        }
    }

    private fun save() {
        val heldIds = relay.held.mapTo(HashSet(relay.held.size)) { it.id }
        encoded.keys.retainAll(heldIds)
        val messages =
            relay.held.map { msg ->
                encoded.getOrPut(msg.id) { SavedMessage(msg.receivedAt, EnvelopeCodec.encode(msg.envelope)) }
            }
        val reports =
            reportList.value.map { SavedReport(it.itemId, it.sender, it.kind, it.text, it.reason, it.atMs) }
        store.save(Snapshot(counter, messages, hidden.toSet(), blocked.toSet(), reports).encode())
        dirty = false
    }

    private fun load() {
        val saved = store.load()?.let(Snapshot::decode)
        val floor = seconds().coerceIn(0L, U32_MAX - COUNTER_HEADROOM)
        if (saved == null) {
            counter = floor
            return
        }
        counter = maxOf(saved.counter, floor)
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
