package dev.hivens.notices.api

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** How urgent a notice is, mildest first. The order is read: a group shows the most urgent of its notices. */
enum class Severity {
    Info,
    Success,
    Warn,
    Critical;

    /** How long a [Kind.OneShot] notice stays. */
    val defaultDuration: Duration
        get() = when (this) {
            Info     -> 5.seconds
            Success  -> 4.seconds
            Warn     -> 30.seconds
            Critical -> 30.seconds
        }
}
