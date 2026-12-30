package dev.hivens.packs

import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.ofKind
import dev.hivens.packs.api.ArchiveFault
import dev.hivens.packs.api.PackArchiveRefused
import dev.hivens.packs.api.PackFormat
import dev.hivens.packs.api.PackFormatContribution
import dev.hivens.packs.api.PackInstance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.io.path.extension

/** Imports a pack out of a file, in whichever of the formats among [taken] holds it. */
class PackArchives(private val taken: StateFlow<List<TakenContribution<ModuleContribution>>>) {

    suspend fun import(
        file: Path,
        onReserveDir: (Path) -> Unit = {},
        progress: (current: Int, total: Int, filename: String) -> Unit = { _, _, _ -> },
    ): PackInstance {
        val format = withContext(Dispatchers.IO) { formatOf(file) }
            ?: throw PackArchiveRefused(ArchiveFault.NotAPack, "'${file.fileName}' is of no format this launcher reads")
        return format.install(file, onReserveDir, progress)
    }

    private fun formatOf(file: Path): PackFormat? {
        val ending = file.extension.lowercase()
        return taken.value.ofKind<PackFormatContribution>()
            .sortedByDescending { ending in it.item.endings }
            .firstNotNullOfOrNull { claimed(it, file) }
    }

    /** The format of [brought] where it holds [file]. One that breaks over a file is passed over, and the others are still asked. */
    private fun claimed(brought: TakenContribution<PackFormatContribution>, file: Path): PackFormat? = try {
        brought.item.open(brought.services).takeIf { it.holds(file) }?.also { log.info("import: {} is read by {}", file.fileName, brought.moduleId) }
    } catch (e: PackArchiveRefused) {
        throw e
    } catch (e: Exception) {
        log.warn("The format '{}' of '{}' could not look at {}", brought.item.id, brought.moduleId, file.fileName, e)
        null
    } catch (e: LinkageError) {
        log.warn("The format '{}' of '{}' does not fit this launcher", brought.item.id, brought.moduleId, e)
        null
    }

    companion object {
        private val log = LoggerFactory.getLogger(PackArchives::class.java)

        /** What the files of the formats among [taken] end in. */
        fun endingsOf(taken: List<TakenContribution<ModuleContribution>>): List<String> =
            taken.ofKind<PackFormatContribution>().flatMap { it.item.endings }.distinct()
    }
}
