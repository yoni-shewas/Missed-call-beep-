package com.pingback.core.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.pingback.core.model.AdState

/**
 * Policy-conscious anchored adaptive banner slot.
 * Collapses cleanly to 0dp when Pro is unlocked, consent is not granted,
 * release ad IDs are unconfigured, offline, or when an ad fails to load.
 */
@Composable
fun PingBackAdaptiveBanner(
    adState: AdState,
    bannerAdUnitId: String,
    isProUnlocked: Boolean,
    modifier: Modifier = Modifier,
) {
    if (isProUnlocked || !adState.isBannerConfigured || !adState.canRequestAds || !adState.isSdkInitialized) {
        return
    }
    if (bannerAdUnitId.isBlank()) return

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val widthDp = LocalConfiguration.current.screenWidthDp.coerceAtLeast(320) - 40
    var loaded by remember(bannerAdUnitId, widthDp) { mutableStateOf(false) }

    val adView = remember(bannerAdUnitId, widthDp) {
        AdView(context).apply {
            val adSize = if (activity != null) {
                AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, widthDp)
            } else {
                AdSize.BANNER
            }
            setAdSize(adSize)
            adUnitId = bannerAdUnitId
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    loaded = true
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loaded = false
                }
            }
            loadAd(AdRequest.Builder().build())
        }
    }

    DisposableEffect(adView) {
        onDispose { adView.destroy() }
    }

    if (loaded) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "SPONSORED",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(bottom = 4.dp),
            )
            AndroidView(factory = { adView })
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
