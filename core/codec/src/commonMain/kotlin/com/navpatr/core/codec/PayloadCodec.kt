@file:OptIn(ExperimentalSerializationApi::class)

package com.navpatr.core.codec

import com.navpatr.core.model.Envelope
import com.navpatr.core.model.EnvelopeType
import com.navpatr.core.model.KeepPayload
import com.navpatr.core.model.PatrMarkPayload
import com.navpatr.core.model.PatrPayload
import com.navpatr.core.model.PatrSealPayload
import com.navpatr.core.model.Payload
import com.navpatr.core.model.PlanRosterPayload
import com.navpatr.core.model.PlanRsvpPayload
import com.navpatr.core.model.PollPayload
import com.navpatr.core.model.PostPayload
import com.navpatr.core.model.ReactionPayload
import com.navpatr.core.model.SosPayload
import com.navpatr.core.model.VotePayload
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.cbor.Cbor

/**
 * CBOR payloads (Build Spec §5.4). Call [decode] only after the signature has been checked.
 * It returns null for anything malformed, over a limit or of a type without a defined payload.
 * Unknown keys are skipped, so a later version can add fields.
 */
object PayloadCodec {
    private val cbor =
        Cbor {
            useDefiniteLengthEncoding = true
            alwaysUseByteString = true
            preferCborLabelsOverNames = true
            ignoreUnknownKeys = true
        }

    private val serializers: Map<EnvelopeType, KSerializer<out Payload>> =
        mapOf(
            EnvelopeType.Sos to SosPayload.serializer(),
            EnvelopeType.Post to PostPayload.serializer(),
            EnvelopeType.Reaction to ReactionPayload.serializer(),
            EnvelopeType.Poll to PollPayload.serializer(),
            EnvelopeType.Vote to VotePayload.serializer(),
            EnvelopeType.Keep to KeepPayload.serializer(),
            EnvelopeType.PlanRsvp to PlanRsvpPayload.serializer(),
            EnvelopeType.PlanRoster to PlanRosterPayload.serializer(),
            EnvelopeType.Patr to PatrPayload.serializer(),
            EnvelopeType.PatrMark to PatrMarkPayload.serializer(),
            EnvelopeType.PatrSeal to PatrSealPayload.serializer(),
        )

    val supportedTypes: Set<EnvelopeType> get() = serializers.keys

    fun typeOf(payload: Payload): EnvelopeType = when (payload) {
        is SosPayload -> EnvelopeType.Sos
        is PostPayload -> EnvelopeType.Post
        is ReactionPayload -> EnvelopeType.Reaction
        is PollPayload -> EnvelopeType.Poll
        is VotePayload -> EnvelopeType.Vote
        is KeepPayload -> EnvelopeType.Keep
        is PlanRsvpPayload -> EnvelopeType.PlanRsvp
        is PlanRosterPayload -> EnvelopeType.PlanRoster
        is PatrPayload -> EnvelopeType.Patr
        is PatrMarkPayload -> EnvelopeType.PatrMark
        is PatrSealPayload -> EnvelopeType.PatrSeal
    }

    /** @throws IllegalArgumentException when the payload breaks a limit */
    fun encode(payload: Payload): ByteArray {
        require(payload.isValid) { "payload breaks a limit" }

        @Suppress("UNCHECKED_CAST") // typeOf and the map pair each class with its own serializer.
        val serializer = serializers.getValue(typeOf(payload)) as KSerializer<Payload>
        val bytes = cbor.encodeToByteArray(serializer, payload)
        require(bytes.size <= Envelope.MAX_BLE_PAYLOAD) { "payload too large" }
        return bytes
    }

    fun decode(
        type: EnvelopeType,
        data: ByteArray,
    ): Payload? {
        val serializer = serializers[type] ?: return null
        if (data.size > Envelope.MAX_BLE_PAYLOAD || !CborGuard.accepts(data)) return null
        return try {
            cbor.decodeFromByteArray(serializer, data).takeIf { it.isValid }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
