package dev.hivens.smartycraft.api

import dev.hivens.module.ApiVersion

/** SmartyCraft's own API: what another module compiles against to read the keys in [SmartyCraftKeys]. */
object SmartyCraftApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.smartycraft"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. The
     * module builds stamp their manifests from the `nexira.smartyCraftApi` Gradle property, which a test holds equal to
     * this.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)

    /** The page a person tops their balance up on, for their browser. */
    const val TOP_UP_URL: String = "https://smartycraft.ru/cabinet"
}
