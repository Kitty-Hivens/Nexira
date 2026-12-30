package dev.hivens.catalogue.api

import dev.hivens.module.ApiVersion

/**
 * The catalogue module's API: what another module compiles against to read and fire
 * the keys in [CatalogueKeys].
 *
 * A module built against it names [ID] and the version it was built against in its
 * manifest, and the loader refuses it where this launcher carries a version that
 * does not serve that one (see [ApiVersion.serves]).
 */
object CatalogueApi {
    /** What a manifest names this API by, and what a requirement names the module by. */
    const val ID: String = "nexira.catalogue"

    /**
     * The version of this API. A minor step only adds. A major step removes or
     * changes a key or a value type, which also covers a new case of a sealed value
     * or an enum, since a module that matched on the old ones has no branch for it.
     *
     * The module builds stamp their manifests from the `nexira.catalogueApi` Gradle
     * property, which a test holds equal to this.
     *
     * 3.0: the values of `CataloguePages` are values of the pages API (`dev.hivens.pages.api.PageValue`),
     * which left the widget kernel.
     *
     * 4.0: `CataloguePages` is gone. What a project, a build, a catalogue pack or a browse page is opened with is the
     * page's own API (`dev.hivens.project.page.api`, `dev.hivens.projectbuild.page.api`, `dev.hivens.catalogue.pack.page.api`,
     * `dev.hivens.browse.page.api`), so this API no longer needs the pages API. [CataloguePackRef] and [CatalogueBuildRef]
     * stay here.
     *
     * 5.0: the API moved into the package dev.hivens, beside the domain the project has.
     *
     * 6.0: [NewPackState.Failed] names a loader the device cannot install. Its constructor changed.
     *
     * 6.1: [VersionChannel], the release channel a build's [ProjectBuild.versionType] names.
     *
     * 7.0: a source has a name for a sentence, `PackSourceContribution.place` and [SourceView.place]. The view's
     * constructor changed. A project is named by its source and its id, [ProjectRef], wherever one is named.
     * `ProjectSearchContribution` is `ProjectSourceContribution` and answers for a project whole: its page, its builds
     * and whose file a file is. `ProjectSource` and `MirrorProject` are gone, any source answers with [ProjectDetails].
     * `ProjectIcons`, the pictures of the projects files are of. [CatalogueKeys.Aim] takes a [BrowseAim], which may name
     * the kind the browse opens on.
     *
     * 7.1: [UpdateChannel], which builds an update may be drawn from, with [effectiveChannel] and [publishedAt] that go with it.
     */
    val VERSION: ApiVersion = ApiVersion(7, 1)
}
