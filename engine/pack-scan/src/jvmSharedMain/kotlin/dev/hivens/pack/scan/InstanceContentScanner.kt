package dev.hivens.pack.scan

import dev.hivens.pack.content.ContentKind
import dev.hivens.pack.content.folderName
import dev.hivens.pack.content.OffName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.stream.Collectors
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/**
 * The archives already said to be unreadable this run.
 *
 * A pack's folder is scanned several times for one opening of its page, by more than
 * one scanner, and each scan said the same broken archive again. An archive is known
 * by its path, size and modification time, so one replaced on disk is a new archive
 * and is said again.
 */
private object UnreadableArchives {
    private val seen: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Whether [file] is said to be unreadable for the first time this run. */
    fun firstSighting(file: Path): Boolean {
        val stamp = runCatching { "${Files.size(file)}:${Files.getLastModifiedTime(file).toMillis()}" }.getOrDefault("")
        return seen.add("${file.toAbsolutePath().normalize()}|$stamp")
    }
}

/**
 * Reads what is installed under an instance, whatever source the pack came from: the
 * `mods/`, `resourcepacks/` and `shaderpacks/` folders, parsing each archive's
 * own metadata for a display name, version and icon, see [ArchiveReader]. One corrupt
 * archive is logged and skipped.
 */
