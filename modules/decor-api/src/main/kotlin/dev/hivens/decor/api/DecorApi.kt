package dev.hivens.decor.api

import dev.hivens.module.ApiVersion

/** The decor API: what a module brings to change how the interface looks as a whole ([ScreenEffect]) or to move in it ([ParticleContribution]). */
object DecorApi {
    const val ID: String = "nexira.decor"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.decorApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
