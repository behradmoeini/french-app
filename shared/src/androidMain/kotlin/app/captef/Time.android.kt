package app.captef

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import java.util.TimeZone

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun utcOffsetMillis(atMs: Long): Long = TimeZone.getDefault().getOffset(atMs).toLong()

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)
