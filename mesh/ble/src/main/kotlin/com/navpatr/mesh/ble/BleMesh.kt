// Permissions are checked in start(), which leaves at the first thing that is missing.
@file:Suppress("MissingPermission", "ReturnCount", "ComplexCondition")

package com.navpatr.mesh.ble

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.navpatr.core.codec.BeaconCodec
import com.navpatr.core.common.Bytes
import com.navpatr.core.model.BeaconFlags
import com.navpatr.core.model.BeaconLite
import com.navpatr.core.model.BoundingBox
import java.security.SecureRandom

enum class MeshState { Off, NeedsPermission, BluetoothOff, Unsupported, Looking }

/**
 * Finds neighbours and exchanges messages with them over Bluetooth Low Energy, while started.
 * It advertises no position (Build Spec §5.10b). Call from the main thread.
 */
class BleMesh(
    private val context: Context,
    private val host: MeshHost,
    private val onState: (MeshState) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val server = GattServerSide(context, host, main)
    private val sessions = HashMap<String, GattClientSession>()
    private val lastVisit = HashMap<String, Long>()
    private val random = SecureRandom()
    private var adapter: BluetoothAdapter? = null
    private var running = false

    private val delayedAdvertise = Runnable { if (running) advertise() }

    /** The advert is renewed with a new ephemeral ID. */
    private val rotate =
        object : Runnable {
            override fun run() {
                if (!running) return
                stopAdvertising()
                main.removeCallbacks(delayedAdvertise)
                main.postDelayed(delayedAdvertise, ROTATE_GAP_MS)
                main.postDelayed(this, ROTATE_MS)
            }
        }

    fun start() {
        if (running) return
        if (!hasPermissions(context)) return onState(MeshState.NeedsPermission)
        val bluetooth = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (bluetooth == null) return onState(MeshState.Unsupported)
        if (!bluetooth.isEnabled) return onState(MeshState.BluetoothOff)
        adapter = bluetooth
        if (bluetooth.bluetoothLeAdvertiser == null || !server.open()) return onState(MeshState.Unsupported)
        running = true
        advertise()
        main.postDelayed(rotate, ROTATE_MS)
        scan()
        onState(MeshState.Looking)
    }

    fun stop() {
        if (!running) return
        running = false
        main.removeCallbacks(rotate)
        main.removeCallbacks(delayedAdvertise)
        // Bluetooth may have been switched off meanwhile.
        if (adapter?.isEnabled == true) {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
            stopAdvertising()
        }
        sessions.values.toList().forEach { it.finish() }
        server.close()
        onState(MeshState.Off)
    }

    /** Something new to share: neighbours may be visited again at once. */
    fun nudge() = lastVisit.clear()

    private fun advertise() {
        val id = ByteArray(ID_BYTES).also(random::nextBytes)
        val beacon = BeaconLite(BeaconFlags(relayCapable = true), Bytes.of(id), position = null, accuracyCode = 0)
        val data =
            AdvertiseData
                .Builder()
                .setIncludeDeviceName(false)
                .setIncludeTxPowerLevel(false)
                .addServiceData(BleProtocol.SERVICE_PARCEL, BeaconCodec.encodeLite(beacon, BoundingBox.INDIA))
                .build()
        val settings =
            AdvertiseSettings
                .Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
                .setConnectable(true)
                .setTimeout(0)
                .build()
        adapter?.bluetoothLeAdvertiser?.startAdvertising(settings, data, advertiseCallback)
    }

    private fun stopAdvertising() {
        adapter?.bluetoothLeAdvertiser?.stopAdvertising(advertiseCallback)
    }

    private fun scan() {
        val filter =
            ScanFilter
                .Builder()
                .setServiceData(BleProtocol.SERVICE_PARCEL, byteArrayOf(VERSION_NIBBLE), byteArrayOf(VERSION_MASK))
                .build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
        adapter?.bluetoothLeScanner?.startScan(listOf(filter), settings, scanCallback)
    }

    private fun found(result: ScanResult) {
        val address = result.device.address
        val now = SystemClock.elapsedRealtime()
        lastVisit.entries.removeAll { now - it.value >= BACK_OFF_MS }
        val recently = address in lastVisit
        if (!running || recently || address in sessions || sessions.size >= MAX_SESSIONS) return
        lastVisit[address] = now
        val session = GattClientSession(context, result.device, host, main) { sessions.remove(address) }
        sessions[address] = session
        session.start()
    }

    private val scanCallback =
        object : ScanCallback() {
            override fun onScanResult(
                callbackType: Int,
                result: ScanResult,
            ) {
                main.post { found(result) }
            }
        }

    private val advertiseCallback =
        object : AdvertiseCallback() {
            override fun onStartFailure(errorCode: Int) {
                if (errorCode != ADVERTISE_FAILED_ALREADY_STARTED) main.post { onState(MeshState.Unsupported) }
            }
        }

    companion object {
        private const val ID_BYTES = 4
        private const val MAX_SESSIONS = 3
        private const val BACK_OFF_MS = 20_000L
        private const val ROTATE_MS = 15 * 60_000L
        private const val ROTATE_GAP_MS = 100L
        private const val VERSION_NIBBLE: Byte = 0x10
        private const val VERSION_MASK: Byte = 0xF0.toByte()

        /** What must be granted at run time on this Android version. */
        fun permissions(): List<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
            )
        } else {
            // Before Android 12 a Bluetooth scan counts as location access.
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        fun hasPermissions(context: Context): Boolean {
            val granted = PackageManager.PERMISSION_GRANTED
            return permissions().all { context.checkSelfPermission(it) == granted }
        }
    }
}
