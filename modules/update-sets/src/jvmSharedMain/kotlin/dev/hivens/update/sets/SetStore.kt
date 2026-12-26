package dev.hivens.update.sets

import dev.hivens.files.AtomicFiles
import dev.hivens.files.deleteTree
import dev.hivens.files.resolveWithinRoot
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText

private val log = LoggerFactory.getLogger("dev.hivens.update.sets.SetStore")

/** Where under a set's directory its files are, apart from the index kept beside them. */
private const val FILES = "files"

/**
 * A set of the launcher as it is installed: [name], the [files] it runs from, and the [index] it was made from, kept
 * beside them with its signature so the wrapper can check it again before it runs the set.
 */
class InstalledSet(val name: String, val dir: Path, val index: ReleaseIndex) {
    val files: Path get() = dir.resolve(FILES)

    /** This set's layer of [id], or null where it has none. */
    fun layer(id: String): Layer? = index.layers.firstOrNull { it.id == id }
}

/**
 * The sets of the launcher kept under [root], `<dataDir>/app`: the one that runs ([current]), the one before it
 * ([previous]), kept to fall back to, and the one being made.
 *
 * A set is made whole beside the running one and only then switched to, by rewriting one pointer, so an update cut off
 * at any point leaves the running set as it was. A layer the running set already holds, the same archive by its
 * SHA-256, is linked or copied from it and not fetched. Making a set again after an interruption takes up from the
 * layers it had finished.
 */
class SetStore(val root: Path) {
    private val sets = root.resolve("sets")
    private val staging = root.resolve("staging")
    private val currentPointer = root.resolve("current")
    private val previousPointer = root.resolve("previous")

    /** Where a fetcher puts the archive of a layer while it comes, kept across runs so a fetch can resume. */
    val downloads: Path = root.resolve("downloads")

    /** The set that runs, or null where none was made yet and the wrapper runs what it carries. */
    fun current(): InstalledSet? = pointed(currentPointer)

    /** The set before [current], kept to fall back to. */
    fun previous(): InstalledSet? = pointed(previousPointer)

    /** The set named [name], or null where there is none or it cannot be read. */
    fun set(name: String): InstalledSet? {
        val dir = sets.resolve(name)
        if (!SET_NAME.matches(name) || !dir.isDirectory()) return null
        val index = runCatching { ReleaseIndex.json.decodeFromString(ReleaseIndex.serializer(), dir.resolve(INDEX).readText()) }.getOrNull() ?: return null
        return InstalledSet(name, dir, index)
    }

    /**
     * Why the installed launcher starts [version] no more, or null where it may start: there is no set of it, or one of
     * them was not given up.
     */
    fun givenUp(version: String): GivenUp? {
        val reasons = setsOf(version).map { it.givenUp() }
        return if (null in reasons) null else reasons.firstOrNull()
    }

    /** Lets the installed launcher start [version] again. A set whose index did not check is dropped, so that it is made anew. */
    fun allowAgain(version: String) {
        for (set in setsOf(version)) {
            if (set.givenUp()?.cause == GivenUp.Cause.Refused) drop(set.dir) else set.forgetGivenUp()
        }
    }

    private fun setsOf(version: String): List<InstalledSet> =
        if (sets.isDirectory()) sets.listDirectoryEntries().mapNotNull { set(it.name) }.filter { it.index.version == version } else emptyList()

    private fun pointed(pointer: Path): InstalledSet? =
        if (pointer.exists()) runCatching { pointer.readText().trim() }.getOrNull()?.let(::set) else null

    /**
     * Makes the set [index] describes, from its signed bytes [indexBytes] and [signature], and returns it without
     * switching to it. Each layer the [current] set holds unchanged is taken from it, and every other is fetched by
     * [fetch] into the file it is handed, which the fetcher fills with the layer's asset and may resume, then
     * unpacked and checked file by file. [onLayer] hears each layer as it is done.
     *
     * Throws where a layer cannot be had, leaving the running set untouched and the layers already made for the next
     * attempt.
     */
    suspend fun assemble(
        index: ReleaseIndex,
        indexBytes: ByteArray,
        signature: ByteArray,
        fetch: suspend (layer: Layer, into: Path) -> Unit,
        onLayer: (layer: Layer, reused: Boolean) -> Unit = { _, _ -> },
    ): InstalledSet {
        val name = nameOf(index, indexBytes)
        set(name)?.let { return it }
        val running = current()
        val work = staging.resolve(name)
        val files = work.resolve(FILES)
        Files.createDirectories(files)
        Files.createDirectories(downloads)
        val doneFile = work.resolve(DONE)
        val done = readDone(doneFile).toMutableSet()

        for (layer in index.layers) {
            if (layer.sha256 in done) {
                onLayer(layer, false)
                continue
            }
            val held = running?.layer(layer.id)?.takeIf { it.sha256 == layer.sha256 }
            if (held != null) {
                reuse(layer, running.files, files)
                onLayer(layer, true)
            } else {
                val archive = downloads.resolve("${layer.sha256}.layer")
                fetch(layer, archive)
                val sha = sha256Of(archive)
                if (sha != layer.assetSha256) {
                    Files.deleteIfExists(archive)
                    throw IOException("the asset of '${layer.id}' is $sha, the index says ${layer.assetSha256}")
                }
                LayerBlob.open(layer, archive).use { LayerBlob.unpack(layer, it, files) }
                Files.deleteIfExists(archive)
                onLayer(layer, false)
            }
            done += layer.sha256
            AtomicFiles.writeString(doneFile, ReleaseIndex.json.encodeToString(Done.serializer(), Done(done)))
        }

        Files.write(work.resolve(INDEX), indexBytes)
        Files.write(work.resolve(SIGNATURE), signature)
        Files.deleteIfExists(doneFile)
        Files.createDirectories(sets)
        val target = sets.resolve(name)
        Files.move(work, target, StandardCopyOption.ATOMIC_MOVE)
        return checkNotNull(set(name)) { "the set $name was made and cannot be read" }
    }

