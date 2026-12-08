package com.navpatr.core.model

/** Quick feelings on a drop. They never change feed order. */
enum class Reaction { Love, Laugh, Fire, Eyes }

/** "This or that": two choices, one vote per person, results shown after voting. */
data class Poll(
    val options: List<String>,
    val votes: List<Int> = List(options.size) { 0 },
    val myVote: Int? = null,
) {
    val total: Int get() = votes.sum()

    /** Whole percent of all votes, 0 while nobody has voted. */
    fun percent(option: Int): Int = if (total == 0) 0 else (votes[option] * 100 + total / 2) / total

    fun vote(option: Int): Poll = if (myVote != null || option !in options.indices) {
        this
    } else {
        copy(votes = votes.mapIndexed { index, count -> if (index == option) count + 1 else count }, myVote = option)
    }
}

/** A meet-up with limited spots. [others] are the people going besides me. */
data class Plan(
    val spots: Int,
    /** A null name is a verified neighbour who is not showing their name. */
    val others: List<String?> = emptyList(),
    val joinedByMe: Boolean = false,
    /** I asked to join and the host's phone has not listed me yet. */
    val requested: Boolean = false,
) {
    val going: Int get() = others.size + if (joinedByMe) 1 else 0

    val isFull: Boolean get() = going >= spots

    /** Joins when there is room, or leaves when already in. */
    fun toggle(): Plan = when {
        joinedByMe -> copy(joinedByMe = false)
        isFull -> this
        else -> copy(joinedByMe = true)
    }
}
