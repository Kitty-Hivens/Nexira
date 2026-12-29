package dev.hivens.app.information.api

import dev.hivens.module.ApiVersion

/**
 * The API of application identity: name, ids, version. One provider states it for the assembly, so a fork renames
 * itself by bringing another provider. See [AppInformation].
 */
public object AppInformationApi {
    public const val ID: String = "nexira.app.information"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.appInformationApi` Gradle property.
     *
     * 3.0: `upstream` is gone. What a game is told its launcher is called is named by the provider of its session.
     * [AppInformation.mark].
     * 2.1: [AppInformation.committedAt].
     */
    public val VERSION: ApiVersion = ApiVersion(3, 0)
}
