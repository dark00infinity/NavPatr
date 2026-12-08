package com.navpatr.mesh.ble

import android.os.ParcelUuid
import java.util.UUID

/** What the link asks of the app. Always called on the main thread. */
interface MeshHost {
    /** The set of messages this phone holds (Build Spec §5.12). */
    fun inventory(): ByteArray

    /** Messages a peer with [peerInventory] lacks, most urgent first. */
    fun offer(peerInventory: ByteArray): List<ByteArray>

    fun receive(message: ByteArray)

    /** An ID used to label the chunks of [data]. */
    fun idOf(data: ByteArray): ByteArray

    /** A session with a neighbour ran to its end. */
    fun onExchange(
        sent: Int,
        peer: String,
    )
}

/** UUIDs of Build Spec §5.11 and the choices it leaves open (ADR 0009). */
internal object BleProtocol {
    val SERVICE: UUID = UUID.fromString("64bbe648-0350-451b-aa42-58bd860922fb")
    val INVENTORY: UUID = UUID.fromString("c31729ba-ab8f-44fc-a924-3771d3ba88ad")
    val ENVELOPE_IN: UUID = UUID.fromString("ad91e5cc-7b50-4cb9-a979-b3dc3b522e3c")
    val ENVELOPE_OUT: UUID = UUID.fromString("90639fa7-0a8c-4af0-9b67-851afa1b71cb")
    val CONTROL: UUID = UUID.fromString("10091c7a-a7f0-4e59-a0ba-f79035fef97f")
    val NOTIFY_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    val SERVICE_PARCEL = ParcelUuid(SERVICE)

    const val MTU = 517

    /** The smallest MTU every phone supports. */
    const val DEFAULT_MTU = 23

    /** Bytes of the MTU taken by the attribute protocol. */
    const val ATT_HEADER = 3
    const val MAX_ATTRIBUTE = 512

    /** First byte of a reassembled CONTROL message: my inventory follows. */
    const val HELLO: Byte = 1

    /** A one-byte notification: everything asked for has been sent. */
    const val DONE: Byte = 2

    fun chunkSize(mtu: Int): Int = minOf(mtu - ATT_HEADER, MAX_ATTRIBUTE)
}
