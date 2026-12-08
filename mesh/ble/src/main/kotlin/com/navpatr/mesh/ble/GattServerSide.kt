// Android's GATT callbacks have many parameters; permissions are checked before the link starts.
@file:Suppress("LongParameterList", "MissingPermission", "DEPRECATION")

package com.navpatr.mesh.ble

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import com.navpatr.core.codec.Chunker
import com.navpatr.core.codec.Reassembler
import com.navpatr.core.common.Bytes

/** Answers neighbours who connect to this phone. All state is touched on the main thread only. */
internal class GattServerSide(
    private val context: Context,
    private val host: MeshHost,
    private val main: Handler,
) {
    private class Peer {
        var mtu = BleProtocol.DEFAULT_MTU
        val incoming = Reassembler()
        val control = Reassembler()
        val outgoing = ArrayDeque<ByteArray>()
        var sending = false
        var subscribed = false
        var pendingSent = 0
        var doneQueued = false
        var doneInFlight = false
        var inventory = ByteArray(0)
    }

    private var server: BluetoothGattServer? = null
    private var output: BluetoothGattCharacteristic? = null
    private val peers = HashMap<String, Peer>()

    private fun peer(device: BluetoothDevice) = peers.getOrPut(device.address) { Peer() }

    fun open(): Boolean {
        val manager = context.getSystemService(BluetoothManager::class.java)
        val opened = manager.openGattServer(context, callback) ?: return false
        val service = BluetoothGattService(BleProtocol.SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(
            characteristic(
                BleProtocol.INVENTORY,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ,
            ),
        )
        for (id in listOf(BleProtocol.ENVELOPE_IN, BleProtocol.CONTROL)) {
            service.addCharacteristic(
                characteristic(
                    id,
                    BluetoothGattCharacteristic.PROPERTY_WRITE,
                    BluetoothGattCharacteristic.PERMISSION_WRITE,
                ),
            )
        }
        val notify =
            characteristic(BleProtocol.ENVELOPE_OUT, BluetoothGattCharacteristic.PROPERTY_NOTIFY, 0).apply {
                addDescriptor(
                    BluetoothGattDescriptor(
                        BleProtocol.NOTIFY_CONFIG,
                        BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE,
                    ),
                )
            }
        service.addCharacteristic(notify)
        val added = opened.addService(service)
        if (added) {
            output = notify
            server = opened
        } else {
            opened.close()
        }
        return added
    }

    fun close() {
        server?.close()
        server = null
        peers.clear()
    }

    private fun characteristic(
        id: java.util.UUID,
        properties: Int,
        permissions: Int,
    ) = BluetoothGattCharacteristic(id, properties, permissions)

    private fun respond(
        device: BluetoothDevice,
        requestId: Int,
        ok: Boolean,
        offset: Int = 0,
        value: ByteArray? = null,
    ) {
        val status = if (ok) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_FAILURE
        server?.sendResponse(device, requestId, status, offset, value)
    }

    private fun written(
        device: BluetoothDevice,
        id: java.util.UUID,
        value: ByteArray,
    ) {
        val peer = peer(device)
        val now = SystemClock.elapsedRealtime()
        if (id == BleProtocol.ENVELOPE_IN) {
            peer.incoming.accept(value, now)?.let(host::receive)
        } else if (id == BleProtocol.CONTROL) {
            val message = peer.control.accept(value, now) ?: return
            if (message.firstOrNull() == BleProtocol.HELLO) answer(device, peer, message.copyOfRange(1, message.size))
        }
    }

    private fun answer(
        device: BluetoothDevice,
        peer: Peer,
        inventory: ByteArray,
    ) {
        if (!peer.subscribed) return
        val messages = host.offer(inventory)
        peer.outgoing.clear()
        var queued = 0
        for (message in messages) {
            val id = Bytes.of(host.idOf(message))
            val chunks = Chunker.split(message, id, BleProtocol.chunkSize(peer.mtu)) ?: continue
            peer.outgoing.addAll(chunks)
            queued++
        }
        peer.pendingSent = queued
        peer.doneQueued = true
        peer.doneInFlight = false
        peer.outgoing.add(byteArrayOf(BleProtocol.DONE))
        if (!peer.sending) sendNext(device, peer)
    }

    private fun sendNext(
        device: BluetoothDevice,
        peer: Peer,
    ) {
        val characteristic = output
        val gatt = server
        val chunk = peer.outgoing.removeFirstOrNull()
        peer.sending = false
        if (chunk == null || characteristic == null || gatt == null) return
        val isDone = peer.outgoing.isEmpty() && peer.doneQueued
        if (isDone) peer.doneQueued = false
        val started =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.notifyCharacteristicChanged(device, characteristic, false, chunk) == BluetoothStatusCodes.SUCCESS
            } else {
                characteristic.value = chunk
                gatt.notifyCharacteristicChanged(device, characteristic, false)
            }
        peer.sending = started
        peer.doneInFlight = started && isDone
        if (!started) {
            peer.outgoing.clear()
            peer.doneQueued = false
        }
    }

    private val callback =
        object : BluetoothGattServerCallback() {
            override fun onConnectionStateChange(
                device: BluetoothDevice,
                status: Int,
                newState: Int,
            ) {
                if (newState == BluetoothProfile.STATE_DISCONNECTED) main.post { peers.remove(device.address) }
            }

            override fun onMtuChanged(
                device: BluetoothDevice,
                mtu: Int,
            ) {
                main.post { peer(device).mtu = mtu }
            }

            override fun onCharacteristicReadRequest(
                device: BluetoothDevice,
                requestId: Int,
                offset: Int,
                characteristic: BluetoothGattCharacteristic,
            ) {
                main.post {
                    if (characteristic.uuid != BleProtocol.INVENTORY) {
                        respond(device, requestId, false)
                        return@post
                    }
                    val peer = peer(device)
                    // A long read keeps seeing the same set.
                    if (offset == 0) peer.inventory = host.inventory()
                    val ok = offset <= peer.inventory.size
                    val rest = if (ok) peer.inventory.copyOfRange(offset, peer.inventory.size) else null
                    respond(device, requestId, ok, offset, rest)
                }
            }

            override fun onCharacteristicWriteRequest(
                device: BluetoothDevice,
                requestId: Int,
                characteristic: BluetoothGattCharacteristic,
                preparedWrite: Boolean,
                responseNeeded: Boolean,
                offset: Int,
                value: ByteArray?,
            ) {
                val copy = value?.copyOf()
                main.post {
                    // Chunks always fit one write, so queued writes are not accepted.
                    val accepted = copy?.takeIf { !preparedWrite && offset == 0 }
                    if (responseNeeded) respond(device, requestId, accepted != null)
                    accepted?.let { written(device, characteristic.uuid, it) }
                }
            }

            override fun onDescriptorWriteRequest(
                device: BluetoothDevice,
                requestId: Int,
                descriptor: BluetoothGattDescriptor,
                preparedWrite: Boolean,
                responseNeeded: Boolean,
                offset: Int,
                value: ByteArray?,
            ) {
                val copy = value?.copyOf()
                main.post {
                    val isNotifyConfig =
                        descriptor.uuid == BleProtocol.NOTIFY_CONFIG &&
                            descriptor.characteristic?.uuid == BleProtocol.ENVELOPE_OUT
                    val accepted = copy?.takeIf { isNotifyConfig && !preparedWrite && offset == 0 }
                    if (accepted != null) {
                        peer(device).subscribed =
                            accepted.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    }
                    if (responseNeeded) respond(device, requestId, accepted != null)
                }
            }

            override fun onNotificationSent(
                device: BluetoothDevice,
                status: Int,
            ) {
                main.post {
                    val peer = peers[device.address] ?: return@post
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        if (peer.doneInFlight) {
                            peer.doneInFlight = false
                            host.onExchange(peer.pendingSent, device.address)
                        } else {
                            sendNext(device, peer)
                        }
                    } else {
                        peer.outgoing.clear()
                        peer.sending = false
                        peer.doneQueued = false
                        peer.doneInFlight = false
                    }
                }
            }
        }
}
