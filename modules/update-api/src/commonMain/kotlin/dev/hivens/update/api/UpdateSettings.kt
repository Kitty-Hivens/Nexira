package dev.hivens.update.api

import kotlinx.serialization.Serializable

/** When a newer launcher is fetched. */
@Serializable
enum class LauncherUpdateMode {
    /** Only when the person asks for it, after the update says a newer version is out. */
    Ask,

    /** As soon as a newer version is out, while the launcher runs. */
    Background,

    /**
     * As [Background], and a launcher started while a newer version is coming waits on its loading screen until it is
     * made, then starts again in it. The person can start the launcher at once instead, and the fetch goes on.
     */
    AtStart,
}

/**
 * What the person chose about the launcher's own update, the update module's settings domain: read through
 * [UpdateKeys.Settings] and changed through [UpdateKeys.UpdateSettings].
 */
@Serializable
data class LauncherUpdateSettings(
    /** When a newer launcher is fetched. In the background by default. */
    val mode: LauncherUpdateMode = LauncherUpdateMode.Background,

    /**
     * The release channel followed. [ReleaseChannel.Release] and [ReleaseChannel.Beta] are what a settings screen
     * offers. The others are reached by editing the file, and [ReleaseChannel.Dev] and [ReleaseChannel.Git] take no
     * release at all.
     */
    val channel: ReleaseChannel = ReleaseChannel.Release,

    /**
     * Nightlies on top of pre-releases. Not offered on a settings screen: running a nightly turns it on by itself, and
     * otherwise it is a line in the file, since a nightly is the development tip and not a milestone.
     */
    val nightlies: Boolean = false,

    /**
     * Whether the floor the project publishes holds this launcher: a version below it is updated before anything else.
     * Off by default, since honouring it can stop a start.
     */
    val mandatory: Boolean = false,
)
