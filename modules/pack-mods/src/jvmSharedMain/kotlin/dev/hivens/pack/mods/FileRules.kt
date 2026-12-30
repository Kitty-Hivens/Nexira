package dev.hivens.pack.mods

import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.pack.content.ContentKind
import dev.hivens.pack.content.ContentRef
import dev.hivens.pack.content.folderName
import dev.hivens.pack.mods.api.FilePicture
import dev.hivens.pack.mods.api.FileRef
import dev.hivens.pack.mods.api.FileWarning
import dev.hivens.pack.scan.DependencyIssue
import dev.hivens.pack.scan.InstalledContent
import dev.hivens.packs.api.BuildEntry
import dev.hivens.packs.api.EntryProblem
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

/**
 * What may be done to one file. [on] is the pack's word for an optional mod, which can be ahead of the name on disk.
 * [optional] says a switch goes through the pack's choice and not through a rename. A mod the pack requires has no
 * switch, and neither has a resource or shader pack, which is selected in the game.
 */
internal data class FileRules(val on: Boolean, val canSwitch: Boolean, val optional: Boolean, val canDelete: Boolean, val problem: EntryProblem? = null)

/**
 * [entry] is the build's entry for the file, null where the build does not name it or its source does not say what it
 * contains. [personOwns] says the file is the person's. [packFile] is a file the installed build names, known without its
 * contents: what locks a pack's own resource pack offline.
 *
 * A resource or shader pack the person put there is theirs in any pack. One the pack ships is not deleted from here, since
 * the next sync would put it back.
 */
internal fun fileRules(
    file: InstalledContent,
    entry: BuildEntry?,
    personOwns: Boolean,
    chosen: Boolean?,
    problems: List<EntryProblem> = emptyList(),
    packFile: Boolean = false,
): FileRules {
    val free = personOwns || (file.kind != ContentKind.Mod && entry == null && !packFile)
    val optional = entry?.switchable == true
    return FileRules(
        on = when {
            optional -> chosen ?: file.enabled
            entry != null -> true
            else -> file.enabled
        },
        canSwitch = (free && file.kind == ContentKind.Mod) || optional,
        optional = optional,
        canDelete = free,
        problem = problems.firstOrNull().takeIf { entry != null },
    )
}

/**
 * A mod names itself. A resource or shader pack has no field for a name, and is called what its build calls it, or its
 * project, or by its file where neither says.
 */
internal fun fileTitle(file: InstalledContent, project: ProjectDetails?, entry: BuildEntry? = null): String =
    listOf(entry?.title, project?.title).firstOrNull { file.kind != ContentKind.Mod && !it.isNullOrBlank() } ?: file.displayName

/** Two folders can hold files of one name, so the kind is in the key. */
internal fun contentKey(kind: ContentKind, fileName: String): String = "$kind:$fileName"

internal val InstalledContent.key: String get() = contentKey(kind, fileName)
internal val InstalledContent.ref: ContentRef get() = ContentRef(kind, fileName)
internal fun InstalledContent.toRef(): FileRef = FileRef(kind.toProjectKind(), fileName)

/** Where the file lies under the pack's folder while it is on, which is how a build names it. */
internal val InstalledContent.packPath: String get() = "${kind.folderName()}/$fileName"

/**
 * The paths a pack recorded as row keys, what has no row dropped. Null stays null: "the pack placed nothing here" and
 * "nobody knows what the pack placed" lead to opposite ends.
 */
internal fun placedKeysFrom(paths: Set<String>?): Set<String>? =
    paths?.mapNotNullTo(HashSet()) { path -> kindOfDest(path)?.let { contentKey(it, path.substringAfterLast('/')) } }

/** The folder a file of a build lands in, or null when it lands elsewhere. */
internal fun kindOfDest(dest: String): ContentKind? = ContentKind.entries.firstOrNull { it.folderName() == dest.substringBefore('/') }

internal fun DependencyIssue.toWarning(nameOf: (id: String) -> String): FileWarning = when (this) {
    is DependencyIssue.Missing -> FileWarning.Missing(requirement.id)
    is DependencyIssue.WrongVersion -> FileWarning.WrongVersion(nameOf(requirement.id), requirement.ranges, installed)
}

internal fun ContentKind.toProjectKind(): ProjectKind = when (this) {
    ContentKind.Mod -> ProjectKind.Mod
    ContentKind.ResourcePack -> ProjectKind.ResourcePack
    ContentKind.ShaderPack -> ProjectKind.ShaderPack
}

internal fun ProjectKind.toContentKind(): ContentKind = when (this) {
    ProjectKind.Mod -> ContentKind.Mod
    ProjectKind.ResourcePack -> ContentKind.ResourcePack
    ProjectKind.ShaderPack -> ContentKind.ShaderPack
}

/**
 * Pictures found for files, kept for the life of the app. Finding one means a digest of the file, and a folder of a
 * hundred and fifty mods was read whole at every visit. By the file and its size, so one replaced by an update is looked
 * for anew.
 */
internal class FilePictures {
    private val found = ConcurrentHashMap<String, FilePicture>()

    operator fun get(key: String): FilePicture? = found[key]

    operator fun set(key: String, picture: FilePicture) {
        found[key] = picture
    }
}

/** The pack is in the key, because two of them can hold one file under one name. */
internal fun pictureKey(folder: Path, file: InstalledContent): String = "${folder.normalize()}|${file.key}|${file.sizeBytes}"
