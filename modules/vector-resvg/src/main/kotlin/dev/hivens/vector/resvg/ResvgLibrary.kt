package dev.hivens.vector.resvg

import dev.hivens.machine.Arch
import dev.hivens.machine.OS
import dev.hivens.machine.Platform
import org.slf4j.LoggerFactory
import java.lang.foreign.Arena
import java.lang.foreign.SymbolLookup
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile

/**
 * Where the library comes from, asked in one place.
 *
 * Three answers, in this order, and the order is the decision: a path somebody named, the bundle this
 * assembly carries, the copy the machine has. A named path is for a packager who wants the system's
 * library and for the probe that tests a freshly built one. The bundle comes next because it is the
 * version these bindings were written against, and a launcher that ships its own answer should use it
 * rather than whatever a distribution happens to carry. The machine's copy stays last so a build
 * assembled without the bundle still draws pictures, which is how this worked before anything shipped.
 *
 * A path that was named and will not load is not fallen through from: somebody said which library to use,
 * and quietly drawing with another one is how a person ends up measuring the wrong binary.
 *
 * Nothing here throws. No library at all is a provider that answers null, said once, as the contract
 * allows for in as many words.
 */
internal object ResvgLibrary {

    private val log = LoggerFactory.getLogger("dev.hivens.vector.resvg")

    /** Where a bundle sits in a jar, under the platform it was built for. */
    private const val RESOURCE_ROOT = "dev/hivens/vector/natives"

    /** A path to the library or to a directory holding it, as a property or as its environment twin. */
    private const val PROPERTY = "nexira.resvg.library"
    private const val ENVIRONMENT = "NEXIRA_RESVG_LIBRARY"

    /** The library, or null where this machine has none of the three. */
    fun open(): SymbolLookup? {
        val named = named()
        if (named != null) return load(named, "named by $PROPERTY")
        val deployed = runCatching { deployIfBundled() }
            .onFailure { log.warn("The resvg bundle could not be unpacked, falling through to the system's own copy", it) }
            .getOrNull()
        if (deployed != null) return load(deployed, "unpacked from this build's own bundle")
        return system()
    }

    private fun load(library: Path, how: String): SymbolLookup? =
        runCatching { SymbolLookup.libraryLookup(library, Arena.global()) }
            .onSuccess { log.info("resvg {}: {}", how, library) }
            .onFailure { log.warn("The resvg library {} would not load: {}", how, it.toString()) }
            .getOrNull()

    /**
     * The library the machine has, by the names each system gives it.
     *
     * Still here, and last, because a machine with resvg installed is a machine this works on with no
     * bundle at all, which is every Linux distribution that packages it and the way this ran before a
     * bundle existed.
     */
    private fun system(): SymbolLookup? {
        val names = when (OS.platform) {
            Platform.WINDOWS -> listOf("resvg.dll")
            Platform.MACOS -> listOf("libresvg.dylib")
            else -> listOf("libresvg.so.0", "libresvg.so")
        }
        return names.firstNotNullOfOrNull { name ->
            runCatching { SymbolLookup.libraryLookup(name, Arena.global()) }.getOrNull()
                ?.also { log.info("resvg found on the machine as {}", name) }
        }
    }

    /** What was looked for, for the one line said when nothing answered. */
    fun lookedIn(): String =
        "nothing named by $PROPERTY, no bundle for ${nativesPlatform()} in this build, nothing on the machine"

    /** The path a property or the environment names, as a file, or null where neither names one that exists. */
    private fun named(): Path? {
        val raw = System.getProperty(PROPERTY)?.takeIf { it.isNotBlank() }
            ?: System.getenv(ENVIRONMENT)?.takeIf { it.isNotBlank() }
            ?: return null
        val path = Path.of(raw)
        // A directory is taken as a bundle's own folder, which is what the natives workflow hands over:
        // it builds into a directory and names that, rather than naming the file inside it per platform.
        val file = if (path.isDirectory()) path.resolve(libraryName()) else path
        if (!file.isRegularFile()) {
            log.warn("{} names {}, which is not a file, so it is ignored", PROPERTY, file)
            return null
        }
        return file
    }

