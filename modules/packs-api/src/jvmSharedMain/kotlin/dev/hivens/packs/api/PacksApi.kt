package dev.hivens.packs.api

import dev.hivens.module.ApiVersion

/**
 * The packs module's API, in two parts, and a module needs only the one it is for.
 *
 * The keys in [PackKeys] and the plain values they carry, which a widget reads and fires. A pack as a widget
 * reads one is [PackView]: a copy of what the library holds, in the words a person is shown.
 *
 * The record, [PackInstance], which is a pack as the launcher keeps it on disk. A module that brings a source
 * does the work on the packs installed from it, and every one of those operations takes the record, so it is
 * already the contract between this subject and its sources. Publishing it is what lets a source arrive as a
 * jar. A widget has no business with it and reads [PackView] instead. Beside the record are the values a move
 * between builds is told in: [PackBuild], [UpdateCheck], [UpdateOutcome] and the rest, and what a build contains,
 * [BuildContents].
 *
 * A module built against it names [ID] and the version it was built against in its
 * manifest, and the loader refuses it where this launcher carries a version that
 * does not serve that one (see [ApiVersion.serves]).
 */
object PacksApi {
    /** What a manifest names this API by, and what a requirement names the module by. */
    const val ID: String = "nexira.packs"

    /**
     * The version of this API. A minor step only adds. A major step removes or
     * changes a key or a value type, which also covers a new case of a sealed value,
     * since a module that matched on the old ones has no branch for it.
     *
     * The module builds stamp their manifests from the `nexira.packsApi` Gradle
     * property, which a test holds equal to this.
     *
     * 2.0: [PackSource.origin], [InstallView.origin] and [InstallRequest.origin] carry the
     * source's id exactly as a pack's record carries it (`Mirror`, `Local`), where 1.0 gave
     * the source's name in lower case (`mirror`). An install request is matched by that id
     * exactly, case included.
     *
     * 3.0: `PackPages.Pack` is a value of the pages API (`dev.hivens.pages.api.PageValue`), which left
     * the widget kernel.
     *
     * 3.1: [PackKeys.OpenFolder], which opens a pack's folder.
     *
     * 4.0: `PackPages` is gone. What a pack's page is opened with is the pack page's own API
     * (`dev.hivens.pack.page.api.PackPage`), so this API no longer needs the pages API.
     *
     * 5.0: the API moved into the package dev.hivens, beside the domain the project has.
     *
     * 6.0: `launch.state` and `LaunchView` are gone. Where the launch stands is the launch module's own API
     * (`dev.hivens.launch.api.LaunchKeys`), since starting a game is its own subject. What is launched is still a
     * pack, so [PackKeys.LaunchPack], [PackKeys.StopPack] and [PackKeys.Launches] stay here.
     *
     * 6.1: the record, [PackInstance] and what it holds, which a source module's work is written against.
     *
     * 7.0: `InstanceRuntime` says whether its heap and its window are the pack's own answer (`ownMemory`,
     * `ownWindow`), which the launch fills in from its defaults where they are not. Its constructor changed. [InstallStatus.Failed]
     * names a loader the device cannot install. `PackAuthRequirement.Both` is gone: nothing ever made one.
     *
     * 7.1: what moving a pack between builds speaks in: [PackBuild], [UpdateCheck], [UpdateDirection], [UpdateOutcome],
     * [UpdatePlan], [PackSnapshot], [CompatChange] and [classifyCompat].
     *
     * 7.2: `PackRepository`, where the records of installed packs are kept, found on the class path by its `found`.
     *
     * 7.3: `PackInstance.installedVersion`, the build a pack is on, and `PackInstance.folderIn` with `InstanceFolders`,
     * where its files are.
     *
     * 8.0: [PackKeys.CreatePack] and [PackKeys.ImportPack]. [InstallStatus.Failed] says what is wrong with the file of an
     * import, so its constructor changed. The pictures of a [PackView] are the ones its source publishes now. What a
     * source does to its packs is here, [SourcePackWork] with its parts. A [ReattachPreview] says its grade and its basis
     * by [CompatChange] and [ReattachBasis] and makes its confirmation itself. [PackOperationView] and [PackUpdateView]
     * say theirs by types and not by words, and everything done to a pack is a command: [PackKeys.CheckPack],
     * [PackKeys.SwitchPack], [PackKeys.RollbackPack], [PackKeys.RepairPack] and [PackKeys.DetachPack]. [PackKeys.Work],
     * [PackKeys.Sizes] and [PackKeys.Abilities] say what holds a pack, what it takes and what can be done to it.
     * [PackKeys.Settings] and [PackKeys.UpdateSettings] are what the person chose about packs updating by themselves.
     * A source says what its builds contain, [SourcePackWork.contents], in place of `PackUpdater.describesBuildContents`.
     * Which mods a person may switch off in a build and what one build changed since another are functions over [BuildContents],
     * and [PackWorks] finds the work of a source by a pack's record. [PackBuild] says whether its source serves it as the
     * latest, which [latest] reads.
     * [SignInNeed] says who a pack needs the person signed in as, with any provider, in place of `PackAuthRequirement`,
     * which named two, and [PackView.playedBy] tells a widget. [PackKeys.LaunchInto] starts a game right on a server or in a world, a [LaunchTarget],
     * [PackKeys.LaunchTargets] says which of them its version can be started into, and [InstanceRuntime.server] is the
     * server a pack always goes to.
     *
     * 8.1: a format a pack is kept in as a file is brought by a module, [PackFormatContribution], and
     * [PackKeys.FileEndings] says which files those are.
     *
     * 8.2: what rewrites a pack marks it in [InstanceWorkRegistry], and [RunningPackSource] says whose game runs. Both
     * were classes of the launch.
     */
    val VERSION: ApiVersion = ApiVersion(8, 2)
}
