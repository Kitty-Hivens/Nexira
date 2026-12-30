package dev.hivens.launch.api

import dev.hivens.module.ApiVersion

/**
 * The launch module's API: what another module compiles against to read where the launch stands.
 *
 * Starting a game is a subject of its own, which is why this is not part of the packs API. What is launched is a
 * pack, and asking for one to start is a pack command, so `LaunchKeys` carries only what the launch itself knows:
 * how far along it is, how it ended, and what a game is launched with where its pack sets nothing.
 *
 * Beside the key it carries the loader contract, in `dev.hivens.launch.api.loader`: what a module brings a mod
 * loader as, what that loader answers with, and the format both it and the launch read a profile in. A module
 * that brings a loader names this API for that, and a widget module reading the key never touches it.
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the loader refuses
 * it where this launcher carries a version that does not serve that one.
 */
object LaunchApi {
    /** What a manifest names this API by, and what a requirement names the module by. */
    const val ID: String = "nexira.launch"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type, which
     * also covers a new case of a sealed value, since a module that matched on the old ones has no branch for it.
     *
     * Module builds stamp their manifests from the `nexira.launchApi` Gradle property, which a test holds equal to
     * this.
     *
     * A type that models somebody else's wire format grows a field as that format does, which is an addition for
     * every reader of it, whatever it does to the constructor of a type nobody here constructs.
     *
     * 1.0: where the launch stands, which was the packs API's `launch.state` through its version 5.
     * 1.1: the loader contract, which a module brings a mod loader through.
     * 1.2: `LoaderChoice`, the loaders a person can pick, so that what offers them does not carry a list of its own.
     * 1.3: `LaunchDefaults`, with the key that reads them and the command that changes them.
     * 1.4: `LoaderRefused`, which a loader throws where the device cannot install it.
     * 1.5: `RuntimeChoices`, the versions of Minecraft and the loaders a pack can be made with and the Java they take, and
     *    `LoaderResolver.knownJava`. A loader's `version.json` is read for the Java it names.
     * 1.6: what is peculiar to a loader is its own answer: `LoaderMods`, `LoaderStart`, `ScreenSwitch` and `LoaderLook`, with
     *    `LaunchKeys.Loaders`, the loaders brought in, for whoever names and draws one. `CurrentLaunch`, the state of the
     *    launch for a service, which reads no key. `MojangArguments.defaultUserJvm`.
     * 1.7: `LoaderStart.remade`, what a loader keeps of the mods between two starts and does not check. `LaunchDefaults.memoryFollowsSessions`
     *    and `offline`, the second in `CurrentLaunch` too, and `RuntimeChoices.automaticHeapMb`, the memory the next launch works out.
     */
    val VERSION: ApiVersion = ApiVersion(1, 7)
}
