@file:Suppress("ReturnCount") // Leaves at the first step that fails.

package com.navpatr.app

import android.content.Context
import android.util.AtomicFile
import com.navpatr.core.crypto.KeystoreKeyWrapper
import com.navpatr.core.crypto.TinkAead
import com.navpatr.core.data.SnapshotStore
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

private const val KEY_BYTES = 32
private const val PURPOSE = "mesh-state"

/**
 * The mesh state in one file, encrypted with a random key that the Android Keystore wraps. It stands
 * in for the database and ledger of a later work package. Writes happen off the main thread and the
 * newest state wins.
 */
class EncryptedFileStore(
    context: Context,
) : SnapshotStore {
    private val keyFile = AtomicFile(File(context.noBackupFilesDir, "mesh.key"))
    private val dataFile = AtomicFile(File(context.noBackupFilesDir, "mesh.bin"))
    private val wrapper = KeystoreKeyWrapper("navpatr-state")
    private val writer = Executors.newSingleThreadExecutor()
    private val pending = AtomicReference<ByteArray?>(null)
    private val aead: TinkAead? by lazy { openKey()?.let(TinkAead::of) }

    override fun load(): ByteArray? = read(dataFile)?.let { aead?.open(it, PURPOSE.encodeToByteArray()) }

    override fun save(data: ByteArray) {
        val cipher = aead ?: return
        if (pending.getAndSet(data) != null) return
        writer.execute {
            val newest = pending.getAndSet(null) ?: return@execute
            cipher.seal(newest, PURPOSE.encodeToByteArray())?.let { write(dataFile, it) }
        }
    }

    private fun openKey(): ByteArray? {
        val saved = read(keyFile)?.let { wrapper.unwrap(it, PURPOSE) }
        if (saved != null) return saved
        // First start, or the old key is gone and the old state cannot be read anyway.
        val fresh = ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) }
        val wrapped = wrapper.wrap(fresh, PURPOSE) ?: return null
        return fresh.takeIf { write(keyFile, wrapped) }
    }

    private fun read(file: AtomicFile): ByteArray? = try {
        file.readFully()
    } catch (_: IOException) {
        null
    }

    private fun write(
        file: AtomicFile,
        data: ByteArray,
    ): Boolean {
        var stream: java.io.FileOutputStream? = null
        return try {
            stream = file.startWrite()
            stream.write(data)
            file.finishWrite(stream)
            true
        } catch (_: IOException) {
            stream?.let(file::failWrite)
            false
        }
    }
}
