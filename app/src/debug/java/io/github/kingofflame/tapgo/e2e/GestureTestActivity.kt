package io.github.kingofflame.tapgo.e2e

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.atomic.AtomicInteger

/** Debug-only screen with a counting button and a long scroll area, used by GestureEndToEndTest. */
class GestureTestActivity : Activity() {
    lateinit var button: Button
        private set
    lateinit var scrollView: ScrollView
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        button = Button(this).apply {
            text = "Tap target"
            setOnClickListener { clicks.incrementAndGet() }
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
            setPadding(0, (80 * density).toInt(), 0, 0)
            addView(button, LinearLayout.LayoutParams((220 * density).toInt(), (120 * density).toInt()))
            addView(scrollView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(root)
    }

    companion object {
        val clicks = AtomicInteger(0)
    }
}
