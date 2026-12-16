package com.luma.app

import androidx.lifecycle.Lifecycle
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAd
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAdEventCallback
import com.luma.core.ui.ads.AdResult
import com.luma.core.ui.ads.RewardedAds
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// Google sample IDs for both placements. Never use a publisher's live inventory for testing.
private const val TEST_APP_ID = "ca-app-pub-3940256099942544~3347511713"
private const val TEST_REWARDED_ID = "ca-app-pub-3940256099942544/5224354917"

internal class GoogleRewardedAds(activity: MainActivity) : RewardedAds {
    private val host = WeakReference(activity)
    private val application = activity.application

    override suspend fun play(): AdResult {
        val ad = withTimeoutOrNull(20_000L) {
            withContext(Dispatchers.IO) {
                if (!MobileAds.isInitialized) {
                    MobileAds.initialize(application, InitializationConfig.Builder(TEST_APP_ID).build())
                }
            }
            load()
        } ?: return AdResult.UNAVAILABLE
        try {
            val activity = host.get() ?: return AdResult.UNAVAILABLE
            if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return AdResult.UNAVAILABLE
            return suspendCancellableCoroutine { continuation ->
                val earned = AtomicBoolean(false)
                val finished = AtomicBoolean(false)
                fun finish(result: AdResult) {
                    if (finished.compareAndSet(false, true)) continuation.resume(result)
                }
                ad.adEventCallback = object : RewardedAdEventCallback {
                    override fun onAdDismissedFullScreenContent() {
                        finish(if (earned.get()) AdResult.EARNED else AdResult.SKIPPED)
                    }

                    override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                        finish(AdResult.UNAVAILABLE)
                    }
                }
                ad.show(activity) { earned.set(true) }
            }
        } finally {
            ad.destroy()
        }
    }

    private suspend fun load(): RewardedAd? = suspendCancellableCoroutine { continuation ->
        RewardedAd.load(AdRequest.Builder(TEST_REWARDED_ID).build(), object : AdLoadCallback<RewardedAd> {
            override fun onAdLoaded(ad: RewardedAd) {
                continuation.resume(ad) { _, unused, _ -> unused?.destroy() }
            }

            override fun onAdFailedToLoad(adError: LoadAdError) {
                continuation.resume(null)
            }
        })
    }
}
