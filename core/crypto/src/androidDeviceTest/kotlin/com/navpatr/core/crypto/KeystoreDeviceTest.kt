package com.navpatr.core.crypto

import androidx.test.platform.app.InstrumentationRegistry
import com.navpatr.core.common.Bytes
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SIGNING = "test-signing"
private const val WRAPPING = "test-wrapping"
private const val PURPOSE = "database"

private val secret = ByteArray(32) { it.toByte() }
private val message = "synthetic".encodeToByteArray()

class KeystoreDeviceTest {
    @Test
    fun keystoreKeySignsInTheWireForm() {
        val signer = assertNotNull(KeystoreSigningKey.loadOrCreate(SIGNING, "challenge".encodeToByteArray()))
        repeat(20) {
            val signature = assertNotNull(signer.sign(message))
            assertTrue(EcdsaSignature.isCanonical(signature))
            assertTrue(JcaVerifier.verify(signer.publicKey, message, signature))
        }
        assertEquals(signer.publicKey, assertNotNull(KeystoreSigningKey.loadOrCreate(SIGNING)).publicKey)
        assertTrue(KeystoreSigningKey.attestationChain(SIGNING).isNotEmpty())
        assertNull(KeystoreSigningKey.load("test-missing"))
    }

    @Test
    fun wrappedSecretsAreBoundToTheirPurpose() {
        val wrapper = KeystoreKeyWrapper(WRAPPING)
        val wrapped = assertNotNull(wrapper.wrap(secret, PURPOSE))
        assertContentEquals(secret, wrapper.unwrap(wrapped, PURPOSE))
        assertNull(wrapper.unwrap(wrapped, "pickle"))
        assertNull(wrapper.unwrap(wrapped.copyOf().also { it[it.size - 1] = (it.last() + 1).toByte() }, PURPOSE))
        assertNull(wrapper.unwrap(wrapped.copyOf(10), PURPOSE))
        assertNull(KeystoreKeyWrapper("test-other").unwrap(wrapped, PURPOSE))
    }

    @Test
    fun reportsAndHkdfWorkOnTheDevice() {
        val aead = TinkAead.of(hkdfSha256(secret, ByteArray(0), message, 32))
        assertContentEquals(secret, aead.open(assertNotNull(aead.seal(secret, message)), message))
    }
}

/**
 * Process death: run [write], stop the process, then run [readInANewProcess] in a second
 * `am instrument` call. `tools/check-keys-survive.sh` does that.
 */
class KeysSurviveTest {
    private val directory: File
        get() = InstrumentationRegistry.getInstrumentation().targetContext.filesDir

    @Test
    fun write() {
        val signer = assertNotNull(KeystoreSigningKey.loadOrCreate("survive-signing"))
        val wrapped = assertNotNull(KeystoreKeyWrapper("survive-wrapping").wrap(secret, PURPOSE))
        File(directory, "wrapped").writeBytes(wrapped)
        File(directory, "public").writeBytes(signer.publicKey.toByteArray())
        File(directory, "process").writeText(android.os.Process.myPid().toString())
    }

    @Test
    fun readInANewProcess() {
        val previous = File(directory, "process").readText()
        assertTrue(previous != android.os.Process.myPid().toString(), "same process")
        val wrapped = File(directory, "wrapped").readBytes()
        assertContentEquals(secret, KeystoreKeyWrapper("survive-wrapping").unwrap(wrapped, PURPOSE))
        val signer = assertNotNull(KeystoreSigningKey.load("survive-signing"))
        assertEquals(Bytes.of(File(directory, "public").readBytes()), signer.publicKey)
        assertNotNull(signer.sign(message))
    }
}
