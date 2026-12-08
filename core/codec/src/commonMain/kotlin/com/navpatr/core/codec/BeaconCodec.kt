package com.navpatr.core.codec

import com.navpatr.core.common.ByteReader
import com.navpatr.core.common.ByteWriter
import com.navpatr.core.model.Beacon
import com.navpatr.core.model.BeaconFlags
import com.navpatr.core.model.BeaconLite
import com.navpatr.core.model.BoundingBox
import com.navpatr.core.model.Position
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Both advert formats (Build Spec §5.10, §5.10a). Without a position the coordinate and accuracy
 * bytes are always zero (§5.10b).
 */
object BeaconCodec {
    const val LITE_BYTES = 10
    const val FULL_BYTES = 24

    private const val VERSION = 1
    private const val HAS_FIX = 0x1
    private const val CHARGING = 0x2
    private const val RELAY = 0x4

    /** Marks lite adverts, and poles in the full format. */
    private const val FOURTH = 0x8

    private const val U16_MAX = 0xFFFF
    private const val I24_MAX = 0x7F_FFFF
    private const val ACCURACY_BASE = 1.05

    /** One byte covering 1 m to about 250 km in 5% steps. */
    fun accuracyCode(metres: Double): Int = (ln(metres.coerceAtLeast(1.0)) / ln(ACCURACY_BASE)).roundToInt().coerceIn(0, 0xFF)

    fun accuracyMetres(code: Int): Double = ACCURACY_BASE.pow(code)

    fun encodeLite(
        beacon: BeaconLite,
        box: BoundingBox,
    ): ByteArray {
        require(beacon.ephemeralId.size == 4)
        val position = beacon.position?.takeIf { beacon.flags.hasFix && it in box }
        val writer = ByteWriter(LITE_BYTES).u8(head(beacon.flags, position != null, true)).bytes(beacon.ephemeralId)
        if (position == null) {
            writer.u16(0).u16(0).u8(0)
        } else {
            writer
                .u16(scale(position.latitude, box.latMin, box.latMax))
                .u16(scale(position.longitude, box.lonMin, box.lonMax))
                .u8(beacon.accuracyCode)
        }
        return writer.toByteArray()
    }

    fun decodeLite(
        data: ByteArray,
        box: BoundingBox,
    ): BeaconLite? {
        if (data.size != LITE_BYTES) return null
        val reader = ByteReader(data)
        val head = reader.u8() ?: return null
        if (head ushr 4 != VERSION || head and FOURTH == 0) return null
        val id = reader.bytes(4) ?: return null
        val lat = reader.u16() ?: return null
        val lon = reader.u16() ?: return null
        val accuracy = reader.u8() ?: return null
        val flags = flags(head)
        val position =
            if (flags.hasFix) {
                Position(unscale(lat, box.latMin, box.latMax), unscale(lon, box.lonMin, box.lonMax))
            } else {
                null
            }
        return BeaconLite(flags, id, position, if (flags.hasFix) accuracy else 0)
    }

    fun encode(beacon: Beacon): ByteArray {
        require(beacon.ephemeralId.size == 4 && beacon.inventoryHint.size == 4 && beacon.authTag.size == 4)
        require(beacon.txPowerDbm in Byte.MIN_VALUE..Byte.MAX_VALUE && beacon.capabilities in 0..U16_MAX)
        val position = beacon.position?.takeIf { beacon.flags.hasFix }
        val writer = ByteWriter(FULL_BYTES).u8(head(beacon.flags, position != null, beacon.pole))
        if (position == null) {
            writer.u24(0).u24(0).u8(0).u8(0)
        } else {
            writer
                .u24(signed24(position.latitude, 90.0))
                .u24(signed24(position.longitude, 180.0))
                .u8(beacon.accuracyCode)
                .u8(beacon.fixAgeQuarterSeconds.coerceIn(0, 0xFF))
        }
        return writer
            .u8(beacon.txPowerDbm)
            .bytes(beacon.ephemeralId)
            .bytes(beacon.inventoryHint)
            .u16(beacon.capabilities)
            .bytes(beacon.authTag)
            .toByteArray()
    }

    fun decode(data: ByteArray): Beacon? {
        if (data.size != FULL_BYTES) return null
        val reader = ByteReader(data)
        val head = reader.u8() ?: return null
        if (head ushr 4 != VERSION) return null
        val lat = reader.u24() ?: return null
        val lon = reader.u24() ?: return null
        val accuracy = reader.u8() ?: return null
        val age = reader.u8() ?: return null
        val power = reader.u8() ?: return null
        val id = reader.bytes(4) ?: return null
        val hint = reader.bytes(4) ?: return null
        val capabilities = reader.u16() ?: return null
        val tag = reader.bytes(4) ?: return null
        val flags = flags(head)
        val position = if (flags.hasFix) Position(degrees(lat, 90.0), degrees(lon, 180.0)) else null
        return Beacon(
            flags = flags,
            pole = head and FOURTH != 0,
            position = position,
            accuracyCode = if (flags.hasFix) accuracy else 0,
            fixAgeQuarterSeconds = if (flags.hasFix) age else 0,
            txPowerDbm = power.toByte().toInt(),
            ephemeralId = id,
            inventoryHint = hint,
            capabilities = capabilities,
            authTag = tag,
        )
    }

    private fun head(
        flags: BeaconFlags,
        hasFix: Boolean,
        fourth: Boolean,
    ): Int {
        var bits = if (hasFix) HAS_FIX else 0
        if (flags.charging) bits = bits or CHARGING
        if (flags.relayCapable) bits = bits or RELAY
        if (fourth) bits = bits or FOURTH
        return (VERSION shl 4) or bits
    }

    private fun flags(head: Int) = BeaconFlags(head and HAS_FIX != 0, head and CHARGING != 0, head and RELAY != 0)

    private fun scale(
        value: Double,
        min: Double,
        max: Double,
    ): Int = ((value - min) / (max - min) * U16_MAX).roundToInt().coerceIn(0, U16_MAX)

    private fun unscale(
        code: Int,
        min: Double,
        max: Double,
    ): Double = min + code.toDouble() / U16_MAX * (max - min)

    private fun signed24(
        degrees: Double,
        range: Double,
    ): Int = (degrees / range * I24_MAX).roundToInt().coerceIn(-I24_MAX, I24_MAX) and 0xFF_FFFF

    private fun degrees(
        raw: Int,
        range: Double,
    ): Double {
        // Sign-extend the 24-bit value.
        val signed = (raw shl 8) shr 8
        return signed.toDouble() / I24_MAX * range
    }
}
