package dev.hivens.update.module

/** The phone is updated through its package until the app starts the launcher from its data directory as well. */
internal actual val packagedUpdate: String? = "the app is updated through its package"

/** The launcher runs on 64-bit ARM phones only. */
internal actual fun releasePlatform(): String = "android-arm64"
