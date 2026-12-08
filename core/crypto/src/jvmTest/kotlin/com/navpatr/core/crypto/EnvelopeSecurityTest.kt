package com.navpatr.core.crypto

import com.navpatr.core.codec.EnvelopeCodec
import com.navpatr.core.common.Bytes
import com.navpatr.core.model.Envelope
import com.navpatr.core.model.EnvelopeType
import com.navpatr.core.model.Extension
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EnvelopeSecurityTest {
    private val security = EnvelopeSecurity(platformSha256, JcaVerifier)

    private fun signedSos(name: String = "sos_signed"): Envelope = assertNotNull(EnvelopeCodec.decode(vector(name)))

    @Test
    fun anSosSignedElsewhereVerifiesWithTheKeyItCarries() {
        assertTrue(security.verify(signedSos()))
        assertFalse(security.verify(signedSos("sos_high_s")))
    }

    @Test
    fun relayingKeepsTheSignatureValidButNothingElseDoes() {
        val sos = signedSos()
        assertTrue(security.verify(sos.copy(hopCount = sos.hopCount + 3)))
        val changed =
            listOf(
                sos.copy(hopLimit = sos.hopLimit + 1),
                sos.copy(timestamp = sos.timestamp + 1),
                sos.copy(monoCounter = sos.monoCounter + 1),
                sos.copy(area = sos.area + 1),
                sos.copy(payload = Bytes.of("other".encodeToByteArray())),
                sos.copy(extensions = sos.extensions.orEmpty() + Extension(Extension.REPLY_TO, Bytes.zeros(16))),
                sos.copy(typeCode = EnvelopeType.Post.code),
            )
        for (envelope in changed) assertFalse(security.verify(envelope), envelope.toString())
    }

    @Test
    fun anSosWithoutItsKeyIsRefusedEvenWhenTheKeyIsKnown() {
        val signer = P256.generateSoftwareSigner()
        val bare = signedSos().copy(senderDeviceId = security.deviceId(signer.publicKey), extensions = null)
        assertNull(security.sign(bare, signer))
        val forced = bare.copy(signature = assertNotNull(signer.sign(EnvelopeCodec.signedBytes(bare))))
        assertFalse(security.verify(forced, signer.publicKey))
    }

    @Test
    fun otherTypesNeedAKnownKeyAndIgnoreACarriedOne() {
        val signer = P256.generateSoftwareSigner()
        val post =
            assertNotNull(EnvelopeCodec.decode(vector("sos_signed"))).copy(
                typeCode = EnvelopeType.Post.code,
                senderDeviceId = security.deviceId(signer.publicKey),
                extensions = listOf(Extension(Extension.SENDER_KEY, signer.publicKey)),
            )
        val signed = assertNotNull(security.sign(post, signer))
        assertTrue(security.verify(signed, signer.publicKey))
        assertFalse(security.verify(signed))
        assertFalse(security.verify(signed, P256.generateSoftwareSigner().publicKey))
    }

    @Test
    fun nobodySignsAsAnotherDevice() {
        val signer = P256.generateSoftwareSigner()
        val borrowed = signedSos()
        assertNull(security.sign(borrowed, signer))
        val impostor = borrowed.copy(signature = assertNotNull(signer.sign(EnvelopeCodec.signedBytes(borrowed))))
        assertFalse(security.verify(impostor))
    }

    @Test
    fun ownSosSurvivesTheWire() {
        val signer = P256.generateSoftwareSigner()
        val unsigned =
            signedSos().copy(
                senderDeviceId = security.deviceId(signer.publicKey),
                extensions = listOf(Extension(Extension.SENDER_KEY, signer.publicKey)),
                signature = Bytes.zeros(Envelope.SIGNATURE_BYTES),
            )
        val signed = assertNotNull(security.sign(unsigned, signer))
        val received = assertNotNull(EnvelopeCodec.decode(EnvelopeCodec.encode(signed)))
        assertEquals(signed, received)
        assertTrue(security.verify(received))
    }
}
