package app.captef

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Advertising, provided by the platform. Only the Google Play build on Android shows ads; iOS and
 * the sideloaded Android build use [NoAds]. Ads must never block the app: every call is safe
 * offline and before consent, and simply does nothing then.
 */
interface Ads {
    /** A banner for menu-type screens (home, course map, lists); takes no space when no ad is shown. */
    @Composable
    fun Banner(modifier: Modifier)

    /**
     * Called after a lesson, review or simulator screen has been dismissed and the learner is back
     * on a menu. May show a full-screen ad (rate-limited); never called during an exercise.
     */
    fun onNaturalBreak()

    /** True when the consent rules require a "privacy options" entry in settings (read in composition). */
    val privacyOptionsRequired: Boolean

    /** Opens the consent form again so the learner can change their choice. */
    fun showPrivacyOptions()
}

object NoAds : Ads {
    @Composable
    override fun Banner(modifier: Modifier) {}
    override fun onNaturalBreak() {}
    override val privacyOptionsRequired: Boolean get() = false
    override fun showPrivacyOptions() {}
}
