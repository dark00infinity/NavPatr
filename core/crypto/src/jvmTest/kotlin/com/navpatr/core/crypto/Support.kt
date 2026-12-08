package com.navpatr.core.crypto

import com.navpatr.core.common.Bytes
import kotlin.test.assertNotNull

internal fun hex(text: String): ByteArray = assertNotNull(Bytes.fromHex(text), text).toByteArray()

internal fun bytes(text: String): Bytes = Bytes.of(hex(text))

internal fun vector(name: String): ByteArray {
    val stream = assertNotNull(SignatureTest::class.java.getResourceAsStream("/vectors/$name.hex"), name)
    return hex(stream.bufferedReader().use { it.readText().trim() })
}
