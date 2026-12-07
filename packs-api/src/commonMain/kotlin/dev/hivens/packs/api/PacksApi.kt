package dev.hivens.packs.api

import dev.hivens.module.ApiVersion

/**
 * The packs module's API: what another module compiles against to read and fire the
 * keys in [PackKeys].
 *
 * A module built against it names [ID] and the version it was built against in its
 * manifest, and the loader refuses it where this launcher carries a version that
 * does not serve that one (see [ApiVersion.serves]).
 */
object PacksApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.packs"

    /**
     * The version of this API. A minor step only adds. A major step removes or
     * changes a key or a value type, which also covers a new case of a sealed value,
     * since a module that matched on the old ones has no branch for it.
     *
     * The module builds stamp their manifests from the `nexira.packsApi` Gradle
     * property, which a test holds equal to this.
     *
     * 2.0: [PackSource.origin], [InstallView.origin] and [InstallRequest.origin] carry the
     * source's id exactly as a pack's record carries it (`Mirror`, `Local`), where 1.0 gave
     * the source's name in lower case (`mirror`). An install request is matched by that id
     * exactly, case included.
     *
     * 3.0: `PackPages.Pack` is a value of the pages API (`dev.hivens.pages.api.PageValue`), which left
     * the widget kernel.
     *
     * 3.1: [PackKeys.OpenFolder], which opens a pack's folder.
     *
     * 4.0: `PackPages` is gone. What a pack's page is opened with is the pack page's own API
     * (`dev.hivens.pack.page.api.PackPage`), so this API no longer needs the pages API.
     *
     * 5.0: the API moved into the package dev.hivens, beside the domain the project has.
     *
     * 6.0: `launch.state` and `LaunchView` are gone. Where the launch stands is the launch module's own API
     * (`dev.hivens.launch.api.LaunchKeys`), since starting a game is its own subject. What is launched is still a
     * pack, so [PackKeys.LaunchPack], [PackKeys.StopPack] and [PackKeys.Launches] stay here.
     */
    val VERSION: ApiVersion = ApiVersion(6, 0)
}
