package com.navpatr.core.codec

import com.navpatr.core.common.ByteWriter
import com.navpatr.core.common.Bytes

/** GATT chunking: message ID prefix (2), index (1), total (1), then data (Build Spec §5.11). */
object Chunker {
    const val HEADER_BYTES = 4
    private const val MAX_CHUNKS = 255

    /** @return null when the message would need more than 255 chunks at this size */
    fun split(
        message: ByteArray,
        messageId: Bytes,
        maxChunkBytes: Int,
    ): List<ByteArray>? {
        val room = maxChunkBytes - HEADER_BYTES
        if (room <= 0 || message.isEmpty() || messageId.size < 2) return null
        val total = (message.size + room - 1) / room
        if (total > MAX_CHUNKS) return null
        return (0 until total).map { index ->
            val end = minOf(message.size, (index + 1) * room)
            ByteWriter(maxChunkBytes)
                .bytes(messageId.take(2))
                .u8(index)
                .u8(total)
                .raw(message.copyOfRange(index * room, end))
                .toByteArray()
        }
    }
}

/**
 * Rebuilds messages from one peer. Use one instance per connection. Memory is capped at
 * [maxBytes] and unfinished messages are dropped after [timeoutMs]. Not thread safe.
 */
class Reassembler(
    private val maxBytes: Int = 16 * 1024,
    private val timeoutMs: Long = 10_000,
) {
    private class Pending(
        val total: Int,
        val startedMs: Long,
    ) {
        val parts = HashMap<Int, Bytes>()
        var bytes = 0
    }

    private val pending = LinkedHashMap<Int, Pending>()

    var bufferedBytes = 0
        private set

    /** @return the whole message once its last chunk arrives, otherwise null */
    fun accept(
        chunk: ByteArray,
        nowMs: Long,
    ): ByteArray? {
        expire(nowMs)
        if (chunk.size <= Chunker.HEADER_BYTES) return null
        val prefix = (chunk[0].toInt() and 0xFF shl 8) or (chunk[1].toInt() and 0xFF)
        val index = chunk[2].toInt() and 0xFF
        val total = chunk[3].toInt() and 0xFF
        if (total == 0 || index >= total) return null
        val data = Bytes.of(chunk.copyOfRange(Chunker.HEADER_BYTES, chunk.size))

        var message = pending[prefix]
        val previous = message?.parts?.get(index)
        // A different total or different data for the same slot means two messages are mixed up.
        if (message != null && (message.total != total || (previous != null && previous != data))) {
            drop(prefix)
            message = null
        } else if (previous != null) {
            return null
        }
        if (data.size > maxBytes) return null
        val target = message ?: Pending(total, nowMs).also { pending[prefix] = it }
        target.parts[index] = data
        target.bytes += data.size
        bufferedBytes += data.size

        // Make room by dropping the oldest other message, then this one if it alone is too big.
        while (bufferedBytes > maxBytes) {
            drop(pending.keys.firstOrNull { it != prefix } ?: prefix)
        }
        if (pending[prefix] !== target || target.parts.size < total) return null
        val whole = ByteWriter(target.bytes)
        for (part in 0 until total) whole.bytes(target.parts.getValue(part))
        drop(prefix)
        return whole.toByteArray()
    }

    private fun expire(nowMs: Long) {
        pending.filterValues { nowMs - it.startedMs >= timeoutMs }.keys.toList().forEach(::drop)
    }

    private fun drop(prefix: Int) {
        pending.remove(prefix)?.let { bufferedBytes -= it.bytes }
    }
}
