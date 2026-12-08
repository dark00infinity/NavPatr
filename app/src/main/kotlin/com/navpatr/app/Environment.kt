package com.navpatr.app

import com.navpatr.core.model.DropKind
import com.navpatr.core.model.DropRepository
import com.navpatr.core.model.Moderation
import com.navpatr.core.model.PatrRepository
import kotlinx.coroutines.flow.StateFlow

enum class NearbyStatus { Off, NeedsPermission, BluetoothOff, Unsupported, Looking }

data class NearbyState(
    val status: NearbyStatus = NearbyStatus.Off,
    /** Finished exchanges with neighbours since the app was opened. */
    val exchanges: Int = 0,
)

/** Sharing with phones nearby. It runs only while the app is on screen. */
interface Nearby {
    val state: StateFlow<NearbyState>

    /** What has to be granted before [start] can work. */
    val permissions: List<String>

    fun start()

    fun stop()
}

data class Contact(
    val name: String,
    val note: String,
)

/** Everything that differs between the fake (dev) and real (prod) flavors. */
data class Environment(
    val drops: DropRepository,
    val patrs: PatrRepository,
    val contacts: List<Contact>,
    val areaName: String?,
    val userName: String?,
    val isPreview: Boolean,
    /** Kinds this build offers. Plans and polls are Phase 2 (Build Spec §18.15). */
    val kinds: List<DropKind> = DropKind.entries - listOf(DropKind.Plan, DropKind.Poll).toSet(),
    /** Preview only: delivers an invented neighbour's mark, standing in for the mesh. */
    val sampleHandoff: ((patrId: String) -> Unit)? = null,
    /** Null where nothing is shared with other phones. */
    val nearby: Nearby? = null,
    /** Null where nobody else's posts can appear. */
    val moderation: Moderation? = null,
    /** False where an offer of help could not reach anyone. */
    val canOfferHelp: Boolean = true,
)
