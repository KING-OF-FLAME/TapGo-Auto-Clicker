package io.github.kingofflame.tapgo.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import io.github.kingofflame.tapgo.core.engine.DispatchResult
import io.github.kingofflame.tapgo.core.engine.GestureDispatcher
import io.github.kingofflame.tapgo.core.engine.PixelGesture
import io.github.kingofflame.tapgo.core.engine.ScreenSize
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Performs engine gestures with [AccessibilityService.dispatchGesture]. Main thread only. */
class AccessibilityGestureDispatcher(private val service: AccessibilityService) : GestureDispatcher {

    override fun screenSize(): ScreenSize = ScreenMetrics.current(service)

    override suspend fun dispatch(gesture: PixelGesture): DispatchResult {
        if (gesture is PixelGesture.MultiPress && gesture.points.size > maxFingers()) return DispatchResult.Unsupported
        val description = try {
            build(gesture)
        } catch (e: IllegalArgumentException) {
            return DispatchResult.Cancelled
        } catch (e: IllegalStateException) {
            return DispatchResult.Cancelled
        }
        return suspendCancellableCoroutine { cont ->
            val callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(DispatchResult.Completed)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(DispatchResult.Cancelled)
                }
            }
            val accepted = try {
                service.dispatchGesture(description, callback, null)
            } catch (e: RuntimeException) {
                false
            }
            if (!accepted && cont.isActive) cont.resume(DispatchResult.Rejected)
        }
    }

    private fun build(gesture: PixelGesture): GestureDescription {
        val builder = GestureDescription.Builder()
        when (gesture) {
            is PixelGesture.Press -> builder.addStroke(
                GestureDescription.StrokeDescription(point(gesture.x, gesture.y), 0, gesture.durationMs),
            )
            is PixelGesture.DoublePress -> {
                builder.addStroke(GestureDescription.StrokeDescription(point(gesture.x, gesture.y), 0, gesture.durationMs))
                builder.addStroke(
                    GestureDescription.StrokeDescription(
                        point(gesture.x, gesture.y),
                        gesture.durationMs + gesture.gapMs,
                        gesture.durationMs,
                    ),
                )
            }
            is PixelGesture.MultiPress -> gesture.points.forEach { (x, y) ->
                builder.addStroke(GestureDescription.StrokeDescription(point(x, y), 0, gesture.durationMs))
            }
            is PixelGesture.Stroke -> {
                val path = Path().apply {
                    moveTo(gesture.startX, gesture.startY)
                    lineTo(gesture.endX, gesture.endY)
                }
                builder.addStroke(GestureDescription.StrokeDescription(path, 0, gesture.durationMs))
            }
        }
        return builder.build()
    }

    private fun point(x: Float, y: Float) = Path().apply { moveTo(x, y) }

    companion object {
        /** Simultaneous strokes this device's accessibility gesture API accepts (10 on most phones). */
        fun maxFingers(): Int = GestureDescription.getMaxStrokeCount()
    }
}
