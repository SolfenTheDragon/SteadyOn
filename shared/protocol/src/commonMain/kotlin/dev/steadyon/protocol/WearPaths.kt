package dev.steadyon.protocol

/** Data Layer paths, shared by the phone and Wear OS apps. The manifests repeat them as path prefixes. */
object WearPaths {
    const val EVENTS = "/steadyon/v1/event"
    const val SNAPSHOT = "/steadyon/v1/snapshot"
    const val HELLO = "/steadyon/v1/hello"
    const val JSON = "json"

    /** Only makes a resent event differ from the last copy. Never read. */
    const val SENT_AT = "sentAt"

    fun event(watchId: String, eventId: String) = "$EVENTS/$watchId/$eventId"
}
