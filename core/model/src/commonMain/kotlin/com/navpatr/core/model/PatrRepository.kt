package com.navpatr.core.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Port for posters. The signed mesh format arrives in a later work package. */
interface PatrRepository {
    val patrs: StateFlow<List<Patr>>

    /** @return the new poster's id, or null when nothing was started */
    fun start(title: String): String?

    fun sign(
        id: String,
        stamp: Stamp,
        line: String,
        author: String?,
    )

    /** A mark made by someone else has arrived. */
    fun receive(
        id: String,
        mark: Mark,
    )

    fun hide(id: String)
}

/** Holds posters in memory. Nothing is saved and nothing leaves the phone. */
class InMemoryPatrRepository(
    seed: List<Patr>,
    private val canPost: Boolean,
    private val now: () -> Long,
) : PatrRepository {
    private val state = MutableStateFlow(seed)
    override val patrs: StateFlow<List<Patr>> = state.asStateFlow()
    private var sequence = 0

    override fun start(title: String): String? {
        val name = TextRules.limitLine(title.trim(), PatrRules.MAX_TITLE, PatrRules.MAX_TITLE_BYTES)
        if (!canPost || name.isEmpty()) return null
        sequence += 1
        val patr = Patr("patr-$sequence", name, createdAtMs = now())
        state.update { listOf(patr) + it }
        return patr.id
    }

    override fun sign(
        id: String,
        stamp: Stamp,
        line: String,
        author: String?,
    ) {
        if (canPost) add(id, Mark(stamp, line, author, mine = true))
    }

    override fun receive(
        id: String,
        mark: Mark,
    ) = add(id, mark.copy(mine = false))

    override fun hide(id: String) = state.update { list -> list.filterNot { it.id == id } }

    private fun add(
        id: String,
        mark: Mark,
    ) {
        val line = TextRules.limitLine(mark.line.trim(), PatrRules.MAX_LINE, PatrRules.MAX_LINE_BYTES)
        val clean = mark.copy(line = line)
        state.update { list -> list.map { if (it.id == id) it.add(clean) else it } }
    }
}
