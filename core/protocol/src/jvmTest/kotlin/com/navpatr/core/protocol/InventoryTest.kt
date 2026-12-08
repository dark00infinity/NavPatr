package com.navpatr.core.protocol

import com.navpatr.core.common.Bytes
import com.navpatr.core.crypto.platformSha256
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InventoryTest {
    private val random = Random(11)

    private fun ids(count: Int) = List(count) { Bytes.of(random.nextBytes(16)) }

    @Test
    fun everyIdPutInIsFoundAndFewOthers() {
        for (count in listOf(0, 1, 2, 50, 300, 440)) {
            val held = ids(count)
            val set = assertNotNull(Inventory.decode(Inventory.encode(held, platformSha256), platformSha256))
            assertTrue(held.all(set::probablyHas), "$count")
            val wrong = ids(5_000).count(set::probablyHas)
            // About 1 in 128.
            assertTrue(wrong < 100, "$count: $wrong")
        }
    }

    /** WP4: at least 300 IDs fit one 512-byte read. */
    @Test
    fun moreThanThreeHundredIdsFitOneRead() {
        val held = ids(2_000)
        val coded = Inventory.encode(held, platformSha256)
        assertTrue(coded.size <= Inventory.MAX_BYTES, "${coded.size}")
        val set = assertNotNull(Inventory.decode(coded, platformSha256))
        assertTrue(held.take(400).all(set::probablyHas))
    }

    @Test
    fun damagedSetsAreRefusedOrHarmless() {
        assertNull(Inventory.decode(ByteArray(0), platformSha256))
        assertNull(Inventory.decode(byteArrayOf(0, 5), platformSha256))
        assertNull(Inventory.decode(ByteArray(600), platformSha256))
        assertNull(Inventory.decode(byteArrayOf(-1, -1) + ByteArray(100) { -1 }, platformSha256))
        repeat(20_000) {
            Inventory.decode(random.nextBytes(random.nextInt(0, 520)), platformSha256)?.probablyHas(ids(1).single())
        }
    }
}
