package dev.steadyon.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import dev.steadyon.ui.Platform
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_IMPORT_BYTES = 50 * 1024 * 1024

/** Create in onCreate: Android requires result launchers to be registered before the activity starts. */
class AndroidPlatform(private val activity: ComponentActivity) : Platform {
    private val app = activity.application as SteadyOnApplication
    private var saving: CompletableDeferred<Uri?>? = null
    private var choosing: CompletableDeferred<Uri?>? = null
    private var asking: CompletableDeferred<Boolean>? = null
    private val saveLauncher = activity.registerForActivityResult(CreateDocument("application/octet-stream")) { saving?.complete(it) }
    private val chooseLauncher = activity.registerForActivityResult(OpenDocument()) { choosing?.complete(it) }
    private val askLauncher = activity.registerForActivityResult(RequestPermission()) { asking?.complete(it) }

    override fun dial(number: String) = open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))

    override fun composeMessage(text: String) = open(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", text))

    override fun openUrl(url: String) = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    override suspend fun saveFile(suggestedName: String, content: ByteArray): Boolean {
        val result = CompletableDeferred<Uri?>().also { saving = it }
        saveLauncher.launch(suggestedName)
        val uri = result.await() ?: return false
        return withContext(Dispatchers.IO) {
            try {
                // "wt" clears any longer file being replaced.
                activity.contentResolver.openOutputStream(uri, "wt")?.use { it.write(content) } != null
            } catch (_: IOException) {
                false
            }
        }
    }

    override suspend fun chooseFile(): ByteArray? {
        val result = CompletableDeferred<Uri?>().also { choosing = it }
        chooseLauncher.launch(arrayOf("*/*"))
        val uri = result.await() ?: return null
        return withContext(Dispatchers.IO) {
            try {
                // A huge file can't be an export. Reading a little of it is enough to say so.
                activity.contentResolver.openInputStream(uri)?.use { input ->
                    val bytes = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(64 * 1024)
                    while (bytes.size() < MAX_IMPORT_BYTES) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        bytes.write(buffer, 0, count)
                    }
                    bytes.toByteArray()
                }
            } catch (_: IOException) {
                null
            }
        }
    }

    override suspend fun requestNotificationPermission(): Boolean = withContext(Dispatchers.Main) {
        if (Build.VERSION.SDK_INT >= 33 && !canNotify(activity)) {
            val result = CompletableDeferred<Boolean>().also { asking = it }
            askLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            result.await()
        }
        canNotify(activity)
    }

    override suspend fun onDataChanged() = app.onDataChanged()

    private fun open(intent: Intent) {
        try {
            activity.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // This device has no phone, messages or browser app.
        }
    }
}
