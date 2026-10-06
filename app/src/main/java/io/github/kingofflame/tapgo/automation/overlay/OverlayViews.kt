package io.github.kingofflame.tapgo.automation.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

internal fun Context.dp(value: Float): Float = value * resources.displayMetrics.density
internal fun Context.dpInt(value: Int): Int = (value * resources.displayMetrics.density).toInt()

/** Numbered crosshair marker. The centre of the view is the exact point that will be tapped. */
@SuppressLint("ViewConstructor")
internal class TargetMarkerView(
    context: Context,
    var label: String,
    private val accent: Int,
) : View(context) {

    var markerEnabled: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    var passive: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /** The step this marker belongs to is the one running right now. */
    var active: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dp(3f)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dp(1.5f)
        color = Color.WHITE
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = context.dp(13f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        ring.strokeWidth = context.dp(if (active) 5f else 3f)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - ring.strokeWidth
        val alpha = when {
            active -> 255
            !markerEnabled -> 90
            passive -> 170
            else -> 255
        }
        fill.color = if (active) Color.WHITE else accent
        fill.alpha = if (active) 110 else alpha * 45 / 255
        canvas.drawCircle(cx, cy, r, fill)
        ring.color = if (active) Color.WHITE else accent
        ring.alpha = alpha
        canvas.drawCircle(cx, cy, r, ring)
        // Crosshair ticks
        cross.alpha = alpha
        val tick = r * 0.35f
        canvas.drawLine(cx - r, cy, cx - r + tick, cy, cross)
        canvas.drawLine(cx + r - tick, cy, cx + r, cy, cross)
        canvas.drawLine(cx, cy - r, cx, cy - r + tick, cross)
        canvas.drawLine(cx, cy + r - tick, cx, cy + r, cross)
        // Label badge
        fill.color = accent
        fill.alpha = alpha
        canvas.drawCircle(cx, cy, r * if (active) 0.55f else 0.42f, fill)
        text.alpha = alpha
        canvas.drawText(label, cx, cy - (text.descent() + text.ascent()) / 2f, text)
    }
}

/** Full-screen, non-touchable layer that draws swipe paths between their handles. */
internal class SwipeLinesView(context: Context) : View(context) {
    data class Line(
        val sx: Float,
        val sy: Float,
        val ex: Float,
        val ey: Float,
        val enabled: Boolean,
        val active: Boolean = false,
    )

    var lines: List<Line> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    var lineColor: Int = Color.CYAN

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dp(4f)
        strokeCap = Paint.Cap.ROUND
    }
    private val head = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val arrow = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = context.dp(16f)
        lines.forEach { line ->
            val a = if (line.enabled || line.active) 220 else 80
            val color = if (line.active) Color.WHITE else lineColor
            paint.color = color
            paint.alpha = a
            paint.strokeWidth = context.dp(if (line.active) 6f else 4f)
            head.color = color
            head.alpha = a
            canvas.drawLine(line.sx, line.sy, line.ex, line.ey, paint)
            val angle = atan2(line.ey - line.sy, line.ex - line.sx)
            arrow.reset()
            arrow.moveTo(line.ex, line.ey)
            arrow.lineTo(
                (line.ex - size * cos(angle - 0.45)).toFloat(),
                (line.ey - size * sin(angle - 0.45)).toFloat(),
            )
            arrow.lineTo(
                (line.ex - size * cos(angle + 0.45)).toFloat(),
                (line.ey - size * sin(angle + 0.45)).toFloat(),
            )
            arrow.close()
            canvas.drawPath(arrow, head)
        }
    }
}
