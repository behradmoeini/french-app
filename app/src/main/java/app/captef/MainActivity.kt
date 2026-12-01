package app.captef

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CapTefApp).container
        setContent { CapTefApp(container) }
    }

    override fun onStop() {
        super.onStop()
        (application as CapTefApp).container.store.saveNow()
    }
}
