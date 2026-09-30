package io.github.kingofflame.tapgo.automation

import android.content.Context
import android.graphics.Point
import android.os.Build
import android.view.WindowManager
import io.github.kingofflame.tapgo.core.engine.ScreenSize

/** Full physical display size in the current orientation, including system bars and cutouts. */
object ScreenMetrics {
    fun current(context: Context): ScreenSize {
        val wm = context.getSystemService(WindowManager::class.java) ?: return ScreenSize(0, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            ScreenSize(bounds.width(), bounds.height())
        } else {
            val point = Point()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealSize(point)
            ScreenSize(point.x, point.y)
        }
    }
}
