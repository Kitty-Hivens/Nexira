package dev.hivens.accounts.provider.api

import dev.hivens.module.ApiVersion

/**
 * The API a module brings the accounts of a service by: an [AccountProviderContribution], what it opens, and the values
 * those speak in. What a widget reads of the accounts is another API, `nexira.accounts`.
 *
 * A [SessionData] carries tokens. A module that only shows who is signed in has no business with this one.
 */
object AccountProviderApi {
    const val ID: String = "nexira.accounts.provider"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.accountProviderApi` Gradle property.
     *
     * 2.0: nobody signs in with a name alone. `NameAuthProvider` and `SessionData.offline` are gone.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
