@file:Suppress("TooManyFunctions") // One small function for each counting rule.

package com.navpatr.core.data

import com.navpatr.core.common.Bytes
import com.navpatr.core.model.Drop
import com.navpatr.core.model.DropKind
import com.navpatr.core.model.Mark
import com.navpatr.core.model.Patr
import com.navpatr.core.model.PatrMarkPayload
import com.navpatr.core.model.PatrPayload
import com.navpatr.core.model.PatrRules
import com.navpatr.core.model.PatrSealPayload
import com.navpatr.core.model.Plan
import com.navpatr.core.model.PlanRosterPayload
import com.navpatr.core.model.PlanRsvpPayload
import com.navpatr.core.model.Poll
import com.navpatr.core.model.PollPayload
import com.navpatr.core.model.PostPayload
import com.navpatr.core.model.Reaction
import com.navpatr.core.model.ReactionPayload
import com.navpatr.core.model.Stamp
import com.navpatr.core.model.VotePayload
import com.navpatr.core.protocol.Held
import com.navpatr.core.protocol.Relay
import com.navpatr.core.protocol.RelayRules

private const val MS = 1_000L
private const val TAG_BYTES = 2

/** The short name a phone goes by until accounts exist. */
fun tagOf(sender: Bytes): String = "Neighbour " + sender.take(TAG_BYTES).toHex().uppercase()

/**
 * Turns the signed messages a phone holds into what a person sees, following the counting rules of
 * Build Spec §5.17. It changes nothing.
 */
