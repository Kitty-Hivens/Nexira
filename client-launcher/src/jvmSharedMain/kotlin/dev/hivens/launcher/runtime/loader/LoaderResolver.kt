package dev.hivens.launcher.runtime.loader

import dev.hivens.launcher.runtime.MavenCoord
import java.nio.file.Path

/** Progress callback shared by the provisioner + loader downloads: (current, total, filename). */
typealias DownloadProgress = (current: Int, total: Int, filename: String) -> Unit

/**
 * One library a loader needs, as a download SPEC (not yet on disk). The
 * resolver produces these from the loader's profile; [RuntimeProvisioner]
 * downloads them into the shared libraries root. [sha1] is null when the
 * loader meta omits it (Quilt does for some libs) -- those download without
 * verification.
 */
class LibrarySpec(
    val coord: MavenCoord,
    val url: String? = null,
    val sha1: String? = null,
    val size: Long = 0,
    /** Checked when [sha1] is null, for a source that publishes only an md5 (LiteLoader's releases). */
    val md5: String? = null,
    /**
     * Raw jar bytes when the artifact is bundled inside an installer rather
     * than published at a URL (the Forge universal jar lives in the installer's
     * `maven/` tree, not on Forge maven). When set, the provisioner writes these
     * instead of downloading [url].
     */
    val bundled: ByteArray? = null,
    /**
     * A file already on local disk (a modern installer's output in the loader
     * cache) for the provisioner to copy into the shared root. Preferred over
     * [bundled] for large artifacts (the patched client) so jar bytes never
     * sit in memory. Takes precedence over [bundled] and [url] when set.
     */
    val localFile: Path? = null,
)

/**
 * A library resolved to its on-disk location, keyed by [coord] for dedup.
 */
data class ResolvedLibrary(
    val coord: MavenCoord,
    val path: Path,
)

/**
 * A file to copy into the shared libraries root that is NOT a classpath entry.
 * Modern Forge/NeoForge install processors emit jars (the SRG/slim/extra client,
 * the neoforge universal/client) that the version json does NOT list as
 * libraries -- FML's own locator finds them by path under `libraryDirectory` at
 * runtime. They must exist on disk there, but must stay OFF `-cp` (the minecraft
 * classes would otherwise load twice, in the system layer and FML's game layer).
 */
data class PlaceOnlyFile(
    val relPath: String,
    val source: Path,
)

/**
 * What a loader contributes on top of the vanilla base: extra libraries plus
 * the launch metadata (main class and any loader-specific JVM / game args,
 * e.g. Forge's `--tweakClass`). This is the loader's "version json overlay" --
 * Fabric/Quilt return it from their meta API directly; Forge/NeoForge derive
 * it from the installer's `version.json`.
 */
