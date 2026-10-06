package io.github.kingofflame.tapgo.automation.overlay

import android.util.Log
import io.github.kingofflame.tapgo.core.engine.DispatchResult
import io.github.kingofflame.tapgo.core.engine.GestureDispatcher
import io.github.kingofflame.tapgo.core.engine.PixelGesture
import io.github.kingofflame.tapgo.core.engine.ScreenSize
import kotlinx.coroutines.delay

/**
 * Wraps the real dispatcher so TapGo's own windows never sit on top of a gesture. Apps that filter
 * obscured touches (common in dating, reading and payment apps) otherwise ignore the tap or scroll
 * even though Android reports it as performed. Main thread only.
 */
internal class OverlayAwareDispatcher(
    private val inner: GestureDispatcher,
    private val overlay: () -> OverlayController?,
) : GestureDispatcher {

    override fun screenSize(): ScreenSize = inner.screenSize()

    override suspend fun dispatch(gesture: PixelGesture): DispatchResult {
        val controller = overlay()
        try {
            // Window changes reach the input system on the next frame or two.
            val hidden = controller?.hideFor(gesture) == true
            if (hidden) delay(controller?.settleMsAfterHide() ?: WINDOW_SETTLE_MS)
            val result = inner.dispatch(gesture)
            Log.d(TAG, "$gesture hidden=$hidden -> $result")
            return result
        } finally {
            controller?.restoreAfterGesture()
        }
    }

    private companion object {
        const val TAG = "TapGo"
        const val WINDOW_SETTLE_MS = 48L
    }
}
