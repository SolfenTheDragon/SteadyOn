package dev.steadyon.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.steadyon.ui.App
import dev.steadyon.ui.AppModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val app get() = application as SteadyOnApplication
    private var openCraving by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model = AppModel(app.repository, AndroidDevice, AndroidPlatform(this), app.scope)
        // After rotation the same intent is delivered again and must not reopen the timer.
        if (savedInstanceState == null) handle(intent)
        setContent { App(model, openCraving) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        // The date may have changed since the last snapshot.
        app.scope.launch { app.onDataChanged() }
    }

    private fun handle(intent: Intent) {
        val alertId = intent.getStringExtra(AlertReceiver.EXTRA_ALERT) ?: return
        if (intent.getBooleanExtra(AlertReceiver.EXTRA_TIMER, false)) openCraving++
        app.scope.launch { AlertReceiver.answer(app, alertId) }
    }
}
