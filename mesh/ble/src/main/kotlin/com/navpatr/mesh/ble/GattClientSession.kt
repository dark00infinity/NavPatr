// One session is one sequence of GATT steps; permissions are checked before the link starts.
@file:Suppress("MissingPermission", "DEPRECATION", "TooManyFunctions")

package com.navpatr.mesh.ble

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import com.navpatr.core.codec.Chunker
import com.navpatr.core.codec.Reassembler
import com.navpatr.core.common.Bytes

/**
 * One visit to a neighbour: read what it holds, write what it lacks, say what we hold, and take
 * what it sends back. Every callback is moved to the main thread.
 */
internal class GattClientSession(
    private val context: Context,
    private val device: BluetoothDevice,
    private val host: MeshHost,
    private val main: Handler,
    private val onFinished: () -> Unit,
) {
    private var gatt: BluetoothGatt? = null
    private var mtu = BleProtocol.DEFAULT_MTU
    private val writes = ArrayDeque<Pair<BluetoothGattCharacteristic, ByteArray>>()
    private val incoming = Reassembler()
    private var sent = 0
    private var finished = false
    private val timeout = Runnable { finish() }

    fun start() {
        bumpTimeout()
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        if (gatt == null) finish()
    }

    private fun bumpTimeout() {
        if (finished) return
        main.removeCallbacks(timeout)
        main.postDelayed(timeout, TIMEOUT_MS)
    }

    fun finish() {
        if (finished) return
        finished = true
        main.removeCallbacks(timeout)
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        onFinished()
    }

    /** Runs a step on the main thread, ending the session when it cannot continue. */
    private fun step(block: (BluetoothGatt) -> Boolean) {
        main.post {
            val current = gatt
            if (!finished && current != null) {
                if (block(current)) bumpTimeout() else finish()
            }
        }
    }

    private fun characteristic(
        gatt: BluetoothGatt,
        id: java.util.UUID,
    ): BluetoothGattCharacteristic? = gatt.getService(BleProtocol.SERVICE)?.getCharacteristic(id)

    private fun subscribe(gatt: BluetoothGatt): Boolean {
        val output = characteristic(gatt, BleProtocol.ENVELOPE_OUT)
        val config = output?.getDescriptor(BleProtocol.NOTIFY_CONFIG)
        if (output == null || config == null || !gatt.setCharacteristicNotification(output, true)) return false
        val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(config, value) == BluetoothStatusCodes.SUCCESS
        } else {
            config.value = value
            gatt.writeDescriptor(config)
        }
    }

    private fun readInventory(gatt: BluetoothGatt): Boolean {
        val inventory = characteristic(gatt, BleProtocol.INVENTORY) ?: return false
        return gatt.readCharacteristic(inventory)
    }

    private fun plan(
        gatt: BluetoothGatt,
        peerInventory: ByteArray,
    ): Boolean {
        val input = characteristic(gatt, BleProtocol.ENVELOPE_IN)
        val control = characteristic(gatt, BleProtocol.CONTROL)
        if (input == null || control == null) return false
        val messages = host.offer(peerInventory)
        var queued = 0
        val size = BleProtocol.chunkSize(mtu)
        for (message in messages) {
            val chunks = Chunker.split(message, Bytes.of(host.idOf(message)), size) ?: continue
            writes.addAll(chunks.map { input to it })
            queued++
        }
        sent = queued
        val hello = byteArrayOf(BleProtocol.HELLO) + host.inventory()
        val helloChunks = Chunker.split(hello, Bytes.of(host.idOf(hello)), size)
        helloChunks?.forEach { writes.add(control to it) }
        return helloChunks != null && writes.isNotEmpty() && writeNext(gatt)
    }

    private fun writeNext(gatt: BluetoothGatt): Boolean {
        val (target, value) = writes.removeFirstOrNull() ?: return true
        val type = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(target, value, type) == BluetoothStatusCodes.SUCCESS
        } else {
            target.writeType = type
            target.value = value
            gatt.writeCharacteristic(target)
        }
    }

    private fun notified(value: ByteArray) {
        if (value.size == 1 && value[0] == BleProtocol.DONE) {
            host.onExchange(sent, device.address)
            finish()
        } else {
            bumpTimeout()
            incoming.accept(value, SystemClock.elapsedRealtime())?.let(host::receive)
        }
    }

    private val callback =
        object : BluetoothGattCallback() {
            override fun onConnectionStateChange(
                gatt: BluetoothGatt,
                status: Int,
                newState: Int,
            ) {
                val up = status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED
                step { up && it.requestMtu(BleProtocol.MTU) }
            }

            override fun onMtuChanged(
                gatt: BluetoothGatt,
                mtu: Int,
                status: Int,
            ) {
                step {
                    if (status == BluetoothGatt.GATT_SUCCESS) this@GattClientSession.mtu = mtu
                    it.discoverServices()
                }
            }

            override fun onServicesDiscovered(
                gatt: BluetoothGatt,
                status: Int,
            ) {
                step { status == BluetoothGatt.GATT_SUCCESS && subscribe(it) }
            }

            override fun onDescriptorWrite(
                gatt: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int,
            ) {
                step { status == BluetoothGatt.GATT_SUCCESS && readInventory(it) }
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int,
            ) {
                val copy = value.copyOf()
                step { status == BluetoothGatt.GATT_SUCCESS && plan(it, copy) }
            }

            @Deprecated("Used before Android 13")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int,
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
                val copy = characteristic.value?.copyOf() ?: ByteArray(0)
                step { status == BluetoothGatt.GATT_SUCCESS && plan(it, copy) }
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int,
            ) {
                step { status == BluetoothGatt.GATT_SUCCESS && writeNext(it) }
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
            ) {
                val copy = value.copyOf()
                main.post { if (!finished) notified(copy) }
            }

            @Deprecated("Used before Android 13")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
                val copy = characteristic.value?.copyOf() ?: return
                main.post { if (!finished) notified(copy) }
            }
        }

    private companion object {
        const val TIMEOUT_MS = 15_000L
    }
}
