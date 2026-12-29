package dev.steadyon.data

import androidx.room3.Room
import dev.steadyon.protocol.DeviceContext
import kotlin.time.Clock
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSTimeZone
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDomainMask
import platform.Foundation.localTimeZone

object IosDevice : DeviceContext {
    override fun now() = Clock.System.now()
    override fun zoneId(): String = NSTimeZone.localTimeZone.name
    override fun newId(): String = NSUUID().UUIDString.lowercase()
}

/** Kept in its own folder, which is excluded from iCloud and computer backups along with SQLite's side files. */
@OptIn(ExperimentalForeignApi::class)
fun openIosDatabase(): SteadyOnDatabase {
    val support = NSFileManager.defaultManager.URLForDirectory(
        directory = NSApplicationSupportDirectory, inDomain = NSUserDomainMask, appropriateForURL = null, create = true, error = null,
    )
    val folder: NSURL = checkNotNull(support?.URLByAppendingPathComponent("SteadyOn", isDirectory = true))
    NSFileManager.defaultManager.createDirectoryAtURL(folder, withIntermediateDirectories = true, attributes = null, error = null)
    folder.setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    return Room.databaseBuilder<SteadyOnDatabase>("${folder.path}/$DATABASE_FILE_NAME").buildSteadyOn(Dispatchers.IO)
}
