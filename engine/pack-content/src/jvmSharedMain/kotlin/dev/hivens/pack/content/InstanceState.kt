package dev.hivens.pack.content

/**
 * What an instance says about itself rather than about its content, kept beside its files.
 *
 * None of these is a manifest path, so a scan never sees them and nothing that works from the manifest can
 * put them back. A snapshot carries [FILES] by name: without them a rollback restores the files of one build
 * under the roster of another, and where the record holds no baseline to outrank it, that roster is the next
 * launch's delete list.
 *
 * Each is published by replacing the file and never by writing into it. The snapshot holds it by a hardlink,
 * so a writer that reuses the inode rewrites the snapshot's copy along with the live one.
 */
object InstanceState {
    /** The names `mods/` may hold, written by a sync or an update and enforced at launch. */
    const val ROSTER = ".nexira-mods"

    /** Which source the last sync ran against. */
    const val SYNC_SOURCE = ".nexira-sync-source"

    /** The resource packs the installed build switches on, see [ResourcePackChoice]. */
    const val RESOURCE_PACKS = ".nexira-resourcepacks"

    val FILES: List<String> = listOf(ROSTER, SYNC_SOURCE, PendingVariants.FILE_NAME, RESOURCE_PACKS)
}
