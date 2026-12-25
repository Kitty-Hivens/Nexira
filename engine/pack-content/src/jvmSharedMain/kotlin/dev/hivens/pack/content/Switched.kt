package dev.hivens.pack.content

import dev.hivens.files.DirectoryLock
import dev.hivens.files.fileOpRetry
import dev.hivens.files.resolveWithinRoot
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * The files of a pack that can be switched off, as they lie under [folder] and as they are put there: a file that is off
 * keeps its bytes under its [OffName].
 */
class Switched(private val folder: Path) {

    /**
     * How the file at [path] lies now: on under its own name, off where only its off name is there, null where neither is.
     * A mod always answers null: whether one nobody chose about is on is the build's to say and not the folder's.
     */
    fun placed(path: String): Boolean? = when {
        path.startsWith(MODS) -> null
        Files.exists(folder.resolve(path)) -> true
        Files.exists(folder.resolve(OffName.of(path))) -> false
        else -> null
    }

    /**
     * Gives every file in [on] the name its value asks for, and answers with those that could not be moved now.
     *
     * No network: the bytes are there, and a file that is missing under both names is left for a sync to fetch. A move that
     * outlasts the retries is held by a running game, which on Windows keeps its jars and the packs it has selected open. It
     * is written down for the next launch ([PendingVariants]), since nothing else would come back to it.
     *
     * Callers hold [DirectoryLock] for the pack.
     */
    fun apply(on: Map<String, Boolean>): List<String> {
        val failed = ArrayList<PendingVariants.Op>()
        val settled = ArrayList<String>()
        for ((path, wanted) in on) {
            if (!OffName.appliesTo(path)) continue
            val own = resolveWithinRoot(folder, path, path)
            val off = resolveWithinRoot(folder, OffName.of(path), path)
            val from = if (wanted) off else own
            val to = if (wanted) own else off
            val name = path.removePrefix(MODS)
            when {
                // Where the choice wants it already, so what an earlier attempt left owed about it no longer stands.
                !Files.exists(from) -> settled += name
                // Both names are there: the sync that fetched the copy owns that case and has written down what it left.
                Files.exists(to) -> Unit
                else -> runCatching { fileOpRetry("switch $path") { Files.move(from, to, StandardCopyOption.REPLACE_EXISTING) } }
                    .onSuccess { settled += name }
                    .onFailure {
                        failed += PendingVariants.Op.Move(from.fileName.toString(), to.fileName.toString(), dir = path.substringBefore('/'))
                        log.warn("{} is still held after retries, it is switched at the next launch", path)
                    }
            }
        }
        PendingVariants.update(folder, set = failed, cleared = settled)
        return failed.map { it.key }
    }

    private companion object {
        const val MODS = "mods/"
        val log = LoggerFactory.getLogger(Switched::class.java)
    }
}
