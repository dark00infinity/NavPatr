@file:OptIn(ExperimentalSerializationApi::class)
@file:UseSerializers(BytesSerializer::class)

package com.navpatr.core.model

import com.navpatr.core.common.Bytes
import com.navpatr.core.common.GeohashPacking
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.builtins.ByteArraySerializer
import kotlinx.serialization.cbor.CborLabel
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Writes [Bytes] as a CBOR byte string. */
object BytesSerializer : KSerializer<Bytes> {
    private val delegate = ByteArraySerializer()

    // Its own name: sharing the ByteArray descriptor makes the CBOR decoder skip this class.
    override val descriptor: SerialDescriptor = SerialDescriptor("com.navpatr.core.Bytes", delegate.descriptor)

    override fun serialize(
        encoder: Encoder,
        value: Bytes,
    ) = encoder.encodeSerializableValue(delegate, value.toByteArray())

    override fun deserialize(decoder: Decoder): Bytes = Bytes.of(decoder.decodeSerializableValue(delegate))
}

/**
 * CBOR payloads with small integer keys (Build Spec §5.4, §5.17). Members stay in ascending key
 * order. [isValid] checks the limits a payload must meet on its own; rules that need the envelope
 * or another message (expiry caps, who may seal) belong to the protocol layer.
 */
sealed interface Payload {
    val isValid: Boolean
}

/** SOS (0x01). Keys: 1 type, 2 latitude, 3 longitude, 4 accuracy, 5 battery, 6 note. */
@Serializable
data class SosPayload(
    @CborLabel(1) val sosType: Int,
    @CborLabel(2) val latitudeE7: Int,
    @CborLabel(3) val longitudeE7: Int,
    @CborLabel(4) val accuracyMetres: Int,
    @CborLabel(5) val batteryPercent: Int,
    @CborLabel(6) val note: String? = null,
) : Payload {
    override val isValid: Boolean
        get() =
            sosType in 1..4 &&
                latitudeE7 in -MAX_LATITUDE..MAX_LATITUDE &&
                longitudeE7 in -MAX_LONGITUDE..MAX_LONGITUDE &&
                accuracyMetres in 0..0xFFFF &&
                batteryPercent in 0..100 &&
                (note == null || codePoints(note) <= MAX_NOTE)
}

/**
 * POST (0x50). Keys: 1 subtype, 2 text, 3 voice reference, 4 expiry, 5 geohash-7, 6 spots (plans
 * only), 7 show name.
 */
@Serializable
data class PostPayload(
    @CborLabel(1) val subtype: Int,
    @CborLabel(2) val text: String? = null,
    @CborLabel(3) val voiceRef: Bytes? = null,
    @CborLabel(4) val expiresAt: Long,
    @CborLabel(5) val geohash: String,
    @CborLabel(6) val spots: Int? = null,
    @CborLabel(7) val showName: Boolean = false,
) : Payload {
    override val isValid: Boolean
        get() {
            val hasBody = !text.isNullOrBlank() || voiceRef != null
            val sizes = (text == null || utf8(text) <= DropRules.MAX_TEXT_BYTES) && (voiceRef == null || voiceRef.size == ID)
            val plan = if (subtype == PLAN) spots != null && spots in DropRules.MIN_SPOTS..DropRules.MAX_SPOTS else spots == null
            return subtype in 0..PLAN && hasBody && sizes && plan && isTime(expiresAt) && isGeohash7(geohash)
        }

    companion object {
        const val CHAT = 0
        const val HELP = 1
        const val LOST = 2
        const val FOUND = 3
        const val PLAN = 4
    }
}

/** REACTION (0x54). Keys: 1 target, 2 kind (0 removes). */
@Serializable
data class ReactionPayload(
    @CborLabel(1) val targetId: Bytes,
    @CborLabel(2) val kind: Int,
) : Payload {
    override val isValid: Boolean get() = targetId.size == ID && kind in 0..Reaction.entries.size
}