data class LoaderProfile(
    val libraries: List<LibrarySpec>,
    val mainClass: String,
    /**
     * The loader version this profile is, which is not always the one asked for: a
     * blank request resolves to the latest, and legacy Forge substitutes the nearest
     * published build for one that never was. Recorded so a pack that pinned
     * nothing is pinned to what it got, rather than moving on the next launch.
     */
    val version: String,
    val jvmArgs: List<String> = emptyList(),
    val gameArgs: List<String> = emptyList(),
    /**
     * Files to materialise in the shared root without adding them to the
     * classpath -- see [PlaceOnlyFile]. Empty for loaders with no install step.
     */
    val placeOnlyFiles: List<PlaceOnlyFile> = emptyList(),
    /**
     * True when this is a modern `inheritsFrom` overlay (Forge 1.13+ /
     * NeoForge): the launch needs vanilla's jvm/game args (the `--add-opens`
     * macros, `-cp ${classpath}`, ...) PREPENDED to these. Launchwrapper /
     * Knot loaders (Forge <=1.12.2, Fabric, Quilt) build their command from
     * the legacy path and set this false.
     */
    val inheritsVanillaArguments: Boolean = false,
    /**
     * The Java major this loader requires (e.g. Cleanroom declares 25). Null
     * means "no override -- inherit the vanilla MC's declared Java." Loaders
     * that don't change Java requirements (Forge legacy/modern, NeoForge,
     * Fabric, Quilt today) leave this null.
     */
    val javaMajor: Int? = null,
    /**
     * Predicate selecting vanilla-base libraries to DROP before the overlay is
     * merged on. Additive loaders (Forge / NeoForge / Fabric / Quilt) leave the
     * default -- remove nothing. The modern-Java + LWJGL3 loaders (Cleanroom,
     * lwjgl3ify) use it to strip the vanilla LWJGL2 group (`org.lwjgl.lwjgl`),
     * which the merge cannot do on its own: LWJGL3 lives under a DIFFERENT group
     * (`org.lwjgl`), so it never collides with LWJGL2 on the group:artifact
     * dedup key and both would otherwise land on `-cp` at once.
     */
    val removeFromBase: (MavenCoord) -> Boolean = { false },
    /**
     * Host natives to extract into `java.library.path`, ADDED on top of the
     * vanilla natives that survive [removeFromBase]. Null (or empty) means the
     * loader adds none. A loader that swaps LWJGL (Cleanroom / lwjgl3ify)
     * supplies the LWJGL3 host natives here and names the LWJGL2 group in
     * [removeFromBase]; the result extracts LWJGL3 in place of LWJGL2 while
     * keeping unrelated vanilla natives (jinput). Provisioned like [libraries];
     * the provisioner keeps only this host's platform.
     */
    val nativesOverride: List<LibrarySpec>? = null,
    /**
     * When true the loader's [libraries] are the COMPLETE classpath and the
     * vanilla library set is dropped entirely -- only the vanilla client jar
     * survives (a separate field). For a self-contained profile (`inheritsFrom`
     * null carrying its own full set, like Cleanroom), merging vanilla on top
     * leaks libraries the loader already modernised under a different
     * coordinate: `oshi-project:oshi-core` beside `com.github.oshi`,
     * `icu4j-core-mojang` beside `icu4j`, `netty-all` beside the split netty --
     * cross-coordinate twins the group:artifact merge cannot dedup, so the older
     * vanilla copy shadows the loader's and its classes miss methods the loader
     * calls (LWJGL's `Display.create` calling `oshi ... getGraphicsCards()`).
     * Replacing wholesale is correct and immune to the next such twin. Additive
     * loaders (Forge / Fabric / NeoForge / lwjgl3ify, which still needs vanilla
     * for its empty-url entries) leave this false and merge via [removeFromBase].
     * Natives follow: true keeps only [nativesOverride].
     */
    val replacesVanillaLibraries: Boolean = false,
)

/**
 * The fully merged runtime handed to the launch path. [libraries] is the
 * explicit, deduped vanilla+loader set for THIS (mc, loader) -- NEVER a walk of
 * the shared libraries root, which holds many versions' jars at once. The
 * command builder orders these (bootstrap-first) and appends [clientJar] when
 * forming `-cp`.
 */
