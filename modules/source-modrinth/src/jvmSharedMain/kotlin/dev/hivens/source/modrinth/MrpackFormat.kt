package dev.hivens.source.modrinth

import dev.hivens.packs.api.PackFormat
import dev.hivens.packs.api.PackFormatContribution
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.readingArchive
import dev.hivens.services.LevelServices
import dev.hivens.services.get
import java.nio.file.Path
import java.util.zip.ZipFile

/** Modrinth's `.mrpack` as a format of a pack, for a file a person has rather than a build of the catalogue. */
object MrpackFormat : PackFormatContribution {
    override val id: String = "mrpack"
    override val label: String = ModrinthPackSource.LABEL
    override val endings: List<String> = listOf("mrpack")

    override fun open(services: LevelServices): PackFormat = Reader(services.get<MrpackInstaller>())

    private class Reader(private val installer: MrpackInstaller) : PackFormat {
        override fun holds(file: Path): Boolean =
            readingArchive(file.fileName.toString()) { ZipFile(file.toFile()).use { it.getEntry("modrinth.index.json") != null } }

        override suspend fun install(file: Path, onReserveDir: (Path) -> Unit, progress: (current: Int, total: Int, filename: String) -> Unit): PackInstance =
            installer.install(file, source = null, onReserveDir = onReserveDir, progress = progress)
    }
}
