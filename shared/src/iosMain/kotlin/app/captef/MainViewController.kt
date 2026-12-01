package app.captef

import androidx.compose.ui.window.ComposeUIViewController
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController

private val container: AppContainer by lazy {
    AppContainer.create(IosPlatform()).also { c ->
        // `-demo` (used by the CI smoke test) skips onboarding so the home screen can be captured.
        if (NSProcessInfo.processInfo.arguments.contains("-demo")) {
            c.store.update { it.copy(settings = it.settings.copy(onboarded = true, name = "Sara")) }
        }
    }
}

/** Called from Swift: the whole app as one view controller. */
fun MainViewController(): UIViewController = ComposeUIViewController { CapTefApp(container) }
