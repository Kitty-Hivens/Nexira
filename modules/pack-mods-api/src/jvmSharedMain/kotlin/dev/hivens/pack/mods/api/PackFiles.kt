package dev.hivens.pack.mods.api

import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.filepicker.api.PickedFile
import dev.hivens.packs.api.EntryProblem
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel

/** The mods, resource packs and shaders of the installed packs, at app level. */
object PackModsKeys {
    const val PACKS_ID: String = "pack.mods.packs"
    const val RUNS_ID: String = "pack.mods.runs"
    const val SHOW_ID: String = "pack.mods.show"
    const val HIDE_ID: String = "pack.mods.hide"
    const val SWITCH_ID: String = "pack.mods.switch"
    const val DELETE_ID: String = "pack.mods.delete"
    const val ADD_ID: String = "pack.mods.add"
    const val CHECK_ID: String = "pack.mods.check"
    const val UPDATE_ID: String = "pack.mods.update"
    const val SWAP_ID: String = "pack.mods.swap"
    const val SHOW_BUILDS_ID: String = "pack.mods.builds.show"
    const val HIDE_BUILDS_ID: String = "pack.mods.builds.hide"
    const val FIND_PAGE_ID: String = "pack.mods.page.find"

    /** What stands in each pack somebody shows or has shown, by pack id. One nobody asked for with [Show] is absent. */
    val Packs: SourceKey<Map<String, PackFilesView>> = SourceKey(PACKS_ID, ScopeLevel.App)

    /** The batch of updates each pack has under way or finished last, by pack id. */
    val Runs: SourceKey<Map<String, FilesRun>> = SourceKey(RUNS_ID, ScopeLevel.App)

    /**
     * Says that a pack is on screen. Its folders are read, watched and checked for updates only while somebody shows it,
     * and the check asks the sources of its files. Shown twice by one viewer is shown once.
     */
    val Show: CommandKey<PackViewer> = CommandKey(SHOW_ID, ScopeLevel.App)
    val Hide: CommandKey<PackViewer> = CommandKey(HIDE_ID, ScopeLevel.App)

    /** Turns files on or off, those of them that can be ([PackFile.canSwitch]). */
    val Switch: CommandKey<FilesSwitch> = CommandKey(SWITCH_ID, ScopeLevel.App)

    /** Deletes files, those of them that can be ([PackFile.canDelete]). Ask the person first. */
    val Delete: CommandKey<FilesPick> = CommandKey(DELETE_ID, ScopeLevel.App)

    /** Copies files the person picked into the pack. */
    val Add: CommandKey<FilesAdd> = CommandKey(ADD_ID, ScopeLevel.App)

    /** Asks the sources again what is newer, past the answer that is kept for ten minutes. */
    val Check: CommandKey<String> = CommandKey(CHECK_ID, ScopeLevel.App)

    /** Installs the updates found for these files, in one batch. One batch a pack at a time. */
    val Update: CommandKey<FilesPick> = CommandKey(UPDATE_ID, ScopeLevel.App)

    /** Puts a build picked by hand in the place of a file, older or newer. */
    val Swap: CommandKey<FileSwap> = CommandKey(SWAP_ID, ScopeLevel.App)

    /** Reads every build of the project a file is of, into [PackFilesView.builds]. One file of a pack at a time. */
    val ShowBuilds: CommandKey<FilePick> = CommandKey(SHOW_BUILDS_ID, ScopeLevel.App)
    val HideBuilds: CommandKey<String> = CommandKey(HIDE_BUILDS_ID, ScopeLevel.App)

    /** Looks up the page of the project a file is of, into [PackFile.page]. Nothing changes where no source knows the file. */
    val FindPage: CommandKey<FilePick> = CommandKey(FIND_PAGE_ID, ScopeLevel.App)
}

/** A file of a pack: its kind says the folder, and [name] is as it is while the file is on. */
data class FileRef(val kind: ProjectKind, val name: String)

/** Somebody who shows the pack [packId], [viewer] being a name of their own. */
data class PackViewer(val packId: String, val viewer: String)

data class FilePick(val packId: String, val file: FileRef)