    /**
     * The bundle for this platform, unpacked into a cache and answered as the library inside it, or null
     * where this assembly carries no bundle.
     *
     * Unpacking is crash and race safe the way skinema's is, and for the same reasons: files land in a
     * staging directory that is renamed onto the fingerprint atomically, and losing that race to another
     * process means reusing their copy, which carries the same fingerprint and therefore the same bytes.
     * The fingerprint moves with the library, so an upgrade unpacks beside the old copy rather than over
     * a file some other process has mapped, which Windows would refuse outright.
     */
    internal fun deployIfBundled(): Path? =
        deploy(ResvgLibrary::class.java.classLoader, cacheRoot(), nativesPlatform())

    internal fun deploy(loader: ClassLoader, cacheRoot: Path, platform: String): Path? {
        val root = "$RESOURCE_ROOT/$platform"
        val index = loader.getResource("$root/index.txt") ?: return null
        val lines = index.readText().lines().map { it.trim() }.filter { it.isNotEmpty() }
        require(lines.size >= 2) { "the resvg bundle for $platform carries an index of ${lines.size} lines" }
        val fingerprint = lines.first()
        val files = lines.drop(1)

        val target = cacheRoot.resolve(fingerprint)
        val library = target.resolve(libraryName(platform))
        if (Files.isRegularFile(library)) return library

        Files.createDirectories(cacheRoot)
        val staging = Files.createTempDirectory(cacheRoot, ".unpack-")
        try {
            for (file in files) {
                // One containment check rather than a list of spellings to refuse: an entry may not
                // resolve outside the staging directory, which answers a traversing "../.." and an
                // absolute path alike.
                val out = staging.resolve(file).normalize()
                require(out.startsWith(staging)) { "the resvg bundle's index escapes it: $file" }
                Files.createDirectories(out.parent)
                val resource = loader.getResourceAsStream("$root/$file")
                    ?: error("the resvg bundle's index names $file and the bundle does not carry it")
                resource.use { Files.copy(it, out, StandardCopyOption.REPLACE_EXISTING) }
            }
            Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE)
        } catch (t: Throwable) {
            staging.toFile().deleteRecursively()
            // Whoever won the rename wrote this fingerprint, so their copy is these bytes. The exception
            // cannot be the signal: Windows reports a rename onto an existing directory as
            // FileAlreadyExistsException and a POSIX rename onto a non-empty one raises ENOTEMPTY, which
            // arrives as a plain FileSystemException. So the directory decides, and a failure that left
            // none behind still throws.
            if (!Files.isDirectory(target)) throw t
        }
        return library.takeIf { Files.isRegularFile(it) }
    }

    /** What this platform calls the library inside a bundle. */
    internal fun libraryName(platform: String = nativesPlatform()): String = when {
        platform.startsWith("windows-") -> "resvg.dll"
        platform.startsWith("macos-") -> "libresvg.dylib"
        else -> "libresvg.so"
    }

    /**
     * The token a bundle is keyed by, which is the vocabulary the launcher names its own builds with.
     *
     * An architecture this has no bundle for simply finds no resource and falls through to the machine's
     * own copy, so an unknown host needs no answer of its own here.
     */
    internal fun nativesPlatform(): String {
        val os = when (OS.platform) {
            Platform.WINDOWS -> "windows"
            Platform.MACOS -> "macos"
            else -> "linux"
        }
        val arch = when (OS.arch) {
            Arch.ARM64 -> "arm64"
            else -> "x64"
        }
        return "$os-$arch"
    }

    /**
     * Where unpacked bundles live: the place each system keeps a cache, which is where a file that can be
     * deleted and fetched again belongs. Not the launcher's data directory, because this module knows
     * nothing of the launcher and a cache is not the person's data.
     */
    internal fun cacheRoot(): Path {
        val home = System.getProperty("user.home") ?: "."
        val base = when (OS.platform) {
            Platform.WINDOWS -> System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                ?.let { Path.of(it) } ?: Path.of(home, "AppData", "Local")
            Platform.MACOS -> Path.of(home, "Library", "Caches")
            else -> System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() }
                ?.let { Path.of(it) } ?: Path.of(home, ".cache")
        }
        return base.resolve("nexira").resolve("natives").resolve("resvg")
    }
}
