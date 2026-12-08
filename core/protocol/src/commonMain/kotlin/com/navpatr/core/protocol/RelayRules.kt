@file:Suppress("MagicNumber") // The numbers are the tables of Build Spec §5.6, §5.13 and §5.14.

package com.navpatr.core.protocol

import com.navpatr.core.model.EnvelopeType

/** Per-type limits of the mesh. */
object RelayRules {
    const val MINUTE = 60L
    const val HOUR = 3_600L
    const val DAY = 86_400L
    const val CLOCK_SLACK = 10 * MINUTE
    const val SOS_WINDOW = 6 * HOUR
    const val KEEP_BONUS = 1_800L

    /** Types this version stores and passes on. */
    val carried: Set<EnvelopeType> =
        setOf(
            EnvelopeType.Sos,
            EnvelopeType.Post,
            EnvelopeType.Reaction,
            EnvelopeType.Poll,
            EnvelopeType.Vote,
            EnvelopeType.Keep,
            EnvelopeType.PlanRsvp,
            EnvelopeType.PlanRoster,
            EnvelopeType.Patr,
            EnvelopeType.PatrMark,
            EnvelopeType.PatrSeal,
        )

    fun hopLimit(type: EnvelopeType): Int = if (type == EnvelopeType.Sos) 10 else 2

    /** Smaller goes first. */
    fun priority(type: EnvelopeType): Int = when (type) {
        EnvelopeType.Sos -> 0
        EnvelopeType.Keep -> 1
        EnvelopeType.Post, EnvelopeType.Poll, EnvelopeType.Patr -> 2
        EnvelopeType.PatrMark, EnvelopeType.PatrSeal, EnvelopeType.PlanRoster -> 3
        else -> 4
    }

    /** At most [count] messages of one [group] from one sender within [seconds] of each other. */
    data class Limit(
        val group: Int,
        val count: Int,
        val seconds: Long,
    )

    fun limits(type: EnvelopeType): List<Limit> = when (type) {
        EnvelopeType.Sos -> listOf(Limit(0, 1, 30))
        EnvelopeType.Post, EnvelopeType.Poll, EnvelopeType.Patr -> listOf(Limit(1, 10, HOUR), Limit(1, 30, DAY))
        EnvelopeType.PatrMark -> listOf(Limit(2, 20, HOUR))
        EnvelopeType.PatrSeal, EnvelopeType.PlanRoster -> listOf(Limit(3, 20, MINUTE))
        else -> listOf(Limit(4, 30, MINUTE), Limit(4, 200, HOUR))
    }
}
