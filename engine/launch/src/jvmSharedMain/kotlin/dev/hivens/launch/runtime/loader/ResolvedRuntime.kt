package dev.hivens.launch.runtime.loader

import dev.hivens.launch.api.loader.LoaderStart
import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.runtime.MojangFlags
import java.nio.file.Path

/** Progress callback shared by the provisioner + loader downloads: (current, total, filename). */
typealias DownloadProgress = (current: Int, total: Int, filename: String) -> Unit

/**
 * A library resolved to its on-disk location, keyed by [coord] for dedup.
 */
data class ResolvedLibrary(
    val coord: MavenCoord,
    val path: Path,
)

/**
 * The fully merged runtime handed to the launch path. [libraries] is the explicit, deduped vanilla and loader set
 * for THIS (mc, loader), NEVER a walk of the shared libraries root, which holds many versions' jars at once. The
 * command builder orders these (bootstrap first) and appends [clientJar] when forming `-cp`.
 */
data class ResolvedRuntime(
    val libraries: List<ResolvedLibrary>,
    val clientJar: Path,
    val mainClass: String,
    val assetIndexId: String,
    val jvmArgs: List<String> = emptyList(),
    val gameArgs: List<String> = emptyList(),
    /** What this version of the game is called with where that is its own, see [dev.hivens.launch.runtime.MojangVersion.gameTemplate]. */
    val gameTemplate: List<String> = emptyList(),
    /**
     * Platform-native jars (lwjgl and the rest) for the host, resolved from the same manifest as [libraries], so
     * the natives extracted into an instance always match the LWJGL version on the classpath. Usually the vanilla
     * base's set; a loader that swaps LWJGL drops the swapped-out natives (via removeFromBase) and adds its own,
     * so this is the final extract set.
     */
    val natives: List<Path> = emptyList(),
    /**
     * Declared Java major for this (MC version, loader): the loader's override
     * ([dev.hivens.launch.api.loader.LoaderProfile.javaMajor]) wins over Mojang's per-version `javaVersion`
     * declaration, which wins over the launcher's heuristic. Null when nothing declares it (legacy MC before 1.17
     * and no loader override), where the launcher falls back to
     * [dev.hivens.launch.IJavaManager.detectJavaVersion]. This is what should drive JDK provisioning, NOT the MC
     * version alone: the same MC under different loaders can need different Java majors (Cleanroom on 1.12.2 wants
     * 25, legacy Forge on 1.12.2 wants 8).
     */
    val javaMajor: Int? = null,
    /**
     * A resources-only client jar (no classes) to place on `-cp` purely so its `version.json` is a classpath
     * resource. Modern Forge and NeoForge load the class-bearing client off the module path, so the flat `-cp`
     * carries no `version.json`, and mods that detect the MC version by reading it as a resource (CustomSkinLoader)
     * otherwise fall back to "version 0". The loader names it
     * ([dev.hivens.launch.api.loader.LoaderStart.clientResources]), so it exposes the resource without adding a second `minecraft` module. Null for
     * legacy and vanilla, which already carry the full client on `-cp`.
     */
    val clientResourcesJar: Path? = null,
    /** The Java the loader's build names, alone. It goes before the one a pack's author names. Null where the loader names none. */
    val loaderJavaMajor: Int? = null,
    /** The loader version resolved for this runtime, or null for vanilla. */
    val loaderVersion: String? = null,
    /** Whether the library the game opens its window with is there. False only on a host that brings natives of its own and lacks it. */
    val hasWindow: Boolean = true,
    /** The folder with the assets under their own names, for a version that reads them so. Null where they are read by hash. */
    val namedAssets: Path? = null,
    /**
     * The assets a version reads out of its own folder, which 1.5.2 and older do: each object by the name it has there. The
     * folder is the pack's, so they are laid out as it is started. Empty for every later version.
     */
    val packAssets: Map<String, Path> = emptyMap(),
    /** What is peculiar to starting it, as its loader answers. Nothing for vanilla. */
    val start: LoaderStart = LoaderStart(),
    /** What Mojang starts this version of the game with where a person set no options of the JVM. Null where it names nothing for this host. */
    val mojangFlags: MojangFlags? = null,
)

/**
 * Merges a loader's libraries onto the vanilla base, the loader winning on a collision, since Forge ships its own
 * asm and launchwrapper that must replace vanilla's older copies. Preserves a stable order (base first, then
 * loader-only additions), and the final `-cp` ordering (bootstrap jars first) is applied by the command builder.
 *
 * The dedup key is `group:artifact:classifier`, NOT bare `group:artifact`: modern Minecraft lists a library's base
 * jar and its natives jar as two separate entries with the same group:artifact but different classifiers
 * (`org.lwjgl:lwjgl:3.3.3` beside `org.lwjgl:lwjgl:3.3.3:natives-linux`). Keying on group:artifact alone makes the
 * natives entry clobber the base, dropping `org.lwjgl` from the module graph, and BootstrapLauncher then fails
 * with "Module org.lwjgl not found, required by org.lwjgl.natives".
 */
fun mergeLibraries(
    base: List<ResolvedLibrary>,
    overlay: List<ResolvedLibrary>,
): List<ResolvedLibrary> {
    fun key(coord: MavenCoord) = "${coord.groupArtifact}:${coord.classifier ?: ""}"
    val merged = LinkedHashMap<String, ResolvedLibrary>()
    for (lib in base) merged[key(lib.coord)] = lib
    for (lib in overlay) merged[key(lib.coord)] = lib
    return merged.values.toList()
}
