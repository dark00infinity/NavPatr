package com.navpatr.core.model

import com.navpatr.core.common.Bytes

/** Type registry of Build Spec §5.3. Unknown codes are still carried, never displayed. */
enum class EnvelopeType(
    val code: Int,
) {
    Sos(0x01),
    SosAck(0x02),
    FamilyPos(0x10),
    FamilyMsg(0x11),
    FamilyAdmin(0x12),
    LedgerHead(0x20),
    EscrowCopy(0x21),
    RecoveryReq(0x22),
    RecoveryResp(0x23),
    ControlBroadcast(0x30),
    RevocationList(0x31),
    Takedown(0x32),
    Label(0x33),
    TagSighting(0x40),
    Post(0x50),
    ChannelMsg(0x51),
    Stamp(0x52),
    Dm(0x53),
    Reaction(0x54),
    Poll(0x55),
    Vote(0x56),
    Report(0x57),
    AreaPost(0x58),
    Issue(0x59),
    IssueUpdate(0x5A),
    MeToo(0x5B),
    GroupPos(0x60),
    GroupMsg(0x61),
    GroupAdmin(0x62),
    SocialEpoch(0x70),
    Keep(0x80),
    PlanRsvp(0x81),
    PlanRoster(0x82),
    Patr(0x83),
    PatrMark(0x84),
    PatrSeal(0x85),
    ;

    /** SOS and its acknowledgement carry their own key (Build Spec §5.1). */
    val isSelfKeyed: Boolean get() = this == Sos || this == SosAck

    companion object {
        private val byCode = entries.associateBy { it.code }

        fun of(code: Int): EnvelopeType? = byCode[code]
    }
}

object EnvelopeFlags {
    const val UNVERIFIED_SENDER = 0x01
    const val PAYLOAD_ENCRYPTED = 0x02
    const val ACK_REQUESTED = 0x04
    const val ESCROWED = 0x08
    const val HAS_EXTENSIONS = 0x10
    const val IS_SHARE = 0x20
    const val SGI = 0x40
}

enum class AreaKind(
    val code: Int,
) {
    None(0),
    Geohash(1),
    Lgd(2),
}

/** A type-length-value extension (Build Spec §5.5). */
data class Extension(
    val type: Int,
    val value: Bytes,
) {
    companion object {
        const val SHARE_OF = 0x03
        const val REPLY_TO = 0x04
        const val MEDIA_REF = 0x05
        const val ACK_FOR = 0x06
        const val SENDER_KEY = 0x07
    }
}

/** Envelope version 1 (Build Spec §5.1). The extension flag follows from [extensions]. */
data class Envelope(
    val typeCode: Int,
    val flags: Int,
    val hopLimit: Int,
    val hopCount: Int,
    val senderDeviceId: Bytes,
    val ledgerSeq: Long,
    val timestamp: Long,
    val monoCounter: Long,
    val areaKind: AreaKind,
    val area: Long,
    val groupId: Bytes,
    val epochId: Long,
    val payload: Bytes,
    val extensions: List<Extension>?,
    val signature: Bytes,
) {
    val type: EnvelopeType? get() = EnvelopeType.of(typeCode)

    companion object {
        const val VERSION = 1
        const val SIG_ALG_ECDSA_P256 = 1
        const val HEADER_BYTES = 45
        const val SIGNATURE_BYTES = 64
        const val DEVICE_ID_BYTES = 8
        const val GROUP_ID_BYTES = 8
        const val MESSAGE_ID_BYTES = 16
        const val MAX_BLE_PAYLOAD = 400
        const val MAX_PAYLOAD = 65_535
        const val MAX_EXTENSION_BYTES = 1_024
    }
}
