package dev.steadyon.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import dev.steadyon.data.IosDevice
import dev.steadyon.data.IosWatchLink
import dev.steadyon.data.Repository
import dev.steadyon.data.openIosDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import platform.UIKit.UIViewController

/** Everything the iPhone app needs from Swift: create one at launch, show its screen and report when it opens. */
class IosApp {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repository = Repository(openIosDatabase(), IosDevice)
    private val watchLink = IosWatchLink(repository, scope)
    private var openCraving by mutableStateOf(0)
    private val alerts = IosAlerts(repository, scope) { openCraving++ }
    private var controller: UIViewController? = null
    private val model = AppModel(repository, IosDevice, IosPhonePlatform({ controller }, ::onDataChanged, alerts::requestPermission), scope)

    init {
        alerts.attach()
        watchLink.activate()
    }

    fun viewController(): UIViewController = ComposeUIViewController { App(model, openCraving) }.also { controller = it }

    /** The date may have changed since the last snapshot. */
    fun onOpened() {
        alerts.countIgnored()
        scope.launch { onDataChanged() }
    }

    private suspend fun onDataChanged() {
        alerts.reschedule()
        watchLink.publish()
    }
}
