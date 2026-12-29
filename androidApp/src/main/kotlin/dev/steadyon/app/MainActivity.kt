package dev.steadyon.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.steadyon.data.SyncCheckActions
import dev.steadyon.ui.SyncCheck
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SteadyOnApplication
        val actions = SyncCheckActions(app.repository, AndroidDevice)
        setContent {
            SyncCheck(app.repository, actions) { action ->
                app.scope.launch {
                    action()
                    app.watchLink.publish()
                }
            }
        }
    }
}
