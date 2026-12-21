package dev.hivens.smartycraft.api

import dev.hivens.module.ApiVersion

/** SmartyCraft's API: the keys in [SmartyCraftKeys]. */
object SmartyCraftApi {
    /** The manifest id of this API, and the id a document brings the module in by. */
    const val ID: String = "nexira.smartycraft"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.smartyCraftApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)

    /** The web page to top up the balance. */
    const val TOP_UP_URL: String = "https://smartycraft.ru/cabinet"
}
