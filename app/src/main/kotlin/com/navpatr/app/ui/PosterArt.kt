// Drawing coordinates on a fixed design grid.
@file:Suppress("MagicNumber")

package com.navpatr.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import com.navpatr.core.model.Patr
import com.navpatr.core.model.PatrRules
import com.navpatr.core.model.Stamp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Draws a poster. The screen and the shared image use the same code, so they always match.
 * Colours are fixed: a poster looks the same in light and dark mode.
 */
object PosterArt {
    const val INK = 0xFF181629.toInt()
    const val PANEL = 0xFF2A2542.toInt()
    const val LIME = 0xFFDCFF78.toInt()
    const val PAPER = 0xFFFFF7EE.toInt()
    const val MUTED = 0xFFCDC0DF.toInt()

    /** Width to height of the board of stamps. */
    const val BOARD_RATIO = 320f / 238f

    private const val RAIL_OPEN = 0xFF514664.toInt()
    private const val RAIL_DONE = 0xFF81709F.toInt()
    private const val EMPTY = 0xFF352D4D.toInt()

    fun color(stamp: Stamp): Int = when (stamp) {
        Stamp.Orbit -> 0xFFD9BAFF.toInt()
        Stamp.Spark -> 0xFFFFA78A.toInt()
        Stamp.Wave -> LIME
        Stamp.Grid -> 0xFF94E8EF.toInt()
        Stamp.Bloom -> 0xFFFF9BC7.toInt()
    }

    // x, y and tilt of the five places on a 320 by 238 board.
    private val places =
        listOf(
            Triple(98f, 78f, -14f),
            Triple(220f, 75f, 13f),
            Triple(228f, 153f, -11f),
            Triple(90f, 158f, 15f),
            Triple(158f, 115f, -4f),
        )

    fun board(
        canvas: Canvas,
        width: Float,
        height: Float,
        stamps: List<Stamp>,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = PANEL
        canvas.drawRoundRect(0f, 0f, width, height, width * 0.06f, width * 0.06f, paint)
        val scale = min(width / 320f, height / 238f)
        canvas.withTranslation((width - 320f * scale) / 2, (height - 238f * scale) / 2) {
            scale(scale, scale)
            rails(this, paint, done = stamps.size >= PatrRules.GOAL)
            places.forEachIndexed { index, (x, y, tilt) ->
                withTranslation(x, y) {
                    rotate(tilt)
                    tile(this, paint, stamps.getOrNull(index))
                }
            }
        }
    }

    private fun rails(
        canvas: Canvas,
        paint: Paint,
        done: Boolean,
    ) {
        val rail = if (done) RAIL_DONE else RAIL_OPEN
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = rail
        listOf(38f, 69f, 101f).forEach { canvas.drawCircle(160f, 116f, it, paint) }
        canvas.drawLine(20f, 116f, 300f, 116f, paint)
        canvas.drawLine(160f, 15f, 160f, 218f, paint)
        paint.style = Paint.Style.FILL
        repeat(18) { dot ->
            val angle = dot * Math.PI * 2 / 18
            paint.color = if (done) color(Stamp.entries[dot % Stamp.entries.size]) else rail
            val radius = if (dot % 3 == 0) 2.8f else 1.5f
            canvas.drawCircle((160 + cos(angle) * 126).toFloat(), (116 + sin(angle) * 98).toFloat(), radius, paint)
        }
    }

    private fun tile(
        canvas: Canvas,
        paint: Paint,
        stamp: Stamp?,
    ) {
        val box = RectF(-33f, -33f, 33f, 33f)
        paint.style = Paint.Style.FILL
        paint.color = stamp?.let(::color) ?: EMPTY
        canvas.drawRoundRect(box, 15f, 15f, paint)
        paint.style = Paint.Style.STROKE
        if (stamp == null) {
            paint.strokeWidth = 1.3f
            paint.color = RAIL_DONE
            canvas.drawRoundRect(box, 15f, 15f, paint)
            canvas.drawLine(-6f, 0f, 6f, 0f, paint)
            canvas.drawLine(0f, -6f, 0f, 6f, paint)
        } else {
            canvas.withSave { shape(this, paint, stamp) }
        }
    }

    /** The mark itself, centred on the origin and about 38 units wide. */
    fun shape(
        canvas: Canvas,
        paint: Paint,
        stamp: Stamp,
    ) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = INK
        when (stamp) {
            Stamp.Orbit ->
                repeat(3) {
                    canvas.drawOval(-19f, -8f, 19f, 8f, paint)
                    canvas.rotate(60f)
                }

            Stamp.Spark ->
                repeat(4) {
                    canvas.drawLine(-17f, 0f, 17f, 0f, paint)
                    canvas.rotate(45f)
                }

            Stamp.Wave ->
                listOf(-10f, 0f, 10f).forEach { y ->
                    val wave = Path()
                    wave.moveTo(-19f, y)
                    wave.cubicTo(-9f, y - 13, 9f, y + 13, 19f, y)
                    canvas.drawPath(wave, paint)
                }

            Stamp.Grid ->
                listOf(-10f, 0f, 10f).forEach { at ->
                    canvas.drawLine(at, -17f, at, 17f, paint)
                    canvas.drawLine(-17f, at, 17f, at, paint)
                }

            Stamp.Bloom ->
                repeat(6) {
                    canvas.drawOval(-5f, -19f, 5f, -3f, paint)
                    canvas.rotate(60f)
                }
        }
    }

    /** The shareable image: title, stamps and lines. Names are deliberately left off. */
    fun image(patr: Patr): Bitmap {
        val bitmap = createBitmap(1080, 1350)
        val canvas = Canvas(bitmap)
        canvas.drawColor(INK)
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
        text.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        text.color = LIME
        text.textSize = 34f
        canvas.drawText("NAVPATR / PATR DROP", 65f, 104f, text)
        text.color = PAPER
        text.textSize = 76f
        canvas.drawText(fit(patr.title, text, 950f), 65f, 205f, text)
        canvas.withTranslation(65f, 250f) { board(this, 950f, 950f / BOARD_RATIO, patr.marks.map { it.stamp }) }
        text.textSize = 34f
        patr.marks.take(PatrRules.GOAL).forEachIndexed { index, mark ->
            val y = 1030f + index * 62f
            text.color = color(mark.stamp)
            canvas.drawCircle(76f, y - 12, 10f, text)
            text.color = PAPER
            canvas.drawText(fit(mark.line, text, 900f), 108f, y, text)
        }
        return bitmap
    }

    private fun fit(
        value: String,
        paint: TextPaint,
        width: Float,
    ): String = TextUtils.ellipsize(value, paint, width, TextUtils.TruncateAt.END).toString()
}
