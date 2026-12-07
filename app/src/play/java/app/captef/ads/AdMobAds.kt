package app.captef.ads

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.widget.FrameLayout
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import app.captef.Ads
import app.captef.BuildConfig
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AdMob for the Google Play build. Consent (Google UMP) is gathered first; ads are initialised and
 * requested only when consent allows it. Every failure (offline, no fill, no consent) just means
 * no ad: nothing here may block or crash the app.
 */
class AdMobAds(private val app: Application) : Ads {
    private var activity = WeakReference<Activity>(null)
    private var resumed = false
    private val consentStarted = AtomicBoolean(false)
    private val initStarted = AtomicBoolean(false)

    /** Compose state: the banner appears once the SDK is ready. */
    private var ready by mutableStateOf(false)
    private var privacyRequired by mutableStateOf(false)

    private var interstitial: InterstitialAd? = null
    private var loadingInterstitial = false
    /** The first full-screen ad comes no sooner than [INTERSTITIAL_GAP_MS] after start. */
    private var lastInterstitial = SystemClock.elapsedRealtime()

    init {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) {
                activity = WeakReference(a); resumed = true
                if (consentStarted.compareAndSet(false, true)) gatherConsent(a)
            }
            override fun onActivityPaused(a: Activity) { if (activity.get() === a) resumed = false }
            override fun onActivityDestroyed(a: Activity) { if (activity.get() === a) activity = WeakReference(null) }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
        })
    }

    private fun consent(): ConsentInformation = UserMessagingPlatform.getConsentInformation(app)

    private fun gatherConsent(a: Activity) = safe {
        val info = consent()
        info.requestConsentInfoUpdate(a, ConsentRequestParameters.Builder().build(), {
            safe {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(a) { err ->
                    if (err != null) Log.w(TAG, "consent form: ${err.message}")
                    afterConsent()
                }
            }
        }, { err ->
            // Offline or misconfigured: fall back to the choice saved last time, if any.
            Log.w(TAG, "consent update: ${err.message}")
            afterConsent()
        })
        // A choice made in an earlier session lets ads start right away.
        if (info.canRequestAds()) startAds()
    }

    private fun afterConsent() = safe {
        val info = consent()
        privacyRequired = info.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        if (info.canRequestAds()) startAds()
    }

    private fun startAds() {
        if (!initStarted.compareAndSet(false, true)) return
        Thread {
            safe {
                MobileAds.initialize(app) {
                    ready = true
                    loadInterstitial()
                }
            }
        }.start()
    }

    private fun loadInterstitial() = safe {
        if (!ready || interstitial != null || loadingInterstitial) return@safe
        loadingInterstitial = true
        InterstitialAd.load(app, BuildConfig.ADMOB_INTERSTITIAL_ID, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad; loadingInterstitial = false }
            override fun onAdFailedToLoad(error: LoadAdError) { interstitial = null; loadingInterstitial = false }
        })
    }

    override fun onNaturalBreak() = safe {
        val ad = interstitial
        val a = activity.get()
        val now = SystemClock.elapsedRealtime()
        if (ad == null) { loadInterstitial(); return@safe }
        if (a == null || !resumed || now - lastInterstitial < INTERSTITIAL_GAP_MS) return@safe
        interstitial = null
        lastInterstitial = now
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { lastInterstitial = SystemClock.elapsedRealtime(); loadInterstitial() }
            override fun onAdFailedToShowFullScreenContent(e: com.google.android.gms.ads.AdError) { loadInterstitial() }
        }
        ad.show(a)
    }

    override val privacyOptionsRequired: Boolean get() = privacyRequired

    override fun showPrivacyOptions() = safe {
        val a = activity.get() ?: return@safe
        UserMessagingPlatform.showPrivacyOptionsForm(a) { err ->
            if (err != null) Log.w(TAG, "privacy options: ${err.message}")
            afterConsent()
        }
    }

    @Composable
    override fun Banner(modifier: Modifier) {
        if (!ready) return
        BoxWithConstraints(modifier.fillMaxWidth()) {
            val width = maxWidth.value.toInt()
            if (width <= 0) return@BoxWithConstraints
            key(width) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth(),
                    factory = { ctx ->
                        AdView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
                            setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(ctx, width))
                            adUnitId = BuildConfig.ADMOB_BANNER_ID
                            adListener = object : AdListener() {
                                override fun onAdFailedToLoad(error: LoadAdError) { Log.i(TAG, "banner: ${error.message}") }
                            }
                            safe { loadAd(AdRequest.Builder().build()) }
                        }
                    },
                    onRelease = { it.destroy() },
                )
            }
        }
    }

    private inline fun safe(block: () -> Unit) {
        try { block() } catch (e: Throwable) { Log.w(TAG, "ads disabled: ${e.message}") }
    }

    private companion object {
        const val TAG = "CapTefAds"
        const val INTERSTITIAL_GAP_MS = 4 * 60_000L
    }
}
