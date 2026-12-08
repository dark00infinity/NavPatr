package com.navpatr.app

import android.content.Context
import com.navpatr.core.crypto.JcaVerifier
import com.navpatr.core.crypto.KeystoreSigningKey
import com.navpatr.core.crypto.platformSha256
import com.navpatr.core.data.MeshNode
import com.navpatr.core.model.DropKind
import com.navpatr.core.model.InMemoryDropRepository
import com.navpatr.core.model.InMemoryPatrRepository

private var shared: Environment? = null

/**
 * The peer test environment: this phone signs its posts and exchanges them with nearby phones over
 * Bluetooth. No account, no server and no sample data (ADR 0009). One per process.
 */
fun createEnvironment(
    context: Context,
    now: () -> Long = System::currentTimeMillis,
): Environment = shared ?: build(context.applicationContext, now).also { shared = it }

private fun build(
    context: Context,
    now: () -> Long,
): Environment {
    val signer = KeystoreSigningKey.loadOrCreate("navpatr-device")
    // Without a signing key nothing can be posted, and the app says so.
    if (signer == null) {
        return Environment(
            drops = InMemoryDropRepository(emptyList(), canPost = false, now = now),
            patrs = InMemoryPatrRepository(emptyList(), canPost = false, now = now),
            contacts = emptyList(),
            areaName = null,
            userName = null,
            isPreview = false,
        )
    }
    val node = MeshNode(signer, platformSha256, JcaVerifier, EncryptedFileStore(context), autoSave = false, nowMs = now)
    return Environment(
        drops = node.drops,
        patrs = node.patrs,
        contacts = emptyList(),
        areaName = null,
        userName = node.tag,
        isPreview = false,
        // Civic reports have no agreed format yet.
        kinds = DropKind.entries - DropKind.Fix,
        nearby = PeerNearby(context, node),
        moderation = node.moderation,
        canOfferHelp = false,
    )
}
