package dev.hivens.launch

import dev.hivens.packs.api.InstanceWork

/**
 * Semantic reasons a launch can terminate with [LaunchState.Error].
 *
 * The UI maps each case to a string key at render time. Backend code stays free
 * of localization concerns and string formatting.
 */
sealed class LaunchError {
    /** Game process exited with a non-zero status. */
    data class ExitCode(val code: Int) : LaunchError()

    /** Catch-all: an unexpected throwable; the message is included for the user. */
    data class Internal(val message: String) : LaunchError()

    /**
     * The instance stopped agreeing with the pack between the check that
     * decided this launch's session and the moment the game was to start.
     *
     * The two are necessarily apart -- the first has to precede the sign-in it
     * authorises, and the game reads `mods/` only once the runtime is
     * provisioned and the command built -- so the gap is where a file is added
     * by hand. This is the second look reporting that the answer changed.
     */
    data object ContentChangedDuringLaunch : LaunchError()

    /**
     * Nobody builds the native half of the LWJGL this game runs on for the processor and the system here, so it
     * could only die as it opens its window. A loader that moves the game onto LWJGL 3 is the way out: [loaders] are
     * the ones of this build that do for this version of the game, by id, empty where none does.
     */
    data class NoNatives(val loaders: List<String> = emptyList()) : LaunchError()

    /**
     * This host has the natives of LWJGL and among them none of the library the game opens its window with. A phone has
     * one for GLFW, which Minecraft leaves for SDL in 26.3.
     */
    data object NoWindow : LaunchError()

    /** Offline mode launched without an installed client directory. */
    data object OfflineNoClient : LaunchError()

    /**
     * Nobody is signed in with the provider the pack needs. The UI renders a
     * "sign in with <provider> to play this pack" hint out of [providerName],
     * what the provider calls itself, and of [licence], whether what is wanted
     * is a licence of the game. [signedInBefore] is an account that is here and
     * wants its sign-in again, which the game may be played offline by.
     */
    data class MissingAuthProvider(
        val providerKey: String,
        val providerName: String = providerKey,
        val licence: Boolean = false,
        val signedInBefore: Boolean = false,
    ) : LaunchError()

    /**
     * The pack needs a sign-in this build has no provider for: [provider] by its id, or null for a licence of the game.
     * Nobody can have signed in with it here, so the game is not played offline either.
     */
    data class NoSuchProvider(val provider: String?) : LaunchError()

    /**
     * The instance is in the middle of [work] that rewrites its files. A game started
     * now would load a mix of two builds, or files that are about to be replaced.
     * The launch controls say this before anyone presses them; this is the refusal
     * for a launch that arrives some other way, from a notification or a relaunch.
     */
    data class InstanceBusy(val work: InstanceWork) : LaunchError()
}