data class ResolvedRuntime(
    val libraries: List<ResolvedLibrary>,
    val clientJar: Path,
    val mainClass: String,
    val assetIndexId: String,
    val jvmArgs: List<String> = emptyList(),
    val gameArgs: List<String> = emptyList(),
    /**
     * Platform-native jars (lwjgl etc.) for the host, resolved from the same
     * manifest as [libraries] -- so the natives extracted into an instance
     * always match the LWJGL version on the classpath. Usually the vanilla
     * base's set; a loader that swaps LWJGL drops the swapped-out natives
     * (via removeFromBase) and adds its own, so this is the final extract set.
     */
    val natives: List<Path> = emptyList(),
    /**
     * Declared Java major for this (MC version, loader): loader override
     * ([LoaderProfile.javaMajor]) wins over Mojang's per-version `javaVersion`
     * declaration, which wins over the launcher's heuristic. Null when nothing
     * declares it (legacy MC pre-1.17 + no loader override) -- the launcher
     * falls back to [dev.hivens.core.api.interfaces.IJavaManager.detectJavaVersion].
     * This is what should drive JDK provisioning, NOT the MC version alone --
     * same MC, different loaders can need different Java majors (Cleanroom-
     * 1.12.2 wants 25, legacy-Forge-1.12.2 wants 8).
     */
    val javaMajor: Int? = null,
    /**
     * A resources-only client jar (no classes) to place on `-cp` purely so its
     * `version.json` is a classpath resource. Modern Forge/NeoForge load the
     * class-bearing client off the module path, so the flat `-cp` carries no
     * `version.json` -- and mods that detect the MC version by reading it as a
     * resource (CustomSkinLoader) otherwise fall back to "version 0". This is the
     * installer's `client-<neoform>-extra.jar` (version.json + assets, zero
     * classes), so it exposes the resource without adding a second `minecraft`
     * module. Null for legacy/vanilla, which already carry the full client on `-cp`.
     */
    val clientResourcesJar: Path? = null,
    /** The loader version resolved for this runtime, or null for vanilla. See [LoaderProfile.version]. */
    val loaderVersion: String? = null,
)

/**
 * Resolves a single mod loader's overlay for a Minecraft + loader version.
 * Implementations fetch the loader's profile (network) and return library
 * specs + launch metadata; they do NOT download (that is the provisioner's
 * job, so caching/verification stay in one place). Vanilla has no resolver --
 * the absence of an overlay IS the vanilla case.
 */
interface LoaderResolver {
    /** Loader id as it appears in a manifest's `loader.name` (lowercase). */
    val loaderId: String

    suspend fun resolve(mcVersion: String, loaderVersion: String): LoaderProfile

    /**
     * The versions this loader publishes for [mcVersion], newest first, for a
     * person to pick from. Empty when the loader has no listing to offer.
     */
    suspend fun availableVersions(mcVersion: String): List<LoaderVersionOption> = emptyList()
}

/**
 * One loader version on offer. [recommended] is the loader's own pick where it
 * makes one (Forge's promotions); [stable] is false for a beta or an alpha, so a
 * picker can say so rather than leave it to the version string.
 */
data class LoaderVersionOption(
    val version: String,
    val stable: Boolean = true,
    val recommended: Boolean = false,
)

/**
 * Looks up the [LoaderResolver] for a manifest's loader name. `vanilla`,
 * `none`, blank, and null all mean "no overlay" (pure vanilla).
 */
class LoaderRegistry(resolvers: List<LoaderResolver>) {
    private val byId: Map<String, LoaderResolver> = resolvers.associateBy { it.loaderId.lowercase() }

    /** The resolver for [loaderName], or null when it names vanilla or a loader nothing here serves. */
    fun resolverFor(loaderName: String?): LoaderResolver? {
        if (isVanilla(loaderName)) return null
        return byId[loaderName!!.trim().lowercase()]
    }

    companion object {
        /** Whether [loaderName] means no loader at all, as opposed to one this build does not know. */
        fun isVanilla(loaderName: String?): Boolean {
            val id = loaderName?.trim()?.lowercase()
            return id.isNullOrEmpty() || id == "vanilla" || id == "none"
        }
    }
}

/**
 * Merges a loader's libraries onto the vanilla base, the loader winning on a
 * collision -- Forge ships its own asm / launchwrapper that must replace
 * vanilla's older copies. Preserves a stable order (base first, then loader-only
 * additions); the final `-cp` ordering (bootstrap jars first) is applied by the
 * command builder.
 *
 * The dedup key is `group:artifact:classifier`, NOT bare `group:artifact`:
 * modern Minecraft lists a library's base jar and its natives jar as two
 * separate entries with the same group:artifact but different classifiers
 * (`org.lwjgl:lwjgl:3.3.3` + `org.lwjgl:lwjgl:3.3.3:natives-linux`). Keying on
 * group:artifact alone makes the natives entry clobber the base, dropping
 * `org.lwjgl` from the module graph -- BootstrapLauncher then fails with
 * "Module org.lwjgl not found, required by org.lwjgl.natives".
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
