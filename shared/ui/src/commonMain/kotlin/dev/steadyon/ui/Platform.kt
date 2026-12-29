package dev.steadyon.ui

/** What the shared screens need from each phone system. Nothing here sends anything by itself. */
interface Platform {
    /** Opens the dialer with the number filled in. The person presses call. */
    fun dial(number: String)

    /** Opens the message composer with no recipient. The person chooses one and presses send. */
    fun composeMessage(text: String)

    fun openUrl(url: String)

    /** Lets the person choose where to save. Returns false if they cancel or it fails. */
    suspend fun saveFile(suggestedName: String, content: ByteArray): Boolean

    /** Null if the person cancels or the file can't be read. */
    suspend fun chooseFile(): ByteArray?

    /** Asked only when the person sets their first alert. */
    suspend fun requestNotificationPermission(): Boolean

    /** Called after every change, to update the watch and the scheduled alerts. */
    suspend fun onDataChanged()
}