    /** Runs [name] from the next start on, keeping the set that ran so far to fall back to. */
    fun switchTo(name: String) {
        checkNotNull(set(name)) { "there is no set $name to switch to" }
        val running = current()?.name
        if (running == name) return
        if (running != null) AtomicFiles.writeString(previousPointer, running)
        AtomicFiles.writeString(currentPointer, name)
    }

    /** Falls back to the set before the current one, for a set that would not start. Returns whether there was one. */
    fun rollback(): Boolean {
        val back = previous() ?: return false
        val failed = current()?.name
        AtomicFiles.writeString(currentPointer, back.name)
        if (failed != null && failed != back.name) Files.deleteIfExists(previousPointer)
        return true
    }

    /**
     * Drops every set but the current and the previous one, what was being made for any other release than [keeping],
     * and archives in [downloads] none of [keeping]'s layers name. The sets of the version [running] stay as well: a
     * launcher left open over two updates runs from a set neither pointer names, and still opens files of it.
     */
    fun prune(keeping: ReleaseIndex? = null, running: String? = null) {
        val keep = setOfNotNull(current()?.name, previous()?.name) + running?.let { setsOf(it).map(InstalledSet::name) }.orEmpty()
        if (sets.isDirectory()) sets.listDirectoryEntries().filter { it.name !in keep }.forEach(::drop)
        val making = keeping?.let { k -> k.layers.map { it.sha256 }.toSet() }.orEmpty()
        if (staging.isDirectory()) staging.listDirectoryEntries().filter { keeping == null || !it.name.startsWith("${keeping.version}-") }.forEach(::drop)
        if (downloads.isDirectory()) downloads.listDirectoryEntries().filter { it.name.removeSuffix(".layer").removeSuffix(".part") !in making }.forEach(::drop)
    }

    /** Hard links each file of [layer] from [from] into [into], and copies it where a link cannot be made. */
    private fun reuse(layer: Layer, from: Path, into: Path) {
        for ((path, file) in layer.files) {
            val source = resolveWithinRoot(from, path)
            val target = resolveWithinRoot(into, path)
            target.parent?.let { Files.createDirectories(it) }
            Files.deleteIfExists(target)
            try {
                Files.createLink(target, source)
            } catch (_: Exception) {
                // A phone refuses hard links in an app's own data, and some file systems have none.
                Files.copy(source, target)
            }
            if (file.executable) target.toFile().setExecutable(true, false)
        }
    }

    private fun readDone(file: Path): Set<String> =
        if (file.exists()) runCatching { ReleaseIndex.json.decodeFromString(Done.serializer(), file.readText()).layers }.getOrDefault(emptySet()) else emptySet()

    @Serializable
    private data class Done(val layers: Set<String>)

    companion object {
        /** The folder under the data directory the sets are kept in. */
        const val DIR: String = "app"

        private const val INDEX = "index.json"
        private const val SIGNATURE = "index.sig"
        private const val DONE = "done.json"
        private val SET_NAME = Regex("""[0-9A-Za-z.+-]+""")

        /** The name of the set [index] makes: its version and a short digest of the signed index, so two builds of one version differ. */
        fun nameOf(index: ReleaseIndex, indexBytes: ByteArray): String =
            "${index.version}-${MessageDigest.getInstance("SHA-256").digest(indexBytes).toHex().take(12)}"
    }
}

private fun sha256Of(file: Path): String {
    val digest = MessageDigest.getInstance("SHA-256")
    Files.newInputStream(file).use { input ->
        val buffer = ByteArray(1 shl 16)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    return digest.digest().toHex()
}

private fun drop(path: Path) {
    runCatching { deleteTree(path) }.onFailure { log.warn("Could not delete {}", path, it) }
}
