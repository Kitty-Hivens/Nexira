package dev.hivens.notices.api

import kotlin.time.Duration

/** How long a notice lives, apart from its [Severity]: only a [OneShot] goes away by itself. */
enum class Kind {
    OneShot,
    Progress,
    Sticky,
    ActionRequired;

    fun autoDismissAfter(severity: Severity): Duration? = when (this) {
        OneShot                              -> severity.defaultDuration
        Progress, Sticky, ActionRequired     -> null
    }
}
