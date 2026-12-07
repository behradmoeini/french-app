package app.captef

import app.captef.i18n.tr
import android.app.Application
import app.captef.ads.AdMobAds
import app.captef.update.ReleaseInfo
import app.captef.update.Updater

/** The Google Play build: AdMob ads; updates come only from the store. */
object Flavor {
    fun ads(app: Application): Ads = AdMobAds(app)

    @Suppress("UNUSED_PARAMETER")
    suspend fun applyUpdate(app: Application, release: ReleaseInfo, updater: Updater, onProgress: (Float) -> Unit): String =
        tr("به‌روزرسانی‌ها از Google Play می‌آیند.", "Updates come from Google Play.", "更新通过 Google Play 提供。")
}
