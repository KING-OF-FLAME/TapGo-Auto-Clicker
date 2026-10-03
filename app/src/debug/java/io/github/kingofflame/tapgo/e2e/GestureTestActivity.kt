package io.github.kingofflame.tapgo.e2e

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.atomic.AtomicInteger

/**
 * Debug-only screen used by the end-to-end gesture tests: a counting button, a long-press button,
 * a multi-touch pad that records the most fingers seen at once, and a long scroll area.
 */
class GestureTestActivity : Activity() {
    lateinit var button: Button
        private set
    lateinit var holdButton: Button
        private set
    lateinit var multiPad: View
        private set
    lateinit var scrollView: ScrollView
        private set

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        button = Button(this).apply {
            text = "Tap target"
            setOnClickListener { clicks.incrementAndGet() }
        }
        holdButton = Button(this).apply {
            text = "Hold target"
            setOnLongClickListener {
                longClicks.incrementAndGet()
                true
            }
        }
        multiPad = View(this).apply {
            setBackgroundColor(Color.rgb(200, 230, 255))
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_POINTER_DOWN || e.actionMasked == MotionEvent.ACTION_DOWN) {
                    maxPointers.accumulateAndGet(e.pointerCount) { a, b -> maxOf(a, b) }
                }
                true
            }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(holdButton, LinearLayout.LayoutParams(0, dp(110), 1f))
            addView(multiPad, LinearLayout.LayoutParams(0, dp(110), 1f).apply { leftMargin = dp(8) })
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            repeat(200) { i ->
                addView(TextView(context).apply {
                    text = "Row $i"
                    textSize = 20f
                    setPadding(24, 24, 24, 24)
                    setBackgroundColor(if (i % 2 == 0) Color.WHITE else Color.LTGRAY)
                })
            }
        }
        scrollView = ScrollView(this).apply { addView(list) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(8), dp(80), dp(8), 0)
            addView(button, LinearLayout.LayoutParams(dp(220), dp(110)))
            addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            addView(scrollView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(8) })
        }
        setContentView(root)
    }

    companion object {
        val clicks = AtomicInteger(0)
        val longClicks = AtomicInteger(0)
        val maxPointers = AtomicInteger(0)

        fun reset() {
            clicks.set(0)
            longClicks.set(0)
            maxPointers.set(0)
        }
    }
}
