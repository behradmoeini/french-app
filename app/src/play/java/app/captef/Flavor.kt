package app.captef

import android.app.Application
import app.captef.ads.AdMobAds
import app.captef.update.ReleaseInfo
import app.captef.update.Updater

/** The Google Play build: AdMob ads; updates come only from the store. */
object Flavor {
    fun ads(app: Application): Ads = AdMobAds(app)

    @Suppress("UNUSED_PARAMETER")
    suspend fun applyUpdate(app: Application, release: ReleaseInfo, updater: Updater, onProgress: (Float) -> Unit): String =
        "به‌روزرسانی‌ها از Google Play می‌آیند."
}
