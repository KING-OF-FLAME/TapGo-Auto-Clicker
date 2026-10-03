package io.github.kingofflame.tapgo.core.engine

import io.github.kingofflame.tapgo.core.model.NormalizedPoint

/** Real pixel size of the display in its current orientation. */
data class ScreenSize(val widthPx: Int, val heightPx: Int) {
    val isValid: Boolean get() = widthPx > 0 && heightPx > 0

    fun toPixelX(fraction: Float): Float = (fraction.coerceIn(0f, 1f) * (widthPx - 1).coerceAtLeast(0))
    fun toPixelY(fraction: Float): Float = (fraction.coerceIn(0f, 1f) * (heightPx - 1).coerceAtLeast(0))

    fun toNormalized(xPx: Float, yPx: Float): NormalizedPoint = NormalizedPoint(
        x = if (widthPx <= 1) 0f else (xPx / (widthPx - 1)).coerceIn(0f, 1f),
        y = if (heightPx <= 1) 0f else (yPx / (heightPx - 1)).coerceIn(0f, 1f),
    )
}

/** A gesture in absolute screen pixels, ready for AccessibilityService.dispatchGesture. */
sealed interface PixelGesture {
    val totalDurationMs: Long

    data class Press(val x: Float, val y: Float, val durationMs: Long) : PixelGesture {
        override val totalDurationMs: Long get() = durationMs
    }

    data class DoublePress(val x: Float, val y: Float, val durationMs: Long, val gapMs: Long) : PixelGesture {
        override val totalDurationMs: Long get() = durationMs * 2 + gapMs
    }

    /** Several fingers pressing at the same time for [durationMs]. */
    data class MultiPress(val points: List<Pair<Float, Float>>, val durationMs: Long) : PixelGesture {
        override val totalDurationMs: Long get() = durationMs
    }

    data class Stroke(
        val startX: Float,
        val startY: Float,
        val endX: Float,
        val endY: Float,
        val durationMs: Long,
    ) : PixelGesture {
        override val totalDurationMs: Long get() = durationMs
    }
}

enum class DispatchResult {
    /** The system performed the gesture. */
    Completed,

    /** The system cancelled the gesture (e.g. the user touched the screen). */
    Cancelled,

    /** The gesture could not be submitted at all — typically the service is no longer connected. */
    Rejected,

    /** This device can't perform the gesture, e.g. more simultaneous fingers than it supports. */
    Unsupported,
}

/** Boundary between the platform-independent engine and the Android AccessibilityService. */
interface GestureDispatcher {
    fun screenSize(): ScreenSize

    suspend fun dispatch(gesture: PixelGesture): DispatchResult
}
