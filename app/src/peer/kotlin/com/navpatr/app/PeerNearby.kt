package com.navpatr.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.navpatr.core.codec.EnvelopeCodec
import com.navpatr.core.crypto.platformSha256
import com.navpatr.core.data.MeshNode
import com.navpatr.mesh.ble.BleMesh
import com.navpatr.mesh.ble.MeshHost
import com.navpatr.mesh.ble.MeshState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val TAG = "NavPatrMesh"
private const val TIDY_MS = 60_000L

/** Joins the mesh node to the Bluetooth link. Everything runs on the main thread. */
class PeerNearby(
    context: Context,
    private val node: MeshNode,
) : Nearby {
    private val current = MutableStateFlow(NearbyState())
    override val state: StateFlow<NearbyState> = current.asStateFlow()
    override val permissions: List<String> = BleMesh.permissions()

    private val main = Handler(Looper.getMainLooper())
    private val tidy =
        object : Runnable {
            override fun run() {
                node.tidy()
                main.postDelayed(this, TIDY_MS)
            }
        }

    private val host =
        object : MeshHost {
            override fun inventory(): ByteArray = node.inventory()

            override fun offer(peerInventory: ByteArray): List<ByteArray> = node.offer(peerInventory)

            override fun receive(message: ByteArray) {
                // Counts only: never content, keys or addresses (Build Spec §12.3).
                val accepted = node.receive(message)
                Log.d(TAG, "message ${message.size} B accepted=$accepted")
            }

            override fun idOf(data: ByteArray): ByteArray {
                val envelope = EnvelopeCodec.decode(data) ?: return platformSha256.digest(data)
                return EnvelopeCodec.messageId(envelope, platformSha256).toByteArray()
            }

            override fun onExchange(
                sent: Int,
                peer: String,
            ) {
                Log.d(TAG, "exchange finished, sent $sent")
                current.update { it.copy(exchanges = it.exchanges + 1) }
            }
        }

    private val mesh =
        BleMesh(context, host) { meshState ->
            Log.d(TAG, "state $meshState")
            current.update { it.copy(status = meshState.toStatus()) }
        }

    override fun start() {
        mesh.start()
        main.removeCallbacks(tidy)
        main.post(tidy)
    }

    override fun stop() {
        main.removeCallbacks(tidy)
        mesh.stop()
        current.update { if (it.status == NearbyStatus.Looking) it.copy(status = NearbyStatus.Off) else it }
    }

    private fun MeshState.toStatus(): NearbyStatus = when (this) {
        MeshState.Off -> NearbyStatus.Off
        MeshState.NeedsPermission -> NearbyStatus.NeedsPermission
        MeshState.BluetoothOff -> NearbyStatus.BluetoothOff
        MeshState.Unsupported -> NearbyStatus.Unsupported
        MeshState.Looking -> NearbyStatus.Looking
    }
}