internal class Projection(
    private val relay: Relay,
    private val self: Bytes,
    private val hidden: Set<String>,
    private val blocked: Set<String>,
    private val now: Long,
) {
    private val visible = relay.held.filterNot { it.sender.toHex() in blocked }
    private val about: Map<Bytes?, List<Held>> = visible.groupBy { it.target }
    private val everything: Map<Bytes?, List<Held>> = relay.held.groupBy { it.target }

    private fun shown(message: Held) = message.id.toHex() !in hidden && message.sender.toHex() !in blocked

    private fun live(message: Held) = relay.expiresAt(message) > now

    fun drops(): List<Drop> = visible.filter { shown(it) && live(it) }.mapNotNull { message ->
        when (val payload = message.payload) {
            is PostPayload -> post(message, payload)
            is PollPayload -> poll(message, payload)
            else -> null
        }
    }

    private fun base(
        message: Held,
        kind: DropKind,
        text: String,
        expiresAt: Long,
    ): Drop {
        val mine = message.sender == self
        val reactions = reactions(message)
        return Drop(
            id = message.id.toHex(),
            author = tagOf(message.sender),
            text = text,
            kind = kind,
            createdAtMs = message.envelope.timestamp * MS,
            keeps = relay.keepers(message),
            keptByMe = !mine && about[message.id].orEmpty().any { it.isKeep() && it.sender == self },
            mine = mine,
            reactions = reactions.values.groupingBy { it }.eachCount(),
            myReaction = reactions[self],
            chosenLifeMs = (expiresAt - message.envelope.timestamp).coerceAtLeast(0) * MS,
        )
    }

    private fun Held.isKeep() = type == com.navpatr.core.model.EnvelopeType.Keep

    private fun post(
        message: Held,
        payload: PostPayload,
    ): Drop {
        val kind =
            when (payload.subtype) {
                PostPayload.HELP -> DropKind.Help
                PostPayload.LOST, PostPayload.FOUND -> DropKind.Lost
                PostPayload.PLAN -> DropKind.Plan
                else -> DropKind.Chat
            }
        val drop = base(message, kind, payload.text.orEmpty(), payload.expiresAt)
        return if (kind == DropKind.Plan) drop.copy(plan = plan(message, payload.spots ?: 0)) else drop
    }

    private fun poll(
        message: Held,
        payload: PollPayload,
    ): Drop {
        val end = relay.expiresAt(message)
        // The first vote of each person counts.
        val votes =
            firstPerSender(message) { it.payload is VotePayload && it.envelope.timestamp <= end }
                .mapValues { (it.value.payload as VotePayload).option }
        val counts = List(payload.options.size) { option -> votes.values.count { it == option } }
        return base(message, DropKind.Poll, payload.question, payload.expiresAt)
            .copy(poll = Poll(payload.options, counts, votes[self]))
    }

    /** The latest reaction of each person, leaving out removed ones. */
    private fun reactions(message: Held): Map<Bytes, Reaction> = about[message.id]
        .orEmpty()
        .filter { it.payload is ReactionPayload }
        .groupBy { it.sender }
        .mapNotNull { (sender, all) ->
            val kind = (all.maxBy { it.envelope.monoCounter }.payload as ReactionPayload).kind
            Reaction.entries.getOrNull(kind - 1)?.let { sender to it }
        }.toMap()

    private fun firstPerSender(
        target: Held,
        from: Map<Bytes?, List<Held>> = about,
        wanted: (Held) -> Boolean,
    ): Map<Bytes, Held> = from[target.id]
        .orEmpty()
        .filter(wanted)
        .groupBy { it.sender }
        .mapValues { entry -> entry.value.minBy { it.envelope.monoCounter } }

    /** The host's newest roster. Nobody else's counts. */
    fun roster(plan: Held): List<Bytes> {
        val newest =
            about[plan.id]
                .orEmpty()
                .filter { it.payload is PlanRosterPayload && it.sender == plan.sender }
                .maxByOrNull { it.envelope.monoCounter }
        return (newest?.payload as? PlanRosterPayload)?.members.orEmpty()
    }

    /** Who is asking to join, in the order their requests arrived here. */
    fun requests(plan: Held): List<Bytes> = about[plan.id]
        .orEmpty()
        .filter { it.payload is PlanRsvpPayload && it.sender != plan.sender }
        .groupBy { it.sender }
        .values
        .map { all -> all.maxBy { it.envelope.monoCounter } }
        .filter { (it.payload as PlanRsvpPayload).going }
        .sortedBy { it.receivedAt }
        .map { it.sender }

    private fun plan(
        message: Held,
        spots: Int,
    ): Plan {
        val members = roster(message)
        val mine = message.sender == self
        val joined = mine || self in members
        val others = if (mine) members else listOf(message.sender) + members.filterNot { it == self }
        return Plan(
            spots = spots,
            others = others.map(::tagOf),
            joinedByMe = joined,
            requested = !joined && self in requests(message),
        )
    }

    /** Marks that count: one per person, stamped while the poster was open. Oldest first. */
    fun marks(
        patr: Held,
        from: Map<Bytes?, List<Held>> = about,
    ): List<Held> {
        val payload = patr.payload as PatrPayload
        val open = (patr.envelope.timestamp - RelayRules.CLOCK_SLACK)..payload.expiresAt
        return firstPerSender(patr, from) { it.payload is PatrMarkPayload && it.envelope.timestamp in open }
            .values
            .sortedWith(compareBy<Held> { it.envelope.timestamp }.thenBy { it.id.toHex() })
    }

    /** The five marks named by the author's first seal, or null when it is missing or does not hold. */
    fun sealedMarks(patr: Held): List<Held>? {
        val seal =
            everything[patr.id]
                .orEmpty()
                .filter { it.payload is PatrSealPayload && it.sender == patr.sender }
                .minByOrNull { it.envelope.monoCounter }
        val ids = (seal?.payload as? PatrSealPayload)?.markIds ?: return null
        val valid = marks(patr, everything).associateBy { it.id }
        val named = ids.mapNotNull { valid[it] }
        return named.takeIf { it.size == PatrRules.GOAL }
    }

    fun patrs(): List<Patr> = visible.filter { it.payload is PatrPayload && shown(it) }.mapNotNull { message ->
        val sealed = sealedMarks(message)
        val marks = (sealed ?: marks(message)).filter(::shown)
        // After it expires only a finished poster I helped make stays.
        val kept = sealed != null && marks.any { it.sender == self }
        if (!live(message) && !kept) {
            null
        } else {
            Patr(
                id = message.id.toHex(),
                title = (message.payload as PatrPayload).title,
                createdAtMs = message.envelope.timestamp * MS,
                marks = marks.map(::mark),
                sealed = sealed != null,
            )
        }
    }.sortedByDescending { it.createdAtMs }

    private fun mark(message: Held): Mark {
        val payload = message.payload as PatrMarkPayload
        val stamp = Stamp.entries[payload.shape - 1]
        val mine = message.sender == self
        return Mark(stamp, payload.line, tagOf(message.sender), mine, message.id.toHex())
    }

    /** Messages that make up finished posters on my wall, so that pruning leaves them. */
    fun pinned(): Set<Bytes> = relay.held.filter { it.payload is PatrPayload }.flatMap { patr ->
        val marks = sealedMarks(patr)
        if (marks == null || marks.none { it.sender == self }) {
            emptyList()
        } else {
            val seals = everything[patr.id].orEmpty().filter { it.payload is PatrSealPayload }
            (marks + seals + patr).map { it.id }
        }
    }.toSet()
}
