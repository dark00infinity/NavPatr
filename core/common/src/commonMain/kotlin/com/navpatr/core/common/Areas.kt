package com.navpatr.core.common

/**
 * Geohash packed into 4 bytes (Build Spec §5.7): six 5-bit characters from the top,
 * unused ones zero, then 2 bits of precision class (0 = 4, 1 = 5, 2 = 6 characters).
 */
object GeohashPacking {
    private const val ALPHABET = "0123456789bcdefghjkmnpqrstuvwxyz"
    private const val MIN = 4
    private const val MAX = 6
    private const val CHAR_BITS = 5
    private const val CLASS_BITS = 2

    /** Whether [text] is exactly [length] geohash characters. */
    fun isGeohash(
        text: String,
        length: Int,
    ): Boolean = text.length == length && text.all { it in ALPHABET }

    /** @return null unless [geohash] is 4 to 6 geohash characters */
    fun pack(geohash: String): Long? {
        if (geohash.length !in MIN..MAX) return null
        var value = 0L
        for (index in 0 until MAX) {
            val digit = if (index < geohash.length) ALPHABET.indexOf(geohash[index]) else 0
            if (digit < 0) return null
            value = (value shl CHAR_BITS) or digit.toLong()
        }
        return (value shl CLASS_BITS) or (geohash.length - MIN).toLong()
    }

    fun unpack(packed: Long): String? {
        if (packed !in 0..0xFFFF_FFFFL) return null
        val length = (packed and 0b11).toInt() + MIN
        if (length > MAX) return null
        val digits =
            (0 until MAX).map { index ->
                val shift = CLASS_BITS + (MAX - 1 - index) * CHAR_BITS
                ((packed ushr shift) and 0b11111).toInt()
            }
        if (digits.drop(length).any { it != 0 }) return null
        return digits.take(length).joinToString("") { ALPHABET[it].toString() }
    }
}

enum class LgdLevel(
    val code: Int,
) {
    State(1),
    District(2),
    SubDistrict(3),
    Ward(4),
    Village(5),
}

/** A Local Government Directory unit packed into 4 bytes (Build Spec §5.8). */
data class Lgd(
    val level: LgdLevel,
    val code: Int,
) {
    init {
        require(code in 1..MAX_CODE)
    }

    fun pack(): Long = (level.code.toLong() shl CODE_BITS) or code.toLong()

    companion object {
        private const val CODE_BITS = 28
        const val MAX_CODE = (1 shl CODE_BITS) - 1

        fun unpack(packed: Long): Lgd? {
            if (packed !in 0..0xFFFF_FFFFL) return null
            val level = LgdLevel.entries.firstOrNull { it.code == (packed ushr CODE_BITS).toInt() } ?: return null
            val code = (packed and MAX_CODE.toLong()).toInt()
            return if (code == 0) null else Lgd(level, code)
        }
    }
}
