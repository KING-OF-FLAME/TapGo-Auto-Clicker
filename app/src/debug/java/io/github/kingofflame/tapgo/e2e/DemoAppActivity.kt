package io.github.kingofflame.tapgo.e2e

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.atomic.AtomicInteger

/**
 * Debug-only sample app used as the "other app" behind TapGo's floating controls in store
 * screenshots and tests. It is clearly labelled as a sample and is not part of release builds.
 */
class DemoAppActivity : Activity() {
    lateinit var collect: Button
        private set
    lateinit var buttonA: Button
        private set
    lateinit var buttonB: Button
        private set
    lateinit var feed: ScrollView
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        fun pill(color: Int) = GradientDrawable().apply { cornerRadius = dp(28).toFloat(); setColor(color) }
        fun gameButton(label: String, color: Int) = Button(this).apply {
            text = label
            textSize = 22f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            background = pill(color)
            setOnClickListener { taps.incrementAndGet() }
        }

        val title = TextView(this).apply {
            text = "Sample app"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(30, 27, 37))
        }
        val subtitle = TextView(this).apply {
            text = "A demo screen for trying TapGo"
            textSize = 15f
            setTextColor(Color.rgb(110, 105, 120))
        }
        collect = gameButton("Collect reward", Color.rgb(255, 90, 54))
        buttonA = gameButton("A", Color.rgb(124, 92, 255))
        buttonB = gameButton("B", Color.rgb(46, 196, 182))
        val pair = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(buttonA, LinearLayout.LayoutParams(0, dp(96), 1f).apply { rightMargin = dp(8) })
            addView(buttonB, LinearLayout.LayoutParams(0, dp(96), 1f).apply { leftMargin = dp(8) })
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val titles = listOf("Daily check-in", "Weekly challenge", "Bonus round", "Streak reward", "Mystery box", "Level up", "Friends bonus", "Event pass")
            repeat(40) { i ->
                addView(
                    TextView(context).apply {
                        text = "${titles[i % titles.size]}  ·  +${(i % 5 + 1) * 10} coins"
                        textSize = 17f
                        setTextColor(Color.rgb(30, 27, 37))
                        setPadding(dp(18), dp(18), dp(18), dp(18))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(16).toFloat()
                            setColor(if (i % 2 == 0) Color.rgb(255, 255, 255) else Color.rgb(246, 242, 255))
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) },
                )
            }
        }
        feed = ScrollView(this).apply { addView(list) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(251, 247, 244))
            setPadding(dp(20), dp(56), dp(20), 0)
            gravity = Gravity.CENTER_HORIZONTAL
            addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(subtitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(20) })
            addView(collect, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(84)).apply { bottomMargin = dp(16) })
            addView(pair, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(20) })
            addView(feed, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(root)
    }

    companion object {
        val taps = AtomicInteger(0)
    }
}
