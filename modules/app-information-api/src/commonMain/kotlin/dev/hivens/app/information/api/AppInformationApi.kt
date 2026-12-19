package dev.hivens.app.information.api

import dev.hivens.module.ApiVersion

/**
 * The application information API: who this application is, for every part that has to say so.
 *
 * The contract alone. What an assembly is called, how the desktop knows it and which build it is
 * are the assembly's own statement, made once by the module that answers this, so a fork renames
 * itself by bringing another provider rather than by finding every place a name was written.
 */
public object AppInformationApi {
    /** What a manifest names this API by. */
    public const val ID: String = "nexira.app.information"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a member.
     * Module builds stamp their manifests from the `nexira.appInformationApi` Gradle property, which
     * a test holds equal to this.
     *
     * 2.1: [AppInformation.committedAt], when the commit the build was made from was made.
     */
    public val VERSION: ApiVersion = ApiVersion(2, 1)
}
