package com.navpatr.core.model

/** The five stamps a person can put on a poster. */
enum class Stamp { Orbit, Spark, Wave, Grid, Bloom }

/** One person's contribution to a [Patr]. */
data class Mark(
    val stamp: Stamp,
    val line: String,
    /** Null when the author appears only as a verified neighbour. */
    val author: String?,
    val mine: Boolean = false,
    /** Set where a single mark can be reported. */
    val id: String? = null,
)

/**
 * A poster made together. It stays locked until [PatrRules.GOAL] people have added a mark,
 * then every line is revealed. An unfinished one fades after a day.
 */
data class Patr(
    val id: String,
    val title: String,
    val createdAtMs: Long,
    val marks: List<Mark> = emptyList(),
    /** On the mesh only the author's seal unlocks a poster. Null where there is no seal. */
    val sealed: Boolean? = null,
) {
    val unlocked: Boolean get() = sealed ?: (marks.size >= PatrRules.GOAL)

    val missing: Int get() = (PatrRules.GOAL - marks.size).coerceAtLeast(0)

    val signedByMe: Boolean get() = marks.any { it.mine }

    /** Whether it is still being shared. A finished one then lives on only on its markers' walls. */
    fun isLive(nowMs: Long): Boolean = nowMs - createdAtMs < DropRules.MAX_LIFE_MS

    /** Other people's words are a surprise until the poster is complete. */
    fun canRead(mark: Mark): Boolean = unlocked || mark.mine

    /** Adds [mark], unless it is blank, the poster is complete or I have already signed it. */
    fun add(mark: Mark): Patr {
        val refused = unlocked || mark.line.isEmpty() || (mark.mine && signedByMe)
        return if (refused) this else copy(marks = marks + mark)
    }
}

object PatrRules {
    const val GOAL = 5
    const val MAX_TITLE = 42
    const val MAX_LINE = 24

    /** UTF-8 limits of Build Spec §5.17. */
    const val MAX_TITLE_BYTES = 126
    const val MAX_LINE_BYTES = 72
}
