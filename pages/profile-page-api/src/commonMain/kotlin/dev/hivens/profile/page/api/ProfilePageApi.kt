package dev.hivens.profile.page.api

import dev.hivens.pages.api.ScreenId
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.module.ApiVersion

/**
 * The API of the player's profile: what another module compiles against to open it ([ProfilePage]). Answered by the
 * module that brings the page, [ID].
 */
object ProfilePageApi {
    /** What a manifest names this API by, and what a requirement names the module by. */
    const val ID: String = "nexira.profile.page"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a screen, a value or its type.
     * Module builds stamp their manifests from the `nexira.profilePageApi` Gradle property, which a test holds equal to
     * this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     *
     * 2.1: [ProfilePage.Open].
     */
    val VERSION: ApiVersion = ApiVersion(2, 1)
}

/** The player's profile: the screen it is shown as and how to open it. */
object ProfilePage {
    /** The screen the page is shown as. */
    val Screen: ScreenId = ScreenId("profile")

    const val OPEN_ID: String = "profile.open"

    /**
     * Shows the profile. For what runs a command it holds as data, a notice's button. Anything else shows [Screen]
     * itself.
     */
    val Open: CommandKey<Unit> = CommandKey(OPEN_ID, ScopeLevel.Composition)
}
