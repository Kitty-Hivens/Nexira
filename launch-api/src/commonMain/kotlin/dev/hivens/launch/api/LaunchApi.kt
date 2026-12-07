package dev.hivens.launch.api

import dev.hivens.module.ApiVersion

/**
 * The launch module's API: what another module compiles against to read where the launch stands.
 *
 * Starting a game is a subject of its own, which is why this is not part of the packs API. What is launched is a
 * pack, and asking for one to start is a pack command, so [LaunchKeys] carries only what the launch itself knows:
 * how far along it is, and how it ended.
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the loader refuses
 * it where this launcher carries a version that does not serve that one.
 */
object LaunchApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.launch"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type, which
     * also covers a new case of a sealed value, since a module that matched on the old ones has no branch for it.
     *
     * Module builds stamp their manifests from the `nexira.launchApi` Gradle property, which a test holds equal to
     * this.
     *
     * 1.0: where the launch stands, which was the packs API's `launch.state` through its version 5.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
