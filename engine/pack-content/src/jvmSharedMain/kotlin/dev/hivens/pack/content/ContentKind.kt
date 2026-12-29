package dev.hivens.pack.content

/** What kind of thing sits in an instance folder: a mod, a resource pack or a shader pack. */
enum class ContentKind { Mod, ResourcePack, ShaderPack }

/** The folder a kind lives in, relative to the instance. */
fun ContentKind.folderName(): String = when (this) {
    ContentKind.Mod          -> "mods"
    ContentKind.ResourcePack -> "resourcepacks"
    ContentKind.ShaderPack   -> "shaderpacks"
}

/**
 * One installed file: what folder it lives in and what it is called, always by its own name, see [OffName].
 * The scan, the update check and the replace all speak this, so a file cannot be matched to the wrong row
 * by a bare string.
 */
data class ContentRef(val kind: ContentKind, val fileName: String)

/** Where the file sits inside an instance, as the pack's own record writes paths. */
fun ContentRef.relativePath(): String = "${kind.folderName()}/$fileName"
