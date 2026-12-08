package com.navpatr.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navpatr.core.model.Draft
import com.navpatr.core.model.Drop
import com.navpatr.core.model.DropKind
import com.navpatr.core.model.DropRules
import com.navpatr.core.model.Patr
import com.navpatr.core.model.Reaction
import com.navpatr.core.model.ReportReason
import com.navpatr.core.model.Stamp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

data class UiState(
    val filter: DropKind? = null,
    val feed: List<Drop> = emptyList(),
    val urgent: List<Drop> = emptyList(),
    val myDrops: List<Drop> = emptyList(),
    val postNamed: Boolean = false,
    val patrs: List<Patr> = emptyList(),
    /** Finished posters that carry my mark. */
    val wall: List<Patr> = emptyList(),
    val nowMs: Long = 0L,
)

// One entry point per thing a person can do.
@Suppress("TooManyFunctions")
class MainViewModel(
    val environment: Environment,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val filter = MutableStateFlow<DropKind?>(null)
    private val postNamed = MutableStateFlow(false)

    /** Redraws the life rings twice a minute while someone is looking. */
    private val clock =
        flow {
            while (true) {
                emit(now())
                delay(TICK_MS)
            }
        }

    val state: StateFlow<UiState> =
        combine(
            environment.drops.drops,
            environment.patrs.patrs,
            filter,
            postNamed,
            clock,
        ) { drops, patrs, selected, named, _ ->
            val time = now()
            val live = DropRules.feed(drops, null, time)
            UiState(
                filter = selected,
                feed = DropRules.feed(drops, selected, time),
                urgent = live.filter { it.kind == DropKind.Help && !it.mine && !it.helpOffered },
                myDrops = live.filter { it.mine },
                postNamed = named,
                // Finished posters I marked stay reachable from the wall after they leave the rail.
                patrs = patrs.filter { it.isLive(time) || (it.unlocked && it.signedByMe) },
                wall = patrs.filter { it.unlocked && it.signedByMe },
                nowMs = time,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), UiState(nowMs = now()))

    fun select(kind: DropKind?) {
        filter.value = kind
    }

    fun setPostNamed(named: Boolean) {
        postNamed.value = named
    }

    /** The name others will see, or null for "Verified neighbour". */
    private fun shownName(): String? = environment.userName.takeIf { postNamed.value }

    fun post(draft: Draft): Boolean {
        val posted = environment.drops.post(draft, shownName())
        if (posted) filter.value = null
        return posted
    }

    fun startPatr(title: String): String? = environment.patrs.start(title)

    fun signPatr(
        id: String,
        stamp: Stamp,
        line: String,
    ) = environment.patrs.sign(id, stamp, line, shownName())

    fun hidePatr(id: String) = environment.patrs.hide(id)

    fun react(
        id: String,
        reaction: Reaction,
    ) = environment.drops.react(id, reaction)

    fun vote(
        id: String,
        option: Int,
    ) = environment.drops.vote(id, option)

    fun toggleJoin(id: String) = environment.drops.toggleJoin(id)

    fun toggleKeep(id: String) = environment.drops.toggleKeep(id)

    fun offerHelp(id: String) = environment.drops.offerHelp(id)

    fun hide(id: String) = environment.drops.hide(id)

    fun report(
        id: String,
        reason: ReportReason,
    ) {
        environment.moderation?.report(id, reason)
    }

    fun block(id: String) {
        environment.moderation?.block(id)
    }

    private companion object {
        const val TICK_MS = 30_000L
        const val STOP_AFTER_MS = 5_000L
    }
}
