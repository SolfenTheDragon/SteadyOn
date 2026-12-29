package dev.steadyon.ui

import androidx.compose.ui.window.ComposeUIViewController
import dev.steadyon.data.IosDevice
import dev.steadyon.data.IosWatchLink
import dev.steadyon.data.Repository
import dev.steadyon.data.SyncCheckActions
import dev.steadyon.data.openIosDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import platform.UIKit.UIViewController

/** Everything the iPhone app needs from Swift: create one at launch and show its screen. */
class IosApp {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repository = Repository(openIosDatabase(), IosDevice)
    private val watchLink = IosWatchLink(repository, scope)

    init {
        watchLink.activate()
    }

    fun viewController(): UIViewController = ComposeUIViewController {
        SyncCheck(repository, SyncCheckActions(repository, IosDevice)) { action ->
            scope.launch {
                action()
                watchLink.publish()
            }
        }
    }
}
