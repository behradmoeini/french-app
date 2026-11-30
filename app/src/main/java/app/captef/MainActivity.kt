package app.captef

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import app.captef.ui.Root
import app.captef.ui.theme.CapTefTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CapTefApp).container
        setContent {
            CapTefTheme {
                CompositionLocalProvider(LocalApp provides container) { Root() }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (application as CapTefApp).container.store.saveNow()
    }
}
