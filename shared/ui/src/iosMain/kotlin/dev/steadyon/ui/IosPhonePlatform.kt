package dev.steadyon.ui

import kotlin.coroutines.resume
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSCharacterSet
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.stringByAddingPercentEncodingWithAllowedCharacters
import platform.Foundation.writeToURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject
import platform.posix.memcpy

/** Everything else in a message is escaped, so an "&" can't cut it short. */
private const val PLAIN = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosPhonePlatform(private val screen: () -> UIViewController?, private val changed: suspend () -> Unit, private val askForAlerts: suspend () -> Boolean) : Platform {
    /** The picker holds its delegate weakly. */
    private var picking: PickerDelegate? = null

    override fun dial(number: String) = open("tel:$number")

    @Suppress("CAST_NEVER_SUCCEEDS")
    override fun composeMessage(text: String) {
        val body = (text as NSString).stringByAddingPercentEncodingWithAllowedCharacters(NSCharacterSet.characterSetWithCharactersInString(PLAIN))
        open("sms:&body=${body.orEmpty()}")
    }

    override fun openUrl(url: String) = open(url)

    private fun open(url: String) {
        NSURL.URLWithString(url)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) }
    }

    override suspend fun saveFile(suggestedName: String, content: ByteArray): Boolean = withContext(Dispatchers.Main) {
        val file = NSURL.fileURLWithPath(NSTemporaryDirectory() + suggestedName)
        if (!content.toData().writeToURL(file, atomically = true)) return@withContext false
        val saved = pick(UIDocumentPickerViewController(forExportingURLs = listOf(file), asCopy = true)) != null
        NSFileManager.defaultManager.removeItemAtURL(file, null)
        saved
    }

    override suspend fun chooseFile(): ByteArray? = withContext(Dispatchers.Main) {
        val url = pick(UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)) ?: return@withContext null
        NSData.dataWithContentsOfURL(url)?.toBytes()
    }

    override suspend fun requestNotificationPermission(): Boolean = askForAlerts()

    override suspend fun onDataChanged() = changed()

    private suspend fun pick(picker: UIDocumentPickerViewController): NSURL? = suspendCancellableCoroutine { result ->
        val host = screen()
        if (host == null) {
            result.resume(null)
        } else {
            val delegate = PickerDelegate(result).also { picking = it }
            picker.delegate = delegate
            host.presentViewController(picker, animated = true, completion = null)
        }
    }

    private class PickerDelegate(private val result: CancellableContinuation<NSURL?>) : NSObject(), UIDocumentPickerDelegateProtocol {
        override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) =
            finish(didPickDocumentsAtURLs.firstOrNull() as? NSURL)

        override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = finish(null)

        private fun finish(url: NSURL?) {
            if (result.isActive) result.resume(url)
        }
    }

    private fun ByteArray.toData(): NSData = usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

    private fun NSData.toBytes(): ByteArray {
        val bytes = ByteArray(length.toInt())
        if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
        return bytes
    }
}
