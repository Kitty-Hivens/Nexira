package dev.hivens.update.api

import dev.hivens.module.ApiVersion

/**
 * The launcher update's API: what another module compiles against to read the update in [UpdateKeys] and act on it.
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the loader refuses it
 * where this launcher carries a version that does not serve that one (see [ApiVersion.serves]).
 */
object UpdateApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.update"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type, a new
     * case of a sealed value included.
     *
     * The module builds stamp their manifests from the `nexira.updateApi` Gradle property, which a test holds equal to
     * this.
     *
     * 1.1: [UpdateKeys.ShowDetails] and [UpdateKeys.DetailsAsked], the ask for the update's details and its count.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     *
     * 3.0: the update keeps its own settings, [UpdateKeys.Settings] and [UpdateKeys.UpdateSettings] over
     * [LauncherUpdateSettings], where the launcher's one settings file held them. [ReleaseChannel] and
     * [LauncherUpdateMode] are this API's now.
     *
     * 3.1: [UpdateKeys.Origin], which launcher runs.
     *
     * 4.0: [UpdatePhase.NotBuiltHere], a newer version with no build for this computer.
     */
    val VERSION: ApiVersion = ApiVersion(4, 0)
}
