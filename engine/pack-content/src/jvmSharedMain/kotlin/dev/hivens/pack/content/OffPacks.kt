package dev.hivens.pack.content

import dev.hivens.files.AtomicFiles
import dev.hivens.files.DirectoryLock
import dev.hivens.files.fileOpRetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/**
 * The resource and shader packs an earlier launcher kept switched off under their [OffName].
 *
 * A pack that lies in its folder does nothing until it is selected in the game, so the launcher has no switch for one, and a
 * file left under its off name could not be reached from anywhere.
 */
object OffPacks {
    private val log = LoggerFactory.getLogger(OffPacks::class.java)

    private val DIRS = listOf(ContentKind.ResourcePack, ContentKind.ShaderPack).map { it.folderName() }

    /**
     * Gives each its own name back and takes it out of what is selected in the game, which keeps the name of a missing one
     * in some versions and would switch it on: resource packs in the options, shaders with the mod that draws them. One whose own name is taken stays as it lies.
     *
     * Callers hold [DirectoryLock] for the pack.
     *
     * @return the paths given back, by their own names.
     */
    fun putBack(clientDir: Path): List<String> {
        val off = DIRS.flatMap { dir -> offIn(clientDir, dir) }
        if (off.isEmpty()) return emptyList()
        deselect(clientDir, off.filter(OffName::isResourcePack).mapTo(HashSet()) { it.substringAfterLast('/') })
        deselectShaders(clientDir, off.filterNot(OffName::isResourcePack).mapTo(HashSet()) { it.substringAfterLast('/') })
        return off.filter { path ->
            runCatching { fileOpRetry("put back $path") { Files.move(clientDir.resolve(OffName.of(path)), clientDir.resolve(path)) } }
                .onFailure { log.warn("{} could not be given its own name back", path, it) }
                .isSuccess
        }
    }

    /** [putBack] under the pack's lock, for a caller that does not hold it. */
    suspend fun putBackLocked(clientDir: Path): List<String> = withContext(Dispatchers.IO) {
        DirectoryLock.withLock(clientDir) { putBack(clientDir) }
    }

    /**
     * [putBack] where the pack's lock is free now, and nothing where something holds it. For a screen, which would wait for
     * as long as an update downloads, and an update and a repair put the packs back themselves.
     */
    suspend fun putBackIfFree(clientDir: Path): List<String> = withContext(Dispatchers.IO) {
        DirectoryLock.tryWithLock(clientDir) { putBack(clientDir) }.orEmpty()
    }

    private fun offIn(clientDir: Path, dir: String): List<String> {
        val folder = clientDir.resolve(dir)
        if (!Files.isDirectory(folder)) return emptyList()
        return Files.newDirectoryStream(folder, "*${OffName.SUFFIX}").use { files -> files.map { "$dir/${OffName.own(it.fileName.toString())}" } }
            .filter { OffName.isPackArchive(it) && !Files.exists(clientDir.resolve(it)) }
            .sorted()
    }

    /** The mods that draw shaders keep the pack they draw in a file of their own, and draw it again as soon as it is there. */
    private fun deselectShaders(clientDir: Path, names: Set<String>) {
        if (names.isEmpty()) return
        for ((path, off) in SHADER_CHOICES) {
            val file = clientDir.resolve(path)
            if (!Files.isRegularFile(file)) continue
            runCatching {
                val kept = Properties().apply { Files.newBufferedReader(file).use(::load) }
                if (kept.getProperty("shaderPack") !in names) return@runCatching
                val (key, value) = off
                val lines = Files.readAllLines(file).filterNot { it.trimStart().substringBefore('=').trim() == key }
                AtomicFiles.writeString(file, (lines + "$key=$value").joinToString("\n", postfix = "\n"))
            }.onFailure { log.warn("{} could not be read or written, so shaders given back may come on", file, it) }
        }
    }

    /** Where each keeps its choice, and what it says when it draws none. OptiFine, Iris and Oculus. */
    private val SHADER_CHOICES = mapOf(
        "optionsshaders.txt" to ("shaderPack" to "OFF"),
        "config/iris.properties" to ("enableShaders" to "false"),
        "config/oculus.properties" to ("enableShaders" to "false"),
    )

    private fun deselect(clientDir: Path, names: Set<String>) {
        val options = clientDir.resolve(ResourcePackChoice.OPTIONS)
        if (names.isEmpty() || !Files.isRegularFile(options)) return
        runCatching {
            val before = Files.readAllBytes(options)
            val after = ResourcePackChoice.without(before, names)
            if (!after.contentEquals(before)) AtomicFiles.writeBytes(options, after)
        }.onFailure { log.warn("{} could not be read or written, so a pack given back may come on", options, it) }
    }
}
