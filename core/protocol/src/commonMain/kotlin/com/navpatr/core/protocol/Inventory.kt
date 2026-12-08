package com.navpatr.core.protocol

import com.navpatr.core.common.Bytes
import com.navpatr.core.common.Sha256

/**
 * The set of message IDs a phone holds, as a Golomb-Rice coded set (Build Spec §5.12). It answers
 * "does the peer probably have this?" with about 1 false yes in 128 and never a false no for an ID
 * that was put in. Wire form: count (u16, big-endian), then the coded gaps, most significant bit first.
 */
class Inventory private constructor(
    private val count: Int,
    private val values: Set<Long>,
    private val sha256: Sha256,
) {
    fun probablyHas(id: Bytes): Boolean = count > 0 && position(id, count, sha256) in values

    companion object {
        /** One GATT read, leaving a byte for the message type. */
        const val MAX_BYTES = 511
        private const val P = 7
        private const val COUNT_BYTES = 2
        private const val HASH_BYTES = 8
        private const val BYTE_MASK = 0xFFL
        private const val MAX_COUNT = 0xFFFF

        /** Codes as many of [ids], taken in the order given, as fit in [maxBytes]. */
        fun encode(
            ids: List<Bytes>,
            sha256: Sha256,
            maxBytes: Int = MAX_BYTES,
        ): ByteArray {
            var take = minOf(ids.size, MAX_COUNT, (maxBytes - COUNT_BYTES) * Byte.SIZE_BITS / (P + 1))
            var coded = code(ids.take(take), sha256)
            while (coded.size > maxBytes) {
                take -= 1 + take / HASH_BYTES / HASH_BYTES
                coded = code(ids.take(take), sha256)
            }
            return coded
        }

        /** @return null when the bytes are not a well-formed set */
        fun decode(
            data: ByteArray,
            sha256: Sha256,
        ): Inventory? {
            if (data.size < COUNT_BYTES || data.size > MAX_BYTES) return null
            val count = (data[0].toInt() and 0xFF shl Byte.SIZE_BITS) or (data[1].toInt() and 0xFF)
            val reader = BitReader(data, COUNT_BYTES * Byte.SIZE_BITS)
            val values = HashSet<Long>()
            var last = 0L
            var read = 0
            while (read < count) {
                val gap = reader.gap() ?: break
                last += gap
                values += last
                read++
            }
            return if (read == count) Inventory(count, values, sha256) else null
        }

        private fun position(
            id: Bytes,
            count: Int,
            sha256: Sha256,
        ): Long {
            val digest = sha256.digest(id.toByteArray())
            var hash = 0L
            for (index in 0 until HASH_BYTES) hash = (hash shl Byte.SIZE_BITS) or (digest[index].toLong() and BYTE_MASK)
            // Unsigned remainder.
            return hash.toULong().mod((count.toLong() shl P).toULong()).toLong()
        }

        private fun code(
            ids: List<Bytes>,
            sha256: Sha256,
        ): ByteArray {
            val sorted = ids.map { position(it, ids.size, sha256) }.sorted()
            val writer = BitWriter()
            var last = 0L
            for (value in sorted) {
                val gap = value - last
                last = value
                repeat((gap ushr P).toInt()) { writer.bit(true) }
                writer.bit(false)
                for (shift in P - 1 downTo 0) writer.bit(gap ushr shift and 1L == 1L)
            }
            val head = byteArrayOf((ids.size ushr Byte.SIZE_BITS).toByte(), ids.size.toByte())
            return head + writer.toByteArray()
        }

        private class BitReader(
            private val data: ByteArray,
            private var at: Int,
        ) {
            private fun bit(): Int? {
                if (at >= data.size * Byte.SIZE_BITS) return null
                val value = data[at / Byte.SIZE_BITS].toInt() ushr (Byte.SIZE_BITS - 1 - at % Byte.SIZE_BITS) and 1
                at++
                return value
            }

            /** One Golomb-Rice number: a run of ones, a zero, then P low bits. */
            fun gap(): Long? {
                var high = 0L
                var next = bit()
                while (next == 1) {
                    high++
                    next = bit()
                }
                var low = 0L
                var left = P
                while (next != null && left > 0) {
                    next = bit()
                    low = (low shl 1) or (next ?: 0).toLong()
                    left--
                }
                return next?.let { (high shl P) or low }
            }
        }

        private class BitWriter {
            private var bytes = ByteArray(MAX_BYTES)
            private var bits = 0

            fun bit(one: Boolean) {
                if (bits / Byte.SIZE_BITS >= bytes.size) bytes = bytes.copyOf(bytes.size * 2)
                if (one) {
                    val index = bits / Byte.SIZE_BITS
                    val mask = 1 shl (Byte.SIZE_BITS - 1 - bits % Byte.SIZE_BITS)
                    bytes[index] = (bytes[index].toInt() or mask).toByte()
                }
                bits++
            }

            fun toByteArray(): ByteArray = bytes.copyOf((bits + Byte.SIZE_BITS - 1) / Byte.SIZE_BITS)
        }
    }
}
