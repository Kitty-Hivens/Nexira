package dev.hivens.update.module

import dev.hivens.update.sets.ReleasePlatform

/** A desktop launcher is updated by this module and nothing else. */
internal actual val packagedUpdate: String? = null

internal actual fun releasePlatform(): String = ReleasePlatform.current()
