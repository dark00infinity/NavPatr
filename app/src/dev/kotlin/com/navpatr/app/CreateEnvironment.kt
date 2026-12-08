package com.navpatr.app

import android.content.Context
import com.navpatr.core.model.Drop
import com.navpatr.core.model.DropKind
import com.navpatr.core.model.DropRules
import com.navpatr.core.model.InMemoryDropRepository
import com.navpatr.core.model.InMemoryPatrRepository
import com.navpatr.core.model.Mark
import com.navpatr.core.model.Patr
import com.navpatr.core.model.Plan
import com.navpatr.core.model.Poll
import com.navpatr.core.model.Reaction
import com.navpatr.core.model.Stamp

/** Fake environment with invented people and places (Build Spec §0.2.3). */
@Suppress("UNUSED_PARAMETER") // The peer flavor needs the context.
fun createEnvironment(
    context: Context,
    now: () -> Long = System::currentTimeMillis,
): Environment {
    val start = now()
    val minute = DropRules.HOUR_MS / 60

    fun ago(minutes: Int) = start - minutes * minute
    val seed =
        listOf(
            Drop(
                "s6",
                "Meher",
                "Gully cricket at 6, behind the water tank. Bring a bat if you have one.",
                DropKind.Plan,
                ago(25),
                keeps = 2,
                plan = Plan(spots = 6, others = listOf("Meher", "Dev", null)),
                reactions = mapOf(Reaction.Fire to 4),
            ),
            Drop(
                "s7",
                "Arjun",
                "Settle this. Best thing at the corner stall?",
                DropKind.Poll,
                ago(70),
                keeps = 5,
                poll = Poll(listOf("Samosa", "Vada pav"), votes = listOf(14, 11)),
                reactions = mapOf(Reaction.Laugh to 6, Reaction.Eyes to 2),
            ),
            Drop(
                "s1",
                "Kabir",
                "Water is coming into the ground floor of Block C. Anyone have a pump or buckets?",
                DropKind.Help,
                ago(40),
                keeps = 3,
            ),
            Drop("s2", "Farah", "Need a ride to the clinic for my father in the next hour.", DropKind.Help, ago(12), keeps = 1),
            Drop(
                "s3",
                null,
                "Brown dog with a red collar, last seen near the park gate. Answers to Biscuit.",
                DropKind.Lost,
                ago(190),
                keeps = 7,
            ),
            Drop(
                "s4",
                "Nisha",
                "Streetlight out on the stairs behind the market. Very dark after 7.",
                DropKind.Fix,
                ago(250),
                keeps = 11,
            ),
            Drop(
                "s5",
                "Dev",
                "Chai stall near gate 2 is open late today ☕",
                DropKind.Chat,
                ago(310),
                reactions = mapOf(Reaction.Love to 9),
            ),
        )
    val patrs = InMemoryPatrRepository(samplePatrs(::ago), canPost = true, now = now)
    var handoffs = 0
    return Environment(
        drops = InMemoryDropRepository(seed, canPost = true, now = now),
        patrs = patrs,
        sampleHandoff = { id ->
            patrs.receive(id, sampleHandoffs[handoffs % sampleHandoffs.size])
            handoffs += 1
        },
        contacts =
        listOf(
            Contact("Home", "Family circle"),
            Contact("Block C neighbours", "Group"),
            Contact("Nisha", "Friend"),
        ),
        areaName = "Lake View Lanes",
        userName = "Tara",
        isPreview = true,
        // The preview also shows the Phase 2 kinds.
        kinds = DropKind.entries,
    )
}

private val sampleHandoffs =
    listOf(
        Mark(Stamp.Grid, "Neon everywhere", "Farah"),
        Mark(Stamp.Bloom, "One more song", null),
        Mark(Stamp.Spark, "Best night yet", "Dev"),
        Mark(Stamp.Wave, "Missed the last bus", "Meher"),
    )

private fun samplePatrs(ago: (Int) -> Long) = listOf(
    Patr(
        "seed-after-hours",
        "After hours",
        ago(95),
        listOf(
            Mark(Stamp.Orbit, "The bass drop", "Kabir"),
            Mark(Stamp.Spark, "Front-row energy", null),
            Mark(Stamp.Grid, "Lights on the roof", "Nisha"),
        ),
    ),
    Patr(
        "seed-first-rain",
        "First rain on our lane",
        ago(600),
        listOf(
            Mark(Stamp.Wave, "Paper boats are back", "Meher"),
            Mark(Stamp.Bloom, "Smell of wet mud", null),
            Mark(Stamp.Orbit, "Pakoras at Block C", "Tara", mine = true),
            Mark(Stamp.Spark, "Power cut, worth it", "Arjun"),
            Mark(Stamp.Grid, "Kids refused to go in", "Farah"),
        ),
    ),
)
