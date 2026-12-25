package dev.hivens.pages.api

import dev.hivens.module.ApiVersion

/**
 * The pages API: what another module compiles against to open a page and read what it was opened with, in
 * [PagesKeys], [PageKeys] and [PageValue].
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the loader refuses
 * it where this launcher carries a version that does not serve that one (see [ApiVersion.serves]).
 */
object PagesApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.pages"

    /**
     * The version of this API. A minor step only adds, a major step removes or changes a key or a value type.
     *
     * 1.2: [ScreenPresentation], a screen shown over the page rather than in its place, on [ScreenContribution] and
     * [ScreenView].
     *
     * 1.3: a page says what it is called ([PageKeys.SetName], [name]), and [section] opens a screen the way a rail does.
     * [PagesKeys.Standing] is the page under a screen shown over it.
     */
    val VERSION: ApiVersion = ApiVersion(1, 3)
}
