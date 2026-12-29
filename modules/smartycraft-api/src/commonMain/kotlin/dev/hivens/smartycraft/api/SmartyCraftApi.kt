package dev.hivens.smartycraft.api

import dev.hivens.module.ApiVersion

/** SmartyCraft's API: the keys in [SmartyCraftKeys]. */
object SmartyCraftApi {
    /** The manifest id of this API, and the id a requirement names the module by. */
    const val ID: String = "nexira.smartycraft"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.smartyCraftApi` Gradle property.
     *
     * 1.1: [PROVIDER].
     */
    val VERSION: ApiVersion = ApiVersion(1, 1)

    /** The key of the accounts this API speaks of, as the accounts API names a provider. */
    const val PROVIDER: String = "smartycraft"

    /** The web page to top up the balance. */
    const val TOP_UP_URL: String = "https://smartycraft.ru/cabinet"
}