/** POLL (0x55). Keys: 1 question, 2 two options, 3 expiry, 4 geohash-7, 5 show name. */
@Serializable
data class PollPayload(
    @CborLabel(1) val question: String,
    @CborLabel(2) val options: List<String>,
    @CborLabel(3) val expiresAt: Long,
    @CborLabel(4) val geohash: String,
    @CborLabel(5) val showName: Boolean = false,
) : Payload {
    override val isValid: Boolean
        get() =
            question.isNotBlank() &&
                utf8(question) <= DropRules.MAX_QUESTION_BYTES &&
                options.size == 2 &&
                options.all { isLine(it, DropRules.MAX_OPTION, DropRules.MAX_OPTION_BYTES) } &&
                isTime(expiresAt) &&
                isGeohash7(geohash)
}

/** VOTE (0x56). Keys: 1 poll, 2 option. */
@Serializable
data class VotePayload(
    @CborLabel(1) val pollId: Bytes,
    @CborLabel(2) val option: Int,
) : Payload {
    override val isValid: Boolean get() = pollId.size == ID && option in 0..1
}

/** KEEP (0x80). Keys: 1 target. */
@Serializable
data class KeepPayload(
    @CborLabel(1) val targetId: Bytes,
) : Payload {
    override val isValid: Boolean get() = targetId.size == ID
}

/** PLAN_RSVP (0x81). Keys: 1 plan, 2 going. */
@Serializable
data class PlanRsvpPayload(
    @CborLabel(1) val planId: Bytes,
    @CborLabel(2) val going: Boolean,
) : Payload {
    override val isValid: Boolean get() = planId.size == ID
}

/** PLAN_ROSTER (0x82). Keys: 1 plan, 2 member device IDs without the host. */
@Serializable
data class PlanRosterPayload(
    @CborLabel(1) val planId: Bytes,
    @CborLabel(2) val members: List<Bytes>,
) : Payload {
    override val isValid: Boolean
        get() =
            planId.size == ID &&
                members.size < DropRules.MAX_SPOTS &&
                members.all { it.size == Envelope.DEVICE_ID_BYTES } &&
                members.toSet().size == members.size
}

/** PATR (0x83). Keys: 1 title, 2 expiry, 3 geohash-7, 4 show name. */
@Serializable
data class PatrPayload(
    @CborLabel(1) val title: String,
    @CborLabel(2) val expiresAt: Long,
    @CborLabel(3) val geohash: String,
    @CborLabel(4) val showName: Boolean = false,
) : Payload {
    override val isValid: Boolean
        get() = isLine(title, PatrRules.MAX_TITLE, PatrRules.MAX_TITLE_BYTES) && isTime(expiresAt) && isGeohash7(geohash)
}

/** PATR_MARK (0x84). Keys: 1 poster, 2 shape (1 to 5), 3 line, 4 show name. */
@Serializable
data class PatrMarkPayload(
    @CborLabel(1) val patrId: Bytes,
    @CborLabel(2) val shape: Int,
    @CborLabel(3) val line: String,
    @CborLabel(4) val showName: Boolean = false,
) : Payload {
    override val isValid: Boolean
        get() = patrId.size == ID && shape in 1..Stamp.entries.size && isLine(line, PatrRules.MAX_LINE, PatrRules.MAX_LINE_BYTES)
}

/** PATR_SEAL (0x85). Keys: 1 poster, 2 the five mark IDs. */
@Serializable
data class PatrSealPayload(
    @CborLabel(1) val patrId: Bytes,
    @CborLabel(2) val markIds: List<Bytes>,
) : Payload {
    override val isValid: Boolean
        get() =
            patrId.size == ID &&
                markIds.size == PatrRules.GOAL &&
                markIds.all { it.size == ID } &&
                markIds.toSet().size == markIds.size
}

private const val ID = Envelope.MESSAGE_ID_BYTES
private const val MAX_LATITUDE = 900_000_000
private const val MAX_LONGITUDE = 1_800_000_000
private const val MAX_NOTE = 60

private fun utf8(text: String) = text.encodeToByteArray().size

private fun codePoints(text: String) = text.count { !it.isLowSurrogate() }

private fun isTime(seconds: Long) = seconds in 1..0xFFFF_FFFFL

private fun isGeohash7(text: String) = GeohashPacking.isGeohash(text, 7)

/** Single line, no direction controls, within both limits. */
private fun isLine(
    text: String,
    maxCodePoints: Int,
    maxBytes: Int,
) = text.isNotBlank() && codePoints(text) <= maxCodePoints && utf8(text) <= maxBytes && TextRules.limitLine(text, text.length) == text
