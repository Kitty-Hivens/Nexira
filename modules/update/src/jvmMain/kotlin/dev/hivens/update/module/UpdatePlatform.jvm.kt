package dev.hivens.update.module

import dev.hivens.update.api.LauncherOrigin
import dev.hivens.update.sets.ReleasePlatform
import dev.hivens.update.sets.SetHandOff

/** A desktop launcher is updated by this module and nothing else. */
internal actual val packagedUpdate: String? = null

internal actual fun releasePlatform(): String = ReleasePlatform.current()

/** A set is told both by the installed launcher that starts it. Started by itself, the launcher is the AppImage or the packaged binary. */
internal actual fun launcherOrigin(): LauncherOrigin = originOf(
    set = System.getenv(SetHandOff.IN_SET_ENV),
    installed = System.getProperty(SetHandOff.WRAPPER_PROPERTY) ?: System.getenv("APPIMAGE") ?: System.getProperty("jpackage.app-path"),
)
