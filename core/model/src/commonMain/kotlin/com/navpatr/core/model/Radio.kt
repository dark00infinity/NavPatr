package com.navpatr.core.model

import com.navpatr.core.common.Bytes

/** Flag bits of both advert formats, low nibble of byte 0. */
data class BeaconFlags(
    val hasFix: Boolean = false,
    val charging: Boolean = false,
    val relayCapable: Boolean = false,
)

data class Position(
    val latitude: Double,
    val longitude: Double,
)

/** Phase 1 advert, 10 bytes (Build Spec §5.10a). [position] is null unless §5.10b allows it. */
data class BeaconLite(
    val flags: BeaconFlags,
    val ephemeralId: Bytes,
    val position: Position?,
    /** Zero when there is no position. */
    val accuracyCode: Int,
)

/** Phase 2 advert, 24 bytes (Build Spec §5.10). */
data class Beacon(
    val flags: BeaconFlags,
    val pole: Boolean,
    val position: Position?,
    val accuracyCode: Int,
    val fixAgeQuarterSeconds: Int,
    val txPowerDbm: Int,
    val ephemeralId: Bytes,
    val inventoryHint: Bytes,
    val capabilities: Int,
    val authTag: Bytes,
)

data class BoundingBox(
    val latMin: Double,
    val latMax: Double,
    val lonMin: Double,
    val lonMax: Double,
) {
    init {
        require(latMin < latMax && lonMin < lonMax)
    }

    operator fun contains(position: Position): Boolean = position.latitude in latMin..latMax && position.longitude in lonMin..lonMax

    companion object {
        /** Production configuration for beacon-lite. Tests use a synthetic box. */
        val INDIA = BoundingBox(6.0, 38.0, 68.0, 98.0)
    }
}

/** Server-signed device certificate v2, 157 bytes (Build Spec §5.15). */
data class DeviceCert(
    val serverKeyId: Int,
    val userId: Bytes,
    val signingKey: Bytes,
    val encryptionKey: Bytes,
    val bindingId: Bytes,
    val flags: Int,
    val issuedAt: Long,
    val expiresAt: Long,
    val serverSignature: Bytes,
) {
    val isAdult: Boolean get() = flags and ADULT != 0

    val isSocial18: Boolean get() = flags and SOCIAL_18 != 0

    companion object {
        const val VERSION = 2
        const val BYTES = 157
        const val ADULT = 0x0001
        const val SOCIAL_18 = 0x0002
        const val RESIDENT = 0x0004
        const val ORGANISER = 0x0008
        const val BUSINESS = 0x0010
    }
}
