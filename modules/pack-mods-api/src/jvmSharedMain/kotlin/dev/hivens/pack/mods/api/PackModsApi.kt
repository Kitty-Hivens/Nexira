package dev.hivens.pack.mods.api

import dev.hivens.module.ApiVersion

/** The API of what stands in a pack beside its build: the mods, the resource packs and the shaders. */
object PackModsApi {
    const val ID: String = "nexira.pack.mods"

    /** A minor step only adds, a major one removes or changes. Held equal to the `nexira.packModsApi` Gradle property by a test. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
