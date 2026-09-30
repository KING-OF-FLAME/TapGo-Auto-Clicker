package io.github.kingofflame.tapgo.ads

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.core.ads.AdSurface

private data class NativeColors(val surface: Int, val onSurface: Int, val muted: Int, val accent: Int, val onAccent: Int, val outline: Int)

/**
 * Native Advanced ad styled as a clearly labelled card ("Ad" badge + AdChoices).
 * Shown only where [io.github.kingofflame.tapgo.core.ads.AdPolicy] allows banners for [surface].
 */
@Composable
fun NativeAdCard(surface: AdSurface, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current ?: return
    if (!rememberAdAllowed(container, surface)) return
    val unitId = container.ads.nativeUnitId
    if (unitId.isBlank()) return

    val context = LocalContext.current
    var nativeAd by remember { mutableStateOf<NativeAd?>(null) }
    DisposableEffect(unitId) {
        var disposed = false
        val loader = AdLoader.Builder(context, unitId)
            .forNativeAd { ad ->
                if (disposed) {
                    ad.destroy()
                } else {
                    nativeAd?.destroy()
                    nativeAd = ad
                }
            }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) = Unit
            })
            .withNativeAdOptions(
                NativeAdOptions.Builder().setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT).build(),
            )
            .build()
        loader.loadAd(AdRequest.Builder().build())
        onDispose {
            disposed = true
            nativeAd?.destroy()
            nativeAd = null
        }
    }

    val ad = nativeAd ?: return
    val scheme = MaterialTheme.colorScheme
    val colors = NativeColors(
        surface = scheme.surfaceContainerLow.toArgb(),
        onSurface = scheme.onSurface.toArgb(),
        muted = scheme.onSurfaceVariant.toArgb(),
        accent = scheme.primary.toArgb(),
        onAccent = scheme.onPrimary.toArgb(),
        outline = scheme.outlineVariant.toArgb(),
    )
    AndroidView(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        factory = { ctx -> NativeAdHolder(ctx, colors).adView },
        update = { view -> (view.tag as NativeAdHolder).bind(ad) },
    )
}

private class NativeAdHolder(context: Context, colors: NativeColors) {
    private fun dp(v: Int, ctx: Context) = (v * ctx.resources.displayMetrics.density).toInt()

    val adView = NativeAdView(context)
    private val headline = TextView(context)
    private val advertiser = TextView(context)
    private val body = TextView(context)
    private val icon = ImageView(context)
    private val media = MediaView(context)
    private val cta = Button(context)

    init {
        adView.tag = this
        val pad = dp(14, context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = dp(16, context).toFloat()
                setColor(colors.surface)
                setStroke(dp(1, context), colors.outline)
            }
        }
        val badge = TextView(context).apply {
            text = "Ad"
            setTextColor(colors.onAccent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6, context), dp(1, context), dp(6, context), dp(1, context))
            background = GradientDrawable().apply {
                cornerRadius = dp(4, context).toFloat()
                setColor(colors.accent)
            }
        }
        headline.apply {
            setTextColor(colors.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        advertiser.apply {
            setTextColor(colors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
        }
        val titles = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(headline)
            addView(advertiser)
        }
        val iconSize = dp(40, context)
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(badge)
            addView(icon, LinearLayout.LayoutParams(iconSize, iconSize).apply { marginStart = dp(10, context); marginEnd = dp(10, context) })
            addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(24, context) })
        }
        body.apply {
            setTextColor(colors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        cta.apply {
            isAllCaps = false
            setTextColor(colors.onAccent)
            backgroundTintList = ColorStateList.valueOf(colors.accent)
        }
        root.addView(header)
        root.addView(body, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8, context) })
        root.addView(media, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(160, context)).apply { topMargin = dp(10, context) })
        root.addView(cta, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10, context) })
        adView.addView(root)

        adView.headlineView = headline
        adView.advertiserView = advertiser
        adView.bodyView = body
        adView.iconView = icon
        adView.mediaView = media
        adView.callToActionView = cta
    }

    fun bind(ad: NativeAd) {
        headline.text = ad.headline
        advertiser.text = ad.advertiser.orEmpty()
        advertiser.visibility = if (ad.advertiser.isNullOrBlank()) View.GONE else View.VISIBLE
        body.text = ad.body.orEmpty()
        body.visibility = if (ad.body.isNullOrBlank()) View.GONE else View.VISIBLE
        icon.setImageDrawable(ad.icon?.drawable)
        icon.visibility = if (ad.icon == null) View.GONE else View.VISIBLE
        ad.mediaContent?.let { media.mediaContent = it }
        media.visibility = if (ad.mediaContent == null) View.GONE else View.VISIBLE
        cta.text = ad.callToAction ?: "Open"
        cta.visibility = if (ad.callToAction.isNullOrBlank()) View.INVISIBLE else View.VISIBLE
        adView.setNativeAd(ad)
    }
}
