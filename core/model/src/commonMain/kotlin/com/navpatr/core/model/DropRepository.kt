package com.navpatr.core.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Port for drops. The database, mesh and server adapters arrive in later work packages. */
interface DropRepository {
    val drops: StateFlow<List<Drop>>

    /** False until this phone has an identity that is allowed to post. */
    val canPost: Boolean

    /** @return false when nothing was posted */
    fun post(
        draft: Draft,
        author: String?,
    ): Boolean

    fun react(
        id: String,
        reaction: Reaction,
    )

    fun vote(
        id: String,
        option: Int,
    )

    /** Joins or leaves someone else's plan. */
    fun toggleJoin(id: String)

    fun toggleKeep(id: String)

    fun offerHelp(id: String)

    fun hide(id: String)
}

/** Holds drops in memory. Nothing is saved and nothing leaves the phone. */
class InMemoryDropRepository(
    seed: List<Drop>,
    override val canPost: Boolean,
    private val now: () -> Long,
) : DropRepository {
    private val state = MutableStateFlow(seed)
    override val drops: StateFlow<List<Drop>> = state.asStateFlow()
    private var sequence = 0

    override fun post(
        draft: Draft,
        author: String?,
    ): Boolean {
        if (!canPost || !draft.isComplete) return false
        sequence += 1
        val options =
            draft.options.map { TextRules.limitLine(it.trim(), DropRules.MAX_OPTION, DropRules.MAX_OPTION_BYTES) }
        val spots = draft.spots.coerceIn(DropRules.MIN_SPOTS, DropRules.MAX_SPOTS)
        val drop =
            Drop(
                id = "local-$sequence",
                author = author,
                text = DropRules.limitText(draft.text.trim(), DropRules.maxTextBytes(draft.kind)),
                kind = draft.kind,
                createdAtMs = now(),
                mine = true,
                poll = Poll(options).takeIf { draft.kind == DropKind.Poll },
                // The host takes the first spot.
                plan = Plan(spots, joinedByMe = true).takeIf { draft.kind == DropKind.Plan },
            )
        state.update { listOf(drop) + it }
        return true
    }

    override fun react(
        id: String,
        reaction: Reaction,
    ) = change(id) { it.react(reaction) }

    override fun vote(
        id: String,
        option: Int,
    ) = change(id) { it.copy(poll = it.poll?.vote(option)) }

    override fun toggleJoin(id: String) = change(id) { if (it.mine) it else it.copy(plan = it.plan?.toggle()) }

    override fun toggleKeep(id: String) = change(id) {
        if (it.mine) {
            it
        } else {
            it.copy(keptByMe = !it.keptByMe, keeps = it.keeps + if (it.keptByMe) -1 else 1)
        }
    }

    override fun offerHelp(id: String) = change(id) { if (it.kind == DropKind.Help && !it.mine) it.copy(helpOffered = true) else it }

    override fun hide(id: String) = state.update { list -> list.filterNot { it.id == id } }

    private fun change(
        id: String,
        edit: (Drop) -> Drop,
    ) = state.update { list -> list.map { if (it.id == id) edit(it) else it } }
}
