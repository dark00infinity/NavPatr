package com.navpatr.core.common

/** Writes big-endian values (Build Spec §5). */
class ByteWriter(
    capacity: Int = 64,
) {
    private var buffer = ByteArray(capacity.coerceAtLeast(1))
    private var length = 0

    fun u8(value: Int) = number(value.toLong(), 1)

    fun u16(value: Int) = number(value.toLong(), 2)

    fun u24(value: Int) = number(value.toLong(), 3)

    fun u32(value: Long) = number(value, 4)

    fun bytes(value: Bytes) = raw(value.toByteArray())

    fun raw(value: ByteArray): ByteWriter {
        grow(value.size)
        value.copyInto(buffer, length)
        length += value.size
        return this
    }

    fun toByteArray(): ByteArray = buffer.copyOf(length)

    /** Writes the low [count] bytes of [value]. Callers check the range first. */
    private fun number(
        value: Long,
        count: Int,
    ): ByteWriter {
        grow(count)
        for (shift in count - 1 downTo 0) buffer[length++] = (value ushr (shift * Byte.SIZE_BITS)).toByte()
        return this
    }

    private fun grow(extra: Int) {
        if (length + extra > buffer.size) buffer = buffer.copyOf(maxOf(buffer.size * 2, length + extra))
    }
}

/**
 * Reads big-endian values from untrusted input. Every read returns null past the end,
 * so a decoder can never index out of bounds.
 */
class ByteReader(
    private val data: ByteArray,
) {
    var position = 0
        private set

    val remaining: Int get() = data.size - position

    fun u8(): Int? = number(1)?.toInt()

    fun u16(): Int? = number(2)?.toInt()

    fun u24(): Int? = number(3)?.toInt()

    fun u32(): Long? = number(4)

    fun bytes(count: Int): Bytes? {
        if (count < 0 || count > remaining) return null
        val out = Bytes.of(data.copyOfRange(position, position + count))
        position += count
        return out
    }

    private fun number(count: Int): Long? {
        if (count > remaining) return null
        var value = 0L
        repeat(count) { value = (value shl Byte.SIZE_BITS) or (data[position++].toLong() and 0xFF) }
        return value
    }
}
