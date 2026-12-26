package dev.hivens.launch.api.loader

import java.nio.file.Path

/**
 * One library a loader needs, as a download SPEC and not yet on disk. A loader produces these from its profile,
 * and the launch puts them in the shared libraries root. [sha1] is null when the loader's own meta omits it
 * (Quilt does for some libraries), and those are placed without verification.
 */
class LibrarySpec(
    val coord: MavenCoord,
    val url: String? = null,
    val sha1: String? = null,
    val size: Long = 0,
    /** Checked when [sha1] is null, for a source that publishes only an md5 (LiteLoader's releases). */
    val md5: String? = null,
    /**
     * Raw jar bytes when the artifact is bundled inside an installer rather than published at a URL (the Forge
     * universal jar lives in the installer's `maven/` tree, not on Forge maven). When set, these are written
     * instead of downloading [url].
     */
    val bundled: ByteArray? = null,
    /**
     * A file already on local disk, an installer's output in the loader's own folder say, to copy into the shared
     * root. Preferred over [bundled] for large artifacts (the patched client) so jar bytes never sit in memory.
     * Takes precedence over [bundled] and [url] when set.
     */
    val localFile: Path? = null,
)

/**
 * A file to copy into the shared libraries root that is NOT a classpath entry. Modern Forge and NeoForge install
 * processors emit jars (the SRG/slim/extra client, the neoforge universal and client) that the version json does
 * NOT list as libraries: FML's own locator finds them by path under `libraryDirectory` at runtime. They must
 * exist on disk there, and must stay OFF `-cp`, or the minecraft classes load twice, in the system layer and in
 * FML's game layer.
 */
data class PlaceOnlyFile(
    val relPath: String,
    val source: Path,
)

/**
 * What a loader contributes on top of the vanilla base: extra libraries plus the launch metadata (the main class
 * and any loader-specific JVM or game args, Forge's `--tweakClass` say). This is the loader's version json
 * overlay, which Fabric and Quilt return from their meta API directly and Forge and NeoForge derive from the
 * installer's `version.json`.
 */
data class LoaderProfile(
    val libraries: List<LibrarySpec>,
    val mainClass: String,
    /**
     * The loader version this profile is, which is not always the one asked for: a blank request resolves to the
     * latest, and legacy Forge substitutes the nearest published build for one that never was. Recorded so a
     * pack that pinned nothing is pinned to what it got, rather than moving on the next launch.
     */
    val version: String,
    val jvmArgs: List<String> = emptyList(),
    val gameArgs: List<String> = emptyList(),
    /** Files to place in the shared root without adding them to the classpath, see [PlaceOnlyFile]. Empty for a loader with no install step. */
    val placeOnlyFiles: List<PlaceOnlyFile> = emptyList(),
    /**
     * True when this is a modern `inheritsFrom` overlay (Forge 1.13+, NeoForge): the launch needs vanilla's jvm
     * and game args (the `--add-opens` macros, `-cp ${classpath}`, ...) PREPENDED to these. Launchwrapper and
     * Knot loaders (Forge up to 1.12.2, Fabric, Quilt) build their command from the legacy path and leave this
     * false.
     */
    val inheritsVanillaArguments: Boolean = false,
    /**
     * The Java major this loader requires (Cleanroom declares 25). Null means no override, inheriting the
     * vanilla version's declared Java. A loader that does not change Java requirements leaves it null.
     */
    val javaMajor: Int? = null,
    /**
     * Picks vanilla-base libraries to DROP before the overlay is merged on. An additive loader (Forge,
     * NeoForge, Fabric, Quilt) leaves the default and removes nothing. The modern-Java and LWJGL3 loaders
     * (Cleanroom, lwjgl3ify) use it to strip the vanilla LWJGL2 group (`org.lwjgl.lwjgl`), which the merge
     * cannot do on its own: LWJGL3 lives under a DIFFERENT group (`org.lwjgl`), so it never collides with LWJGL2
     * on the group:artifact dedup key and both would otherwise land on `-cp` at once.
     */
    val removeFromBase: (MavenCoord) -> Boolean = { false },
    /**
     * Host natives to extract into `java.library.path`, ADDED on top of the vanilla natives that survive
     * [removeFromBase]. Null or empty means the loader adds none. A loader that swaps LWJGL (Cleanroom,
     * lwjgl3ify) supplies the LWJGL3 host natives here and names the LWJGL2 group in [removeFromBase]: the
     * result extracts LWJGL3 in place of LWJGL2 while keeping unrelated vanilla natives (jinput). Placed like
     * [libraries], and only this host's platform is kept.
     */
    val nativesOverride: List<LibrarySpec>? = null,
    /**
     * When true the loader's [libraries] are the COMPLETE classpath and the vanilla library set is dropped
     * entirely, only the vanilla client jar surviving. For a self-contained profile (`inheritsFrom` null
     * carrying its own full set, like Cleanroom), merging vanilla on top leaks libraries the loader already
     * modernised under a different coordinate: `oshi-project:oshi-core` beside `com.github.oshi`,
     * `icu4j-core-mojang` beside `icu4j`, `netty-all` beside the split netty. Those are cross-coordinate twins
     * the group:artifact merge cannot dedup, so the older vanilla copy shadows the loader's and its classes miss
     * methods the loader calls (LWJGL's `Display.create` calling `oshi ... getGraphicsCards()`). Replacing
     * wholesale is correct and immune to the next such twin. An additive loader (Forge, Fabric, NeoForge,
     * lwjgl3ify, which still needs vanilla for its empty-url entries) leaves this false and merges via
     * [removeFromBase]. Natives follow: true keeps only [nativesOverride].
     */
    val replacesVanillaLibraries: Boolean = false,
)

/**
 * One loader the modules brought in: one a person can pick for a Minecraft version, or one of all there are.
 *
 * Plain values, so whatever offers them draws them its own way: the interface laid out as a document has no more
 * claim on this than a navigation over a scene. [label] is a key in the words of the module [brought] it, shown
 * as written where that module has no entry, which is what every loader whose name is its product's does.
 * [needsVersion] says a build has to be named, since that loader publishes no index to ask for its latest.
 */
data class LoaderChoice(
    /** The loader as a pack's record names it, lowercase, which is what a pick is stored as. */
    val loader: String,
    val label: String,
    /** The module that brought it, whose words [label] is looked up in. */
    val brought: String,
    val needsVersion: Boolean = false,
    /** What else it is called, see [LoaderContribution.alsoCalled]. */
    val alsoCalled: Set<String> = emptySet(),
    /** How it is drawn, null for its name alone. */
    val look: LoaderLook? = null,
)

/**
 * One loader version on offer. [recommended] is the loader's own pick where it makes one (Forge's promotions),
 * and [stable] is false for a beta or an alpha, so a picker can say so rather than leave it to the version string.
 */
data class LoaderVersionOption(
    val version: String,
    val stable: Boolean = true,
    val recommended: Boolean = false,
)
