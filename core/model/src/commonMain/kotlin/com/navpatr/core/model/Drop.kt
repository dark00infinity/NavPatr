package com.navpatr.core.model

enum class DropKind { Chat, Plan, Poll, Help, Lost, Fix }

/** What a person has typed, before it becomes a [Drop]. */
data class Draft(
    val text: String,
    val kind: DropKind = DropKind.Chat,
    /** The two choices of a [DropKind.Poll]. */
    val options: List<String> = emptyList(),
    /** Spots in a [DropKind.Plan], counting its host. */
    val spots: Int = DropRules.DEFAULT_SPOTS,
) {
    val isComplete: Boolean
        get() = text.isNotBlank() && (kind != DropKind.Poll || (options.size == 2 && options.all { it.isNotBlank() }))
}

/** A short-lived post pinned to an area. Neighbours keep it alive, up to [DropRules.MAX_LIFE_MS]. */
data class Drop(
    val id: String,
    /** Null when the author chose to appear only as a verified neighbour. */
    val author: String?,
    val text: String,
    val kind: DropKind,
    val createdAtMs: Long,
    val keeps: Int = 0,
    val keptByMe: Boolean = false,
    val helpOffered: Boolean = false,
    val mine: Boolean = false,
    val poll: Poll? = null,
    val plan: Plan? = null,
    val reactions: Map<Reaction, Int> = emptyMap(),
    val myReaction: Reaction? = null,
    /** The lifetime its author chose, before Keeps. Null means the default for its kind. */
    val chosenLifeMs: Long? = null,
) {
    val lifeMs: Long get() = DropRules.lifeMs(kind, keeps, chosenLifeMs)

    fun remainingMs(nowMs: Long): Long = (createdAtMs + lifeMs - nowMs).coerceIn(0L, lifeMs)

    /** 1 when new, 0 when faded. */
    fun lifeFraction(nowMs: Long): Float = remainingMs(nowMs).toFloat() / lifeMs

    fun isLive(nowMs: Long): Boolean = remainingMs(nowMs) > 0L

    /** One reaction per person. Choosing the same one again removes it. */
    fun react(reaction: Reaction): Drop {
        val counts = reactions.toMutableMap()
        myReaction?.let { counts[it] = (counts[it] ?: 1) - 1 }
        val next = reaction.takeIf { it != myReaction }
        next?.let { counts[it] = (counts[it] ?: 0) + 1 }
        return copy(reactions = counts.filterValues { it > 0 }, myReaction = next)
    }
}

object DropRules {
    const val HOUR_MS = 3_600_000L
    const val MAX_LIFE_MS = 24 * HOUR_MS

    /** Build Spec §5.4: post text is at most 280 bytes. */
    const val MAX_TEXT_BYTES = 280

    const val MAX_OPTION = 32
    const val MAX_OPTION_BYTES = 64

    /** Build Spec §5.17: a poll question leaves room for its choices. */
    const val MAX_QUESTION_BYTES = 240
    const val MIN_SPOTS = 2
    const val DEFAULT_SPOTS = 4
    const val MAX_SPOTS = 10

    // DECISION(here-keep): each Keep adds 30 minutes. Not yet in the Build Spec (see ADR 0003).
    const val KEEP_BONUS_MS = HOUR_MS / 2

    fun baseMs(kind: DropKind): Long = when (kind) {
        DropKind.Chat, DropKind.Poll -> 8 * HOUR_MS
        DropKind.Plan, DropKind.Help -> 6 * HOUR_MS
        DropKind.Lost -> 12 * HOUR_MS
        DropKind.Fix -> MAX_LIFE_MS
    }

    fun lifeMs(
        kind: DropKind,
        keeps: Int,
        chosenMs: Long? = null,
    ): Long {
        val bonus = keeps.coerceIn(0, 48) * KEEP_BONUS_MS
        return ((chosenMs ?: baseMs(kind)) + bonus).coerceAtMost(MAX_LIFE_MS)
    }

    fun maxTextBytes(kind: DropKind): Int = if (kind == DropKind.Poll) MAX_QUESTION_BYTES else MAX_TEXT_BYTES

    /** Cuts [text] to the byte limit without splitting a character. */
    fun limitText(
        text: String,
        maxBytes: Int = MAX_TEXT_BYTES,
    ): String {
        var bytes = 0
        var end = 0
        while (end < text.length) {
            val pair = text[end].isHighSurrogate() && end + 1 < text.length && text[end + 1].isLowSurrogate()
            val next = end + if (pair) 2 else 1
            val size = text.substring(end, next).encodeToByteArray().size
            if (bytes + size > maxBytes) break
            bytes += size
            end = next
        }
        return text.substring(0, end)
    }

    /** Live drops only: my own first, then help requests, then newest. Keeps never change the order. */
    fun feed(
        drops: List<Drop>,
        filter: DropKind?,
        nowMs: Long,
    ): List<Drop> = drops
        .filter { it.isLive(nowMs) && (filter == null || it.kind == filter) }
        .sortedWith(
            compareByDescending<Drop> { it.mine }
                .thenByDescending { it.kind == DropKind.Help }
                .thenByDescending { it.createdAtMs },
        )
}
