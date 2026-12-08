package com.navpatr.core.common

/** An immutable byte string with value equality. */
class Bytes private constructor(
    private val data: ByteArray,
) {
    val size: Int get() = data.size

    operator fun get(index: Int): Byte = data[index]

    fun toByteArray(): ByteArray = data.copyOf()

    fun take(count: Int): Bytes = Bytes(data.copyOfRange(0, count))

    fun toHex(): String = data.joinToString("") { byte ->
        val value = byte.toInt() and 0xFF
        "${HEX[value ushr 4]}${HEX[value and 0x0F]}"
    }

    override fun equals(other: Any?): Boolean = other is Bytes && data.contentEquals(other.data)

    override fun hashCode(): Int = data.contentHashCode()

    override fun toString(): String = "Bytes($size)"

    companion object {
        private const val HEX = "0123456789abcdef"

        val EMPTY = Bytes(ByteArray(0))

        fun of(source: ByteArray): Bytes = Bytes(source.copyOf())

        fun zeros(size: Int): Bytes = Bytes(ByteArray(size))

        /** @return null when [hex] is not an even number of hex digits */
        fun fromHex(hex: String): Bytes? {
            if (hex.length % 2 != 0 || hex.any { it.digitToIntOrNull(16) == null }) return null
            return Bytes(ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() })
        }
    }
}

/** SHA-256 is supplied by the platform. Build Spec rule 0.2.9: no home-made cryptography. */
fun interface Sha256 {
    fun digest(data: ByteArray): ByteArray
}
