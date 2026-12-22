package dev.hivens.packs.api

import java.nio.file.Path

/**
 * Where installed packs keep their files: a folder each, under `instances` in the launcher's data folder.
 *
 * For a pack that has its record, [PackInstance.folderIn] answers. This is for the ones that do not have it
 * yet, such as an install choosing its folder, and for whoever goes over all of them.
 */
object InstanceFolders {
    /** The folder every pack's folder sits in. */
    fun under(dataDir: Path): Path = dataDir.resolve("instances")

    /** The folder of the pack whose record names [instanceDirName]. */
    fun of(dataDir: Path, instanceDirName: String): Path = under(dataDir).resolve(instanceDirName)
}
