package com.navpatr.core.codec

/**
 * Walks untrusted CBOR before the real decoder sees it and enforces Build Spec §5.4: definite
 * lengths only, no tags or floats, nesting of at most 4, maps of at most 32 entries. It also
 * requires one top-level map with distinct unsigned keys, integers that fit the wire fields,
 * valid UTF-8 and no trailing bytes.
 */
internal object CborGuard {
    private const val MAX_DEPTH = 4
    private const val MAX_MAP_ENTRIES = 32
    private const val MAX_UNSIGNED = 0xFFFF_FFFFL
    private const val MAX_NEGATIVE_ARGUMENT = 0x7FFF_FFFFL

    private const val UNSIGNED = 0
    private const val NEGATIVE = 1
    private const val BYTE_STRING = 2
    private const val TEXT_STRING = 3
    private const val ARRAY = 4
    private const val MAP = 5
    private const val SIMPLE = 7
    private const val FALSE = 20
    private const val TRUE = 21

    /** Additional information 24 to 27 means the argument follows in 1, 2, 4 or 8 bytes. */
    private const val ONE_BYTE = 24
    private const val EIGHT_BYTES = 27

    fun accepts(data: ByteArray): Boolean {
        if (data.isEmpty() || (data[0].toInt() and 0xFF) ushr 5 != MAP) return false
        return Walk(data).consumesAll()
    }

    private class Walk(
        private val data: ByteArray,
    ) {
        private var at = 0

        fun consumesAll(): Boolean = item(depth = 1) && at == data.size

        fun item(depth: Int): Boolean {
            if (at >= data.size) return false
            val initial = data[at++].toInt() and 0xFF
            val major = initial ushr 5
            val info = initial and 0x1F
            if (major == SIMPLE) return info == FALSE || info == TRUE
            val argument = argument(info) ?: return false
            return when (major) {
                UNSIGNED -> argument <= MAX_UNSIGNED
                NEGATIVE -> argument <= MAX_NEGATIVE_ARGUMENT
                BYTE_STRING -> skip(argument)
                TEXT_STRING -> text(argument)
                ARRAY -> depth <= MAX_DEPTH && argument <= data.size - at && (0 until argument).all { item(depth + 1) }
                MAP -> depth <= MAX_DEPTH && argument <= MAX_MAP_ENTRIES && entries(argument.toInt(), depth)
                else -> false
            }
        }

        private fun entries(
            count: Int,
            depth: Int,
        ): Boolean {
            val keys = HashSet<Long>()
            repeat(count) {
                if (at >= data.size || (data[at].toInt() and 0xFF) ushr 5 != UNSIGNED) return false
                val info = data[at++].toInt() and 0x1F
                val key = argument(info) ?: return false
                if (key > MAX_UNSIGNED || !keys.add(key) || !item(depth + 1)) return false
            }
            return true
        }

        private fun argument(info: Int): Long? {
            if (info < ONE_BYTE) return info.toLong()
            if (info > EIGHT_BYTES) return null
            val count = 1 shl (info - ONE_BYTE)
            if (count > data.size - at) return null
            var value = 0L
            repeat(count) { value = (value shl Byte.SIZE_BITS) or (data[at++].toLong() and 0xFF) }
            return value.takeIf { it >= 0 }
        }

        private fun skip(length: Long): Boolean {
            if (length > data.size - at) return false
            at += length.toInt()
            return true
        }

        private fun text(length: Long): Boolean {
            val start = at
            if (!skip(length)) return false
            return try {
                data.decodeToString(start, at, throwOnInvalidSequence = true)
                true
            } catch (_: CharacterCodingException) {
                false
            }
        }
    }
}
