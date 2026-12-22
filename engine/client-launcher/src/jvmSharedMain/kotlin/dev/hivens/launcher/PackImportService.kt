package dev.hivens.launcher

import dev.hivens.packs.api.PackInstance
import dev.hivens.launcher.curseforge.CurseForgeZipInstaller
import dev.hivens.launcher.mrpack.MrpackInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Path
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * Imports a pack from a local archive the user picked (or handed to Nexira via
 * a file association later). Routes by [detectPackArchiveKind], which sniffs the
 * zip's index entry rather than the file extension: a Modrinth `.mrpack` carries
 * `modrinth.index.json`, a CurseForge export carries `manifest.json`. Modrinth
 * imports install fully; CurseForge is best-effort (F2) because resolving its
 * file ids needs the CF API.
 */
class PackImportService(
    private val mrpackInstaller: MrpackInstaller,
    private val cfInstaller: CurseForgeZipInstaller,
) {
    private val log = LoggerFactory.getLogger(PackImportService::class.java)

    suspend fun import(
        file: Path,
        onReserveDir: (Path) -> Unit = {},
        progress: (current: Int, total: Int, filename: String) -> Unit = { _, _, _ -> },
    ): PackInstance {
        val kind = withContext(Dispatchers.IO) { detectPackArchiveKind(file) }
        log.info("import: {} detected as {}", file.fileName, kind)
        return when (kind) {
            PackArchiveKind.Mrpack -> mrpackInstaller.install(file, source = null, onReserveDir = onReserveDir, progress = progress)
            PackArchiveKind.CurseForge -> cfInstaller.install(file, onReserveDir, progress)
            PackArchiveKind.Unknown -> throw PackArchiveRefused(
                ArchiveFault.NotAPack,
                "Unrecognized pack archive '${file.fileName}': expected a Modrinth .mrpack " +
                    "(modrinth.index.json) or a CurseForge export (manifest.json)",
            )
        }
    }
}

/** Why a file picked for an import is no pack to import. */
enum class ArchiveFault {
    /** It does not open as an archive: cut short, still being written, or damaged. */
    Damaged,

    /** It opens, and holds no pack. */
    NotAPack,
}

/** An import refused for the file itself, before anything of it was unpacked. */
class PackArchiveRefused(val fault: ArchiveFault, message: String, cause: Throwable? = null) : IOException(message, cause)

internal enum class PackArchiveKind { Mrpack, CurseForge, Unknown }

/** Classify a pack archive by the index file at its root (extension-agnostic). */
internal fun detectPackArchiveKind(file: Path): PackArchiveKind = try {
    ZipFile(file.toFile()).use { zip ->
        when {
            zip.getEntry("modrinth.index.json") != null -> PackArchiveKind.Mrpack
            zip.getEntry("manifest.json") != null -> PackArchiveKind.CurseForge
            else -> PackArchiveKind.Unknown
        }
    }
} catch (e: ZipException) {
    throw PackArchiveRefused(ArchiveFault.Damaged, "'${file.fileName}' does not open as an archive: ${e.message}", e)
}