class InstanceContentScanner(
    private val cache: ContentScanCache? = null,
    /**
     * Bounds an extracted icon (a declared logo can be a multi-MB PNG drawn at list-row size), or drops it with
     * null. See [IconFit] for the bound, which is what runs unless a test hands in its own.
     */
    icons: (ByteArray) -> ByteArray? = IconFit()::fit,
) {

    private val log = LoggerFactory.getLogger(InstanceContentScanner::class.java)
    private val archives = ArchiveReader(icons)

    suspend fun scan(instanceDir: Path): List<InstalledContent> = scanReport(instanceDir).items

    /** [scan], with the archives it skipped named rather than only logged. */
    suspend fun scanReport(instanceDir: Path): ScanReport = withContext(Dispatchers.IO) {
        val unreadable = mutableListOf<Path>()
        val items = buildList {
            addAll(scanArchives(instanceDir.resolve("mods"), ContentKind.Mod, unreadable))
            addAll(scanArchives(instanceDir.resolve("resourcepacks"), ContentKind.ResourcePack, unreadable))
            addAll(scanArchives(instanceDir.resolve("shaderpacks"), ContentKind.ShaderPack, unreadable))
        }.sortedBy { it.displayName.lowercase() }
        // Drop cache entries for files that disappeared since the last scan (a removed
        // mod). Edits overwrite in place (same key), so only deletions leave orphans.
        cache?.let { c ->
            val current = items.mapTo(HashSet()) {
                instanceDir.resolve(it.kind.folderName()).resolve(it.fileName).normalize().toString()
            }
            c.retain(instanceDir.normalize().toString() + File.separator, current)
        }
        ScanReport(items, unreadable)
    }

    /**
     * The mods folder alone, for a question about mods: the dependency check before
     * a launch has no use for resource and shader packs. Checks for cancellation
     * between archives, so a stopped launch does not finish reading the folder.
     */
    suspend fun scanMods(instanceDir: Path): List<InstalledContent> = withContext(Dispatchers.IO) {
        scanArchives(instanceDir.resolve(ContentKind.Mod.folderName()), ContentKind.Mod, unreadable = null) { ensureActive() }
    }

    private fun scanArchives(
        dir: Path,
        kind: ContentKind,
        unreadable: MutableList<Path>?,
        beforeEach: () -> Unit = {},
    ): List<InstalledContent> {
        if (!dir.isDirectory()) return emptyList()
        val files = Files.list(dir).use { stream ->
            stream.filter { it.isRegularFile() && isArchive(it.name) }.collect(Collectors.toList())
        }
        // An item on disk under both of its names is one item: the loadable one,
        // which is what the game reads. Listed twice, the two rows carried one
        // identity, which Compose rejects as a duplicate key and the icon cache
        // fought over as one slot with two sizes.
        val loadable = files.mapTo(HashSet()) { it.name }
        return files
            .filterNot { OffName.isOff(it.name) && OffName.own(it.name) in loadable }
            .mapNotNull {
                beforeEach()
                runCatching { read(it, kind) }.getOrElse { e ->
                    if (UnreadableArchives.firstSighting(it)) {
                        log.warn("Skipping unreadable content at {}: {}", it, e.message)
                    } else {
                        log.debug("Skipping unreadable content at {} again: {}", it, e.message)
                    }
                    unreadable?.add(it)
                    null
                }
            }
    }

    private fun isArchive(name: String): Boolean {
        val base = OffName.own(name)
        return base.endsWith(".jar") || base.endsWith(".zip")
    }

    /**
     * One archive's own metadata, without walking the folder it sits in.
     *
     * The project page needs exactly this for the single file it was opened on,
     * and scanning an instance carrying two hundred mods to find one of them is
     * work nobody asked for. Same parser, same answer, one file.
     */
    fun read(file: Path, kind: ContentKind): InstalledContent {
        val rawName = file.name
        val enabled = !OffName.isOff(rawName)
        val fileName = OffName.own(rawName)
        val size = Files.size(file)
        val mtime = Files.getLastModifiedTime(file).toMillis()
        // Key on the canonical (enabled) path so an optional-toggle rename keeps the
        // entry. Validate by size+mtime so a real content change re-parses.
        val cacheKey = file.parent.resolve(fileName).normalize().toString()

        val hit = cache?.lookup(cacheKey, size, mtime)
        val meta = if (hit != null) hit.meta else archives.read(file, kind).also { cache?.put(cacheKey, size, mtime, it) }
        // A resource pack or a shader keeps its version in its file name alone: its own metadata has no field for one.
        val named = if (kind == ContentKind.Mod) null else packNameAndVersion(fileName)
        return InstalledContent(
            kind        = kind,
            fileName    = fileName,
            displayName = meta?.name?.takeIf { it.isNotBlank() } ?: named?.first ?: prettyName(fileName),
            version     = meta?.version?.takeIf { it.isNotBlank() } ?: named?.second,
            description = meta?.description?.takeIf { it.isNotBlank() },
            enabled     = enabled,
            iconBytes   = meta?.icon,
            sizeBytes   = size,
            homepageUrl = meta?.homepageUrl?.takeIf { it.isNotBlank() },
            license     = meta?.license?.takeIf { it.isNotBlank() },
            authors     = meta?.authors.orEmpty(),
            dependencies = meta?.dependencies.orEmpty(),
            loaders = meta?.loaders.orEmpty(),
            gameVersions = meta?.gameVersions.orEmpty(),
            provides = meta?.provides.orEmpty(),
            requires = meta?.requires.orEmpty(),
        )
    }

    /** Drop the extension and trailing version/loader tokens so a bare filename reads cleaner. */
    private fun prettyName(fileName: String): String =
        fileName.removeSuffix(".jar").removeSuffix(".zip")
            .substringBefore("-mc")
            .replace(Regex("[-_]\\d.*$"), "")
            .replace('_', ' ')
            .trim()
            .ifBlank { fileName }

    /**
     * A pack's name and version told apart in its file name, the one place a resource pack or a shader keeps its
     * version. "Dark Skyblock v2.0c.cats" is "Dark Skyblock" at "v2.0c.cats", "BSL_v8.2.09" is "BSL" at "v8.2.09",
     * and "Faithful 32x" is all name: a trailing word counts as a version only when it starts with v or r before a
     * digit, or is a number with a dot in it. Minecraft's formatting codes are dropped, since a file named for the
     * game's own pack list carries them and they mean nothing here.
     */
    private fun packNameAndVersion(fileName: String): Pair<String, String?> {
        val bare = fileName.removeSuffix(".zip").removeSuffix(".jar")
            .replace(FORMATTING_CODE, "")
            .replace('_', ' ')
            .replace(SPACES, " ")
            .trim()
        val tail = PACK_VERSION_TAIL.find(bare) ?: return bare to null
        val name = tail.groupValues[1].trim()
        return if (name.isEmpty()) bare to null else name to tail.groupValues[2]
    }

    /** The mod ids [file] declares for itself, lower case, see [ArchiveReader.ownModIds]. */
    fun ownModIds(file: Path): Set<String> = archives.ownModIds(file)

    /** An icon [file] carries without declaring it, see [ArchiveReader.probeIcon]. */
    fun probeJarIcon(file: Path): ByteArray? = archives.probeIcon(file)

    private companion object {
        /** A Minecraft formatting code: the section sign and the one character after it. */
        val FORMATTING_CODE = Regex("§.")
        val SPACES = Regex("""\s+""")

        /** A name, a separator, and a version at the very end, in brackets or not. See [packNameAndVersion]. */
        val PACK_VERSION_TAIL = Regex("""^(.*?)[\s-]+[\[(]?([vVrR]\d[\w.+-]*|\d+\.\d[\w.+-]*)[\])]?$""")
    }
}
