package hivens.background.api

import hivens.widget.model.ApiVersion

/**
 * The background API: what another module compiles against to read and change the wallpaper ([BackgroundKeys]). The
 * host answers it.
 */
object BackgroundApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.background"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.backgroundApi` Gradle property, which a test holds equal to this.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
