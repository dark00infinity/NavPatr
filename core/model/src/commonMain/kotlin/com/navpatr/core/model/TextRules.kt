package com.navpatr.core.model

/** Shared limits for short, single-line text. */
object TextRules {
    // Direction overrides can make text read differently from what was typed.
    private val directionControls = ('‪'..'‮') + ('⁦'..'⁩')

    /**
     * Removes line breaks and direction overrides, then cuts to [max] characters and [maxBytes] of
     * UTF-8 without splitting a character.
     */
    fun limitLine(
        text: String,
        max: Int,
        maxBytes: Int = Int.MAX_VALUE,
    ): String {
        val clean = text.filterNot { it.isISOControl() || it in directionControls }
        var end = clean.length.coerceAtMost(max)
        if (end in 1 until clean.length && clean[end - 1].isHighSurrogate()) end -= 1
        while (end > 0 && clean.substring(0, end).encodeToByteArray().size > maxBytes) {
            end -= if (end > 1 && clean[end - 1].isLowSurrogate()) 2 else 1
        }
        return clean.substring(0, end)
    }
}
