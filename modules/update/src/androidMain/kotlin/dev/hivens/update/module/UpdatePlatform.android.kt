package dev.hivens.update.module

import dev.hivens.update.api.LauncherOrigin

/** The phone is updated through its package until the app starts the launcher from its data directory as well. */
internal actual val packagedUpdate: String? = "the app is updated through its package"

/** The launcher runs on 64-bit ARM phones only. */
internal actual fun releasePlatform(): String = "android-arm64"

/** The package is all there is. */
internal actual fun launcherOrigin(): LauncherOrigin = LauncherOrigin()
