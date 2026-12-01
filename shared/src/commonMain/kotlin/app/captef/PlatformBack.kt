package app.captef

import androidx.compose.runtime.Composable

/** The system back gesture (Android); iOS has none, screens use their own back buttons. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)