data class FilesPick(val packId: String, val files: List<FileRef>)

data class FilesSwitch(val packId: String, val files: List<FileRef>, val on: Boolean)

data class FilesAdd(val packId: String, val kind: ProjectKind, val files: List<PickedFile>)

data class FileSwap(val packId: String, val file: FileRef, val build: ProjectBuild)

/** What stands in a pack beside its build, and what may be done to it. */
data class PackFilesView(
    /** Null until the folders are read. */
    val files: List<PackFile>? = null,
    /** The kinds the person may add files of. */
    val takes: Set<ProjectKind> = emptySet(),
    /** Whether the pack's source holds `mods/` to its build, so that no mod of the person's stays. */
    val keepsMods: Boolean = false,
    /** The game version the pack runs, blank where it has not said. */
    val mcVersion: String = "",
    /** The loaders whose builds of a mod the pack runs, its own first. */
    val runs: List<String> = emptyList(),
    /**
     * The last check could not ask everything. Told apart from finding nothing: what was found is in the files, and no
     * update there does not mean there is none.
     */
    val checkFailed: Boolean = false,
    /** The builds of the file asked about with [PackModsKeys.ShowBuilds]. */
    val builds: FileBuilds? = null,
)

/** One file, as a list shows it. */
data class PackFile(
    val ref: FileRef,
    /** What it is called. A mod names itself, any other file goes by what its pack or its source calls it. */
    val title: String,
    /** The version its archive states. */
    val version: String?,
    /** What the pack says of a file of its own. */
    val about: String?,
    /** As the pack or the person has it, which can be ahead of the file on disk. */
    val on: Boolean,
    val owner: FileOwner,
    /** The pack leaves it to the person whether it is on. */
    val optional: Boolean,
    val canSwitch: Boolean,
    /** Whether it may be deleted, updated and swapped. */
    val canDelete: Boolean,
    /** Null while it is looked for. */
    val picture: FilePicture?,
    /** The address of its page, from its archive or found with [PackModsKeys.FindPage]. */
    val page: String?,
    val update: FileUpdate?,
    /** What will go wrong with it as things are set. Told and never acted on. */
    val warning: FileWarning?,
) {
    /** Whether nothing can be done to it because it is the pack's. */
    val locked: Boolean get() = !canSwitch && !canDelete
}

/** Whose a file is: the pack placed it, or the person did. */
enum class FileOwner { Pack, Person }

sealed interface FilePicture {
    class Bytes(val data: ByteArray) : FilePicture

    data class Address(val url: String) : FilePicture

    /** Looked for and not found. */
    data object None : FilePicture
}

/** The newer build a check found, [from] the version that is installed to [to]. */
data class FileUpdate(val from: String?, val to: String)

sealed interface FileWarning {
    /** The last switch of it could not be written, and it is as it was. */
    data object NotSwitched : FileWarning

    /** What the pack's own rules say is wrong with it. */
    data class Rule(val problem: EntryProblem) : FileWarning

    /** It needs the mod [id], which is not there or is off. */
    data class Missing(val id: String) : FileWarning

    /** It needs another version of [mod] than the [installed], one of [wanted]. */
    data class WrongVersion(val mod: String, val wanted: List<String>, val installed: List<String>) : FileWarning

    /** It is older than the [version] that [neededBy] was made against. */
    data class Behind(val neededBy: String, val version: String) : FileWarning
}

/** The builds of the project one file is of. */
data class FileBuilds(
    val file: FileRef,
    /** Null until they are read. */
    val builds: List<ProjectBuild>? = null,
    /** The build the file is, once it is known. */
    val installedId: String? = null,
    /** No source knows the file. */
    val unknown: Boolean = false,
    /** A source knows it and could not be asked for its builds. */
    val failed: Boolean = false,
    /** The build that is being put in. */
    val swappingTo: String? = null,
)

/** How a batch of updates is going. It is the app's work, and goes on when the screen that started it is gone. */
data class FilesRun(
    val total: Int,
    val done: Int,
    /** The file being worked on. */
    val current: String?,
    /** The files that did not land. The rest did. */
    val failed: List<String>,
    val finished: Boolean,
)
