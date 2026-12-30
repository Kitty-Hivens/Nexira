package dev.hivens.launch.runtime

import dev.hivens.files.readUtf8
import dev.hivens.http.HttpClientProvider
import dev.hivens.files.resolveWithinRoot
import dev.hivens.transfer.Digest
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.of
import dev.hivens.transfer.SkipIfPresent
import dev.hivens.transfer.Transfer
import dev.hivens.transfer.TransferEngine
import dev.hivens.machine.HostSystem
import dev.hivens.machine.Libc
import dev.hivens.machine.OS
import dev.hivens.machine.Platform
import dev.hivens.launch.IJavaManager
import dev.hivens.launch.runtime.loader.DownloadProgress
import dev.hivens.launch.api.loader.LibrarySpec
import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderVersionOption
import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.api.loader.MojangRule
import dev.hivens.launch.api.loader.flattenArguments
import dev.hivens.launch.api.loader.libraryRulesAllow
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.launch.runtime.loader.ResolvedLibrary
import dev.hivens.launch.runtime.loader.ResolvedRuntime
import dev.hivens.launch.runtime.loader.mergeLibraries
import dev.hivens.packs.api.LaunchTargets
import dev.hivens.transfer.metadataTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.utils.io.jvm.javaio.copyTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Provisions the canonical Minecraft runtime (vanilla libraries, the
 * vanilla client jar, and the game asset set) from Mojang's OFFICIAL
 * CDNs into the SHARED roots, so every pack of the same MC version reuses
 * one copy instead of re-downloading per instance.
 *
 * Sibling of [dev.hivens.launch.JavaManagerService], which provisions the
 * JDK the same way (versioned shared dir, idempotent, official upstream).
 * The mirror never hosts these copyrighted bits -- they flow straight
 * from the rights holder's CDN.
 *
 * Forge libraries are layered on top of this by a later step. Native jars
 * (lwjgl `.so`/`.dll`/`.dylib`) are resolved here too -- the host-matching set
 * is picked from the same manifest as the classpath and extracted per-instance
 * by [dev.hivens.launch.EnvironmentPreparer].
 *
 * Layout produced:
 * - `<librariesDir>/<maven-path>.jar`           vanilla libraries
 * - `<librariesDir>/net/minecraft/minecraft/<mc>/minecraft-<mc>.jar`  client
 * - `<assetsDir>/indexes/<assetIndexId>.json`   asset index
 * - `<assetsDir>/objects/<2>/<hash>`            content-addressed objects
 * - `<assetsDir>/virtual/<assetIndexId>/<name>` the same objects by name, for Minecraft 1.6 to 1.7.2
 */
class RuntimeProvisioner(
    private val librariesDir: Path,
    private val assetsDir: Path,
    private val clientProvider: HttpClientProvider,
    private val transfers: TransferEngine,
    private val json: Json,
    private val loaderRegistry: LoaderRegistry = LoaderRegistry(),
    osName: String = (System.getProperty("os.name") ?: ""),
    osArch: String = (System.getProperty("os.arch") ?: ""),
    private val versionManifestUrl: String = VERSION_MANIFEST_URL,
    private val resourcesBaseUrl: String = RESOURCES_BASE,
    private val libc: Libc = OS.libc,
    private val osVersion: String = HostSystem.info.osVersion,
    /** The natives for a host whose C library cannot load Mojang's, see [HostNativeSource]. Null on a host that can. */
    private val hostNatives: HostNativeSource? = null,
    /** Where LWJGL publishes its own jars, for the ones a manifest leaves out. */
    private val lwjglBaseUrl: String = MAVEN_CENTRAL,
) {
    private val log = LoggerFactory.getLogger(RuntimeProvisioner::class.java)
    private val httpClient get() = clientProvider.current

    /** The loaders a runtime is resolved with, for what they say of themselves. */
    val loaders: LoaderRegistry get() = loaderRegistry
    private val mojangOs: String = Platform.classify(osName).mojang

    /**
     * Mojang's native jars are glibc builds: on bionic or musl they would be downloaded, unpacked and then fail to
     * load, so such a host takes none of them and gets its natives from [hostNatives] instead.
     */
    private val mojangNativesUsable: Boolean = !(mojangOs == "linux" && (libc == Libc.BIONIC || libc == Libc.MUSL))

    /**
     * The Mojang native classifiers to keep for THIS host, matched exactly so a
     * machine never picks up a foreign arch (`-arm64` on x64 and vice versa) --
     * which on the module path would collide as a second `org.lwjgl.natives`.
     * Arch-symmetric across all three OSes: an arm64 host (incl. Linux/ARM)
     * takes the `-arm64` classifier, an x64 host the bare one. Covers both wire
     * shapes (pre-1.19 `downloads.classifiers` key, 1.19+ coord classifier).
     * macOS keeps both the modern (`natives-macos`) and legacy (`natives-osx`)
     * x64 spellings.
     */
    private val acceptedNativeClassifiers: Set<String> = run {
        if (!mojangNativesUsable) return@run emptySet()
        val arch = osArch.lowercase()
        val arm64 = arch.contains("aarch64") || arch.contains("arm64")
        when (mojangOs) {
            "windows" -> if (arm64) setOf("natives-windows-arm64") else setOf("natives-windows")
            "osx" -> if (arm64) setOf("natives-macos-arm64") else setOf("natives-macos", "natives-osx")
            else -> if (arm64) setOf("natives-linux-arm64") else setOf("natives-linux")
        }
    }

    /** This OS's native classifiers without an architecture, see [ensureRuntime]'s override natives. */
    private val hostOsClassifiers: Set<String> = when {
        !mojangNativesUsable -> emptySet()
        mojangOs == "windows" -> setOf("natives-windows")
        mojangOs == "osx" -> setOf("natives-macos", "natives-osx")
        else -> setOf("natives-linux")
    }

    /** Resolved vanilla layout: the client jar, the asset index id, the
     *  vanilla library set (with coords, for merging a loader overlay), and
     *  the modern jvm/game arg tokens (empty on legacy versions) that a
     *  modern loader overlay inherits. */
    data class VanillaRuntime(
        val clientJar: Path,
        val mainClass: String,
        val assetIndexId: String,
        val libraries: List<ResolvedLibrary>,
        val jvmArgs: List<String> = emptyList(),
        val gameArgs: List<String> = emptyList(),
        /** Host-matching native jars (lwjgl etc.) resolved from the manifest,
         *  on disk in the shared root after [ensureVanilla]. Carries coords so a
         *  loader that swaps natives can drop the ones its removeFromBase matches
         *  (LWJGL2) while keeping the rest (jinput). */
        val natives: List<ResolvedLibrary> = emptyList(),
        /** Mojang's declared Java major (1.17+ vanilla json carries
         *  `javaVersion.majorVersion`); null on legacy / when absent. */
        val javaMajor: Int? = null,
        /** See [ResolvedRuntime.namedAssets]. */
        val namedAssets: Path? = null,
        /** See [ResolvedRuntime.mojangFlags]. */
        val mojangFlags: MojangFlags? = null,
        /** See [ResolvedRuntime.gameTemplate]. */
        val gameTemplate: List<String> = emptyList(),
        /** See [ResolvedRuntime.packAssets]. */
        val packAssets: Map<String, Path> = emptyMap(),
    )

    /** A single file to fetch into a shared root, verified against [sha1]. */
    data class DownloadTask(
        val url: String,
        val dest: Path,
        val sha1: String,
        val size: Long,
        /** Held to when there is no [sha1], for a source that publishes only an md5. */
        val md5: String = "",
    )

    /**
     * The Java a launch of [mcVersion] with [loaderName] takes, by [IJavaManager.forLaunch] and as far as it is known
     * without the network: the loader's best word, and Mojang's for a version that was read before.
     */
    suspend fun knownJavaMajor(mcVersion: String, loaderName: String?, loaderVersion: String, declared: Int? = null): Int = withContext(Dispatchers.IO) {
        IJavaManager.forLaunch(
            mcVersion,
            loader = loaderRegistry.resolverFor(loaderName, mcVersion)?.knownJava(mcVersion, loaderVersion),
            author = declared,
            mojang = keptVersion(mcVersion)?.javaVersion?.majorVersion,
        )
    }

    /** The Java [mcVersion] takes by its number alone, for a pack whose file names none. What a launch takes is [knownJavaMajor]'s to say. */
    fun javaByNumber(mcVersion: String): Int = IJavaManager.forLaunch(mcVersion, loader = null, author = null, mojang = null)

    /** How [mcVersion] is told where to go as it starts. Asks the network for a version that was never read. */
    suspend fun targetArguments(mcVersion: String): TargetArguments = withContext(Dispatchers.IO) { TargetArguments.of(loadOrFetchVersion(mcVersion)) }

    /** What [mcVersion] can be started into, null where its file was not read before. Asks nothing of the network. */
    suspend fun knownTargets(mcVersion: String): LaunchTargets? = withContext(Dispatchers.IO) { keptVersion(mcVersion)?.let { TargetArguments.of(it).targets } }

    /**
     * Ensures the full runtime for [mcVersion] + the given loader is present
     * in the shared roots: the vanilla base, plus -- when [loaderName] names a
     * known loader -- that loader's overlay merged on top (loader libraries win
     * on a group:artifact collision). Idempotent; returns the merged,
     * launch-ready runtime. [seed] offers files from another launcher's tree,
     * taken only where they match; see [RuntimeSeed].
     */
    suspend fun ensureRuntime(
        mcVersion: String,
        loaderName: String?,
        loaderVersion: String,
        progress: DownloadProgress = { _, _, _ -> },
        seed: RuntimeSeed? = null,
    ): ResolvedRuntime = withContext(Dispatchers.IO) {
        // Before anything is downloaded. A loader nothing here serves used to read as
        // no loader at all, so the pack started as plain vanilla with every mod
        // ignored and nothing said: a typo in a free-text field, a manifest naming
        // LiteLoader, a loader a newer build knows.
        val resolver = loaderRegistry.resolverFor(loaderName, mcVersion)
        if (resolver == null && !LoaderRegistry.isVanilla(loaderName)) {
            throw IOException("The loader '${loaderName!!.trim()}' is not one this launcher can install for Minecraft $mcVersion")
        }
        // The two answers that can refuse a pack come before the download that takes
        // minutes: whether Mojang knows this Minecraft version, and whether the loader
        // has a build for it. Asked after, Fabric on 1.12.2 or a version typo failed
        // only once the whole vanilla runtime was on disk.
        loadOrFetchVersion(mcVersion)
        val profile = resolver?.let {
            log.info("resolving loader overlay: {} {}", loaderName, loaderVersion)
            it.resolve(mcVersion, loaderVersion)
        }
        val vanilla = ensureVanilla(mcVersion, progress, seed)
        if (resolver == null || profile == null) {
            return@withContext withHostNatives(
                ResolvedRuntime(
                    libraries = vanilla.libraries,
                    clientJar = vanilla.clientJar,
                    mainClass = vanilla.mainClass,
                    assetIndexId = vanilla.assetIndexId,
                    natives = vanilla.natives.map { it.path },
                    javaMajor = vanilla.javaMajor,
                    namedAssets = vanilla.namedAssets,
                    mojangFlags = vanilla.mojangFlags,
                    gameTemplate = vanilla.gameTemplate,
                    packAssets = vanilla.packAssets,
                ),
                progress,
            )
        }

        val overlay = profile.libraries.map { ResolvedLibrary(it.coord, provision(it, seed)) }
        // Host natives the loader adds on top of vanilla's -- a LWJGL swap
        // (Cleanroom / lwjgl3ify) contributes its own LWJGL3 .so/.dll here. The
        // loader lists all platforms (as the MMC instance does); the same host
        // filter as the vanilla natives keeps only this machine's set, so the
        // resolver stays platform-agnostic.
        val overrideNatives = profile.nativesOverride
            ?.let { natives ->
                // An arm64 host with no `-arm64` classifier on offer takes the plain
                // one for its OS: Legacy Fabric publishes only those, each carrying
                // every architecture, and dropping them left the game no LWJGL at all.
                natives.filterNot { isForeignNative(it.coord) }
                    .ifEmpty { natives.filter { it.coord.nativeClassifier in hostOsClassifiers } }
            }
            ?.map { provision(it, seed) }
            .orEmpty()
        // Processor outputs FML resolves by path under libraryDirectory (the
        // patched/SRG client, neoforge universal) -- on disk, never on -cp.
        profile.placeOnlyFiles.forEach { pf ->
            placeLocal(inLibraries(pf.relPath), pf.source, null)
        }
        val start = resolver.start(mcVersion, profile)
        // A self-contained loader (Cleanroom) supplies the whole classpath, so
        // the vanilla libraries are dropped -- keeping them leaks cross-coord
        // twins the merge cannot dedup (old oshi/icu/netty shadowing the new).
        // Additive loaders keep the vanilla base minus whatever they swap out.
        val base = if (profile.replacesVanillaLibraries) {
            emptyList()
        } else {
            vanilla.libraries.filterNot { profile.removeFromBase(it.coord) }
        }
        val baseNatives = if (profile.replacesVanillaLibraries) {
            emptyList()
        } else {
            vanilla.natives.filterNot { profile.removeFromBase(it.coord) }.map { it.path }
        }
        withHostNatives(ResolvedRuntime(
            // removeFromBase is a no-op for every additive loader, so their merged
            // set is byte-identical to before.
            libraries = mergeLibraries(base, overlay),
            clientJar = vanilla.clientJar,
            clientResourcesJar = start.clientResources?.let { inLibraries(it.relPath) },
            mainClass = profile.mainClass,
            assetIndexId = vanilla.assetIndexId,
            // Modern (BootstrapLauncher) overlays need vanilla's jvm args (the
            // --add-opens macros etc.); the command builder strips the inherited
            // -cp/-p/-Djava.library.path it rebuilds. Game args are NEVER
            // inherited -- the standard --username/--uuid/... set is emitted by
            // the command builder, and only the loader's own additions
            // (--launchTarget, --fml.*) come from the profile.
            jvmArgs = if (profile.inheritsVanillaArguments) vanilla.jvmArgs + profile.jvmArgs else profile.jvmArgs,
            gameArgs = profile.gameArgs,
            // Additive: vanilla natives minus the swapped-out ones (LWJGL2) plus
            // the loader's own (LWJGL3), keeping unrelated vanilla natives
            // (jinput). Self-contained: only the loader's own natives.
            natives = baseNatives + overrideNatives,
            // Loader override (Cleanroom -> 25) wins; else inherit vanilla's declared.
            javaMajor = profile.javaMajor ?: vanilla.javaMajor,
            loaderJavaMajor = profile.javaMajor,
            loaderVersion = profile.version,
            namedAssets = vanilla.namedAssets,
            mojangFlags = vanilla.mojangFlags,
            gameTemplate = vanilla.gameTemplate,
            packAssets = vanilla.packAssets,
            start = start,
        ), progress)
    }

    /**
     * Adds what [hostNatives] has for the LWJGL release the resolved classpath carries, which is the loader's when a
     * loader swapped LWJGL and Mojang's otherwise. A classpath with no LWJGL 3 (everything up to 1.12.2 on its own)
     * has nothing to match, so nothing is added and the launch says it has no natives.
     */
    private suspend fun withHostNatives(runtime: ResolvedRuntime, progress: DownloadProgress): ResolvedRuntime {
        val source = hostNatives ?: return withMissingNatives(runtime, progress)
        // A variant of the core jar carries its name on the version (Cleanroom's 3.4.1-unsafe) and takes its release's natives
        val lwjgl = runtime.libraries.firstOrNull { it.coord.groupArtifact == "org.lwjgl:lwjgl" }?.coord?.version?.substringBefore('-')
        if (lwjgl == null) {
            log.warn("no LWJGL 3 on the classpath of {}, so there are no host natives to add", runtime.clientJar.fileName)
            return runtime
        }
        val jars = source.natives(lwjgl) { progress(0, 0, it) }
        if (jars.isEmpty()) log.warn("the host has no LWJGL {} natives", lwjgl)
        return runtime.copy(natives = runtime.natives + jars, hasWindow = opensWindow(runtime, jars))
    }

    /**
     * Fetches the LWJGL natives an arm64 host needs and neither Mojang nor the loader named, from LWJGL's own
     * publishing. Mojang lists none for Linux on arm64 at all. They go where its own would have gone, on the classpath
     * as well as among what is unpacked, since the module graph of a modern loader asks for them.
     */
    private suspend fun withMissingNatives(resolved: ResolvedRuntime, progress: DownloadProgress): ResolvedRuntime {
        val classifier = acceptedNativeClassifiers.singleOrNull { it.endsWith("-arm64") } ?: return resolved
        val runtime = resolved.fittedToArm64(classifier) {
            progress(0, 0, it.coord.relativePath.substringAfterLast('/'))
            provision(it)
        }
        lwjgl2NativesFor(runtime, classifier)?.let { natives ->
            log.info("LWJGL 2 gets the {} natives of HMCL, since nobody else builds any", classifier)
            progress(0, 0, natives.coord.artifact)
            return runtime.copy(natives = runtime.natives + provision(natives))
        }
        val added = missingLwjglNatives(runtime, classifier).mapNotNull { coord ->
            val dest = inLibraries(coord.relativePath, coord.groupArtifact)
            // One already here was held to its digest as it came, and a relaunch asks the network nothing.
            if (Files.isRegularFile(dest)) return@mapNotNull ResolvedLibrary(coord, dest)
            val url = "${lwjglBaseUrl.trimEnd('/')}/${coord.relativePath}"
            val sha1 = fetchTextOrNull("$url.sha1")?.trim()?.substringBefore(' ')
            if (sha1 == null) {
                log.warn("LWJGL publishes no {}", dest.fileName)
                return@mapNotNull null
            }
            progress(0, 0, dest.fileName.toString())
            fetchIfNeeded(DownloadTask(url, dest, sha1, 0L))
            ResolvedLibrary(coord, dest)
        }
        if (added.isNotEmpty()) log.info("added {} LWJGL natives for {} that nothing named", added.size, classifier)
        return runtime.copy(libraries = runtime.libraries + added, natives = runtime.natives + added.map { it.path })
    }

    /**
     * Materialises one [LibrarySpec] into the shared libraries root and returns
     * its on-disk path: a local file copy, bundled bytes, or a download, in that
     * precedence. Shared by the loader overlay and the loader's native-override
     * set so both go through the same verify/skip path.
     */
    private suspend fun provision(spec: LibrarySpec, seed: RuntimeSeed? = null): Path {
        // The coordinate comes from a loader profile or an installer's version
        // json, third-party documents both, and `MavenCoord.parse` validates no
        // segment, so a `..` in one of them would place the file outside the root.
        val dest = inLibraries(spec.coord.relativePath, spec.coord.groupArtifact)
        val local = spec.localFile
        val bundled = spec.bundled
        when {
            local != null -> placeLocal(dest, local, spec.sha1)
            bundled != null -> placeBundled(dest, bundled, spec.sha1)
            else -> {
                val url = spec.url ?: throw IOException("library ${spec.coord.groupArtifact} has neither url, bundled bytes, nor a local file")
                val task = DownloadTask(url, dest, spec.sha1.orEmpty(), spec.size, spec.md5.orEmpty())
                seed?.let { adoptFromSeed(task, it) }
                fetchIfNeeded(task)
            }
        }
        return dest
    }

    /**
     * Ensures the vanilla runtime for [mcVersion] is present in the shared
     * roots, downloading only what is missing (per-file skip on size). Returns
     * the client jar, the asset index id, and the resolved vanilla libraries.
     */
    suspend fun ensureVanilla(
        mcVersion: String,
        progress: DownloadProgress = { _, _, _ -> },
        seed: RuntimeSeed? = null,
    ): VanillaRuntime = withContext(Dispatchers.IO) {
        // Offline-friendly resolve. A Mojang version json is immutable per MC
        // version, so cache it and reuse the on-disk copy -- a relaunch then skips
        // BOTH the version-manifest and the version fetch. The asset index is
        // reused when the on-disk copy already matches its sha (no refetch, no
        // rewrite). With every library/object already present (fetchIfNeeded skips
        // on size), a relaunch needs ZERO network -- the last thing that blocked
        // offline launch.
        val version = loadOrFetchVersion(mcVersion)
        val assetIndexId = version.assetIndex.id
        val assetIndex = ensureAssetIndex(assetIndexId, version.assetIndex.url, version.assetIndex.sha1)

        val tasks = planVanillaDownloads(mcVersion, version, assetIndex)
        if (seed != null) {
            var adopted = 0
            tasks.forEachIndexed { i, task ->
                if (adoptFromSeed(task, seed)) adopted++
                if (i % SEED_PROGRESS_EVERY == 0) progress(i, tasks.size, "checking files offered by the import")
            }
            log.info("vanilla runtime {}: took {} of {} files from the offered tree", mcVersion, adopted, tasks.size)
        }
        log.info("vanilla runtime {}: {} files to verify/fetch (assetIndex={})", mcVersion, tasks.size, assetIndexId)
        // One request at a time over a few thousand asset objects was the slowest
        // part of a first launch, and a single reset anywhere in it failed the whole
        // provisioning run with nothing retried.
        transfers.fetchAll(tasks.map { it.toTransfer() }) { p ->
            progress(p.filesDone, p.filesTotal, p.current)
        }

        VanillaRuntime(
            clientJar = inLibraries(clientJarRelPath(mcVersion), mcVersion),
            mainClass = version.mainClass,
            assetIndexId = assetIndexId,
            libraries = vanillaLibraries(version),
            jvmArgs = version.arguments?.let { flattenArguments(it.jvm, mojangOs) } ?: emptyList(),
            gameArgs = version.arguments?.let { flattenArguments(it.game, mojangOs) } ?: emptyList(),
            natives = nativeLibraries(version),
            javaMajor = version.javaVersion?.majorVersion,
            namedAssets = if (assetIndex.virtual) layOutByName(assetIndexId, assetIndex) else null,
            mojangFlags = flagsFor(version),
            gameTemplate = version.gameTemplate,
            packAssets = if (assetIndex.mapToResources) assetIndex.objects.mapValues { (_, obj) -> objectAt(obj.hash) } else emptyMap(),
        )
    }

    /** None on a phone: Mojang chose them for desktops, and there they are "linux" ones. */
    internal fun flagsFor(version: MojangVersion): MojangFlags? {
        if (libc == Libc.BIONIC) return null
        return MojangFlags.of(version.arguments ?: return null, version.javaVersion?.majorVersion ?: return null, mojangOs, osVersion)
    }

    /** The objects of [index] under their own names, in a folder of the index's own, which every pack on it reads. */
    private fun layOutByName(id: String, index: MojangAssetIndex): Path {
        val root = resolveWithinRoot(assetsDir, "virtual/$id", id)
        for ((name, obj) in index.objects) {
            val dest = resolveWithinRoot(root, name, name)
            if (Files.isRegularFile(dest) && Files.size(dest) == obj.size) continue
            linkOrCopy(objectAt(obj.hash), dest)
        }
        return root
    }

    /**
     * The loaders a person can pick for [mcVersion], which the modules brought and none of which this knows by
     * name. Empty before the modules are up, which is a launcher that can install none. Whoever offers them
     * draws them: a label is a key in the words of the module that brought the loader.
     */
    fun availableLoaders(mcVersion: String): List<LoaderChoice> = loaderRegistry.choices(mcVersion)

    /**
     * The versions [loaderName] publishes for [mcVersion], newest first, for the
     * create dialog's picker. Empty for vanilla, for a loader nothing here serves,
     * and for one with no listing.
     */
    suspend fun availableLoaderVersions(loaderName: String?, mcVersion: String): List<LoaderVersionOption> =
        loaderRegistry.resolverFor(loaderName, mcVersion)?.availableVersions(mcVersion).orEmpty()

    /**
     * Every Minecraft version id from Mojang's manifest, newest-first -- the
     * source list for a version picker when creating a pack from scratch.
     */
    suspend fun availableMinecraftVersions(): List<String> =
        json.decodeFromString(MojangVersionManifest.serializer(), fetchText(versionManifestUrl)).versions.map { it.id }

    /**
     * The rule-allowed vanilla libraries with maven coordinates -- the base of
     * the merge. Paths match [planVanillaDownloads]'s library destinations.
     */
    internal fun vanillaLibraries(version: MojangVersion): List<ResolvedLibrary> =
        version.libraries.mapNotNull { lib ->
            if (!isLibraryAllowed(lib.rules)) return@mapNotNull null
            val artifact = lib.downloads?.artifact ?: return@mapNotNull null
            if (artifact.path.isBlank()) return@mapNotNull null
            val coord = MavenCoord.parse(lib.name)
            if (isForeignNative(coord)) return@mapNotNull null
            ResolvedLibrary(coord, resolveWithinRoot(librariesDir, artifact.path, lib.name))
        }

    /**
     * A `natives-<os>[-<arch>]` library that does NOT match this host. Skipped
     * everywhere -- download, classpath/module-path, extraction -- so a foreign
     * platform's native module can't collide with the host's on the module path
     * (two `org.lwjgl.natives`) or bloat `-cp`. The host's OWN native is kept:
     * the modern (BootstrapLauncher) module graph requires it. `os.name` rules
     * alone do not separate arch variants (mac x64 + arm64 both pass `osx`), so
     * the gate is on the classifier, not on Mojang's inconsistent arch rules.
     */
    private fun isForeignNative(coord: MavenCoord): Boolean {
        val classifier = coord.nativeClassifier ?: return false
        return classifier !in acceptedNativeClassifiers
    }

    /**
     * The host's native jars for [version], resolved from the same manifest as
     * the classpath. Two wire shapes are covered:
     *  - pre-1.19: a library carries the native under
     *    `downloads.classifiers["natives-<os>"]`.
     *  - 1.19+: the native is its own library whose coord classifier is
     *    `natives-<os>`, taken from `downloads.artifact`.
     * Only [acceptedNativeClassifiers] (host OS + arch) are kept. Destinations
     * match [planVanillaDownloads], so the jars are on disk by the time
     * [dev.hivens.launch.EnvironmentPreparer] extracts them.
     */
    internal fun nativeLibraries(version: MojangVersion): List<ResolvedLibrary> {
        val out = ArrayList<ResolvedLibrary>()
        for (lib in version.libraries) {
            if (!isLibraryAllowed(lib.rules)) continue
            val downloads = lib.downloads ?: continue
            val base = MavenCoord.parse(lib.name)
            for ((classifier, art) in downloads.classifiers) {
                if (classifier in acceptedNativeClassifiers && art.path.isNotBlank()) {
                    out.add(ResolvedLibrary(base.copy(classifier = classifier), resolveWithinRoot(librariesDir, art.path, lib.name)))
                }
            }
            if (base.classifier != null && base.classifier in acceptedNativeClassifiers) {
                downloads.artifact?.takeIf { it.path.isNotBlank() }
                    ?.let { out.add(ResolvedLibrary(base, resolveWithinRoot(librariesDir, it.path, lib.name))) }
            }
        }
        return out.distinctBy { it.path }
    }

    // -- pure planning (no IO) ------------------------------------------------

    /**
     * Maps a parsed version + asset index onto the concrete set of files
     * to place in the shared roots: every rule-allowed library artifact,
     * the client jar, and every asset object. Pure -- the unit tests pin
     * the path mapping here without any network.
     */
    internal fun planVanillaDownloads(
        mcVersion: String,
        version: MojangVersion,
        assetIndex: MojangAssetIndex,
    ): List<DownloadTask> {
        val out = ArrayList<DownloadTask>()

        for (lib in version.libraries) {
            if (!isLibraryAllowed(lib.rules)) continue
            val downloads = lib.downloads ?: continue
            val coord = MavenCoord.parse(lib.name)
            downloads.artifact?.takeIf { it.path.isNotBlank() && !isForeignNative(coord) }?.let { artifact ->
                out += DownloadTask(
                    url = artifact.url,
                    dest = resolveWithinRoot(librariesDir, artifact.path, lib.name),
                    sha1 = artifact.sha1,
                    size = artifact.size,
                )
            }
            // pre-1.19 natives live under classifiers, not the main artifact;
            // fetch only the host-matching one (1.19+ natives are their own
            // library and arrive via the artifact branch above).
            for ((classifier, nativeArt) in downloads.classifiers) {
                if (classifier in acceptedNativeClassifiers && nativeArt.path.isNotBlank()) {
                    out += DownloadTask(
                        url = nativeArt.url,
                        dest = resolveWithinRoot(librariesDir, nativeArt.path, lib.name),
                        sha1 = nativeArt.sha1,
                        size = nativeArt.size,
                    )
                }
            }
        }

        version.downloads.client.let { client ->
            out += DownloadTask(
                url = client.url,
                dest = inLibraries(clientJarRelPath(mcVersion), mcVersion),
                sha1 = client.sha1,
                size = client.size,
            )
        }

        for ((_, obj) in assetIndex.objects) {
            out += DownloadTask(
                url = assetObjectUrl(obj.hash),
                dest = objectAt(obj.hash),
                sha1 = obj.hash,
                size = obj.size,
            )
        }

        return out
    }

    /**
     * Mojang rule evaluation: no rules means allowed; otherwise rules are
     * applied in order and the last one whose `os` matches the current
     * platform (or which has no `os`, matching all) decides. Keeps
     * wrong-platform library artifacts (rare for non-native 1.12.2 libs)
     * out of the shared root.
     */
    internal fun isLibraryAllowed(rules: List<MojangRule>): Boolean = libraryRulesAllow(rules, mojangOs)

    internal fun clientJarRelPath(mcVersion: String): String =
        "net/minecraft/minecraft/$mcVersion/minecraft-$mcVersion.jar"

    /** Cached Mojang version json, next to the client jar in the shared root. */
    internal fun versionJsonRelPath(mcVersion: String): String =
        "net/minecraft/minecraft/$mcVersion/$mcVersion.json"

    internal fun assetIndexRelPath(assetIndexId: String): String = "indexes/$assetIndexId.json"

    internal fun assetObjectRelPath(hash: String): String = "objects/${hash.take(2)}/$hash"

    /**
     * [rel] under the shared libraries root, refused when it leaves it. Every
     * path here is built from something a document named: a maven coordinate, a
     * Minecraft version from a pack manifest, an installer's output.
     */
    private fun inLibraries(rel: String, label: String = rel): Path = resolveWithinRoot(librariesDir, rel, label)

    private fun objectAt(hash: String): Path = resolveWithinRoot(assetsDir, assetObjectRelPath(hash), hash)

    internal fun assetObjectUrl(hash: String): String =
        "${resourcesBaseUrl.trimEnd('/')}/${hash.take(2)}/$hash"

    // -- IO -------------------------------------------------------------------

    private suspend fun resolveVersionUrl(mcVersion: String): String {
        val manifest = json.decodeFromString(MojangVersionManifest.serializer(), fetchText(versionManifestUrl))
        return manifest.versions.firstOrNull { it.id == mcVersion }?.url
            ?: throw IOException("Minecraft version $mcVersion not found in Mojang version manifest")
    }

    /**
     * The Mojang version json for [mcVersion], from the on-disk cache when
     * present (a released version's json never changes), else fetched from the
     * manifest + persisted. The cache is what lets a relaunch skip the network.
     * A corrupt/partial cache (rare; writes are atomic) falls back to a refetch.
     */
    private suspend fun loadOrFetchVersion(mcVersion: String): MojangVersion {
        keptVersion(mcVersion)?.let { return it }
        val cachePath = inLibraries(versionJsonRelPath(mcVersion), mcVersion)
        val text = fetchText(resolveVersionUrl(mcVersion))
        val parsed = json.decodeFromString(MojangVersion.serializer(), text)
        runCatching { writeBytes(cachePath, text.toByteArray()) }
            .onFailure { log.warn("could not cache version json for {}", mcVersion, it) }
        return parsed
    }

    /** What Mojang says of [mcVersion], where it was read before and still reads. */
    private fun keptVersion(mcVersion: String): MojangVersion? {
        val path = inLibraries(versionJsonRelPath(mcVersion), mcVersion).takeIf { Files.isRegularFile(it) } ?: return null
        return runCatching { json.decodeFromString(MojangVersion.serializer(), readUtf8(path)) }
            .onFailure { log.warn("cached version json for {} unreadable", mcVersion) }
            .getOrNull()
    }

    /**
     * Returns the parsed asset index for [id], reusing the on-disk copy when it
     * already matches [sha1] (no refetch, no rewrite -- the offline path), else
     * fetching + verifying + persisting it.
     */
    private suspend fun ensureAssetIndex(id: String, url: String, sha1: String): MojangAssetIndex {
        val indexPath = resolveWithinRoot(assetsDir, assetIndexRelPath(id), id)
        val onDisk = if (Files.isRegularFile(indexPath)) runCatching { Files.readAllBytes(indexPath) }.getOrNull() else null
        val bytes = if (onDisk != null && DigestAlgorithm.SHA1.of(onDisk).equals(sha1, ignoreCase = true)) {
            onDisk
        } else {
            val fetched = fetchBytes(url)
            verifyOrThrow(fetched, sha1, "asset index $id")
            writeBytes(indexPath, fetched)
            fetched
        }
        return json.decodeFromString(MojangAssetIndex.serializer(), bytes.decodeToString())
    }

    /** The version manifest and a version json, both read while a person waits on a picker or a launch. */
    private suspend fun fetchText(url: String): String =
        httpClient.prepareGet(url) { metadataTimeout() }.execute { resp ->
            if (!resp.status.isSuccess()) throw IOException("GET $url -> HTTP ${resp.status}")
            resp.bodyAsText()
        }

    /** The body at [url], or null where there is nothing. Any other failure is thrown. */
    private suspend fun fetchTextOrNull(url: String): String? =
        httpClient.prepareGet(url) { metadataTimeout() }.execute { resp ->
            when {
                resp.status == HttpStatusCode.NotFound -> null
                !resp.status.isSuccess() -> throw IOException("GET $url -> HTTP ${resp.status}")
                else -> resp.bodyAsText()
            }
        }

    private suspend fun fetchBytes(url: String): ByteArray =
        httpClient.prepareGet(url).execute { resp ->
            if (!resp.status.isSuccess()) throw IOException("GET $url -> HTTP ${resp.status}")
            val buf = java.io.ByteArrayOutputStream()
            resp.bodyAsChannel().copyTo(buf)
            buf.toByteArray()
        }

    /**
     * Places the [seed]'s file for [task] when the shared root has none yet and
     * the file's sha1 is the one [task] expects. True when it was placed. A task
     * that names no sha1 has nothing to hold the file to, and is left to download.
     */
    private fun adoptFromSeed(task: DownloadTask, seed: RuntimeSeed): Boolean {
        if (task.sha1.isBlank() || Files.exists(task.dest)) return false
        val candidate = seedCandidate(task.dest, seed)?.takeIf { Files.isRegularFile(it) && !Files.isSymbolicLink(it) }
            ?: return false
        val matches = runCatching { DigestAlgorithm.SHA1.of(candidate).equals(task.sha1, ignoreCase = true) }.getOrDefault(false)
        if (!matches) {
            log.info("not taking {} from the offered tree: its contents are not the expected build", candidate)
            return false
        }
        return runCatching {
            linkOrCopy(candidate, task.dest)
            true
        }.onFailure { log.warn("could not place {} from the offered tree", task.dest, it) }.getOrDefault(false)
    }

    /** The bytes of [source] at [dest] as well, by a hard link where the disk takes one, which costs no space. */
    private fun linkOrCopy(source: Path, dest: Path) {
        Files.createDirectories(dest.parent)
        try {
            Files.createLink(dest, source)
        } catch (_: Exception) {
            val tmp = Files.createTempFile(dest.parent, "${dest.fileName}.", ".tmp")
            try {
                Files.copy(source, tmp, StandardCopyOption.REPLACE_EXISTING)
                moveAtomic(tmp, dest)
            } finally {
                val _ = runCatching { Files.deleteIfExists(tmp) }
            }
        }
    }

    /** Where [seed] would keep the file the shared roots keep at [dest]. */
    private fun seedCandidate(dest: Path, seed: RuntimeSeed): Path? {
        if (dest.fileName.toString().startsWith("minecraft-") && dest.startsWith(librariesDir.resolve("net/minecraft/minecraft"))) {
            seed.clientJar?.let { return it }
        }
        return when {
            dest.startsWith(assetsDir) -> seed.assetsDir?.resolve(assetsDir.relativize(dest).toString())
            dest.startsWith(librariesDir) -> seed.librariesDir?.resolve(librariesDir.relativize(dest).toString())
            else -> null
        }
    }

    private suspend fun fetchIfNeeded(task: DownloadTask) {
        transfers.fetch(task.toTransfer())
    }

    /**
     * Skip when the file is already present at the right size: content here is
     * addressed by hash in its own path (asset objects) or pinned by the manifest
     * sha1 at a maven coordinate (libraries), a same-size collision is not a
     * realistic threat, and re-hashing thousands of objects on every launch is
     * minutes of disk for an answer the paths already gave. An entry whose upstream
     * declares no size falls back to presence for the same reason -- refetching it
     * every launch would cost the network instead.
     *
     * Freshly downloaded bytes are always verified against the sha1 when there is
     * one, by the engine, before anything is published.
     */
    private fun DownloadTask.toTransfer(): Transfer = Transfer(
        url = url,
        dest = dest,
        expect = sha1.takeIf { it.isNotBlank() }?.let { Digest(DigestAlgorithm.SHA1, it) }
            ?: md5.takeIf { it.isNotBlank() }?.let { Digest(DigestAlgorithm.MD5, it) },
        size = size,
        skip = if (size > 0L) SkipIfPresent.BySize else SkipIfPresent.Presence,
    )

    private fun writeBytes(dest: Path, bytes: ByteArray) {
        Files.createDirectories(dest.parent)
        val tmp = Files.createTempFile(dest.parent, "${dest.fileName}.", ".tmp")
        try {
            Files.write(tmp, bytes)
            moveAtomic(tmp, dest)
        } finally {
            val _ = runCatching { Files.deleteIfExists(tmp) }
        }
    }

    /** Places installer-bundled jar bytes into the shared root, skip-if-present. */
    private fun placeBundled(dest: Path, bytes: ByteArray, sha1: String?) {
        if (Files.isRegularFile(dest) && (sha1 == null || DigestAlgorithm.SHA1.of(dest).equals(sha1, ignoreCase = true))) return
        if (sha1 != null && !DigestAlgorithm.SHA1.of(bytes).equals(sha1, ignoreCase = true)) {
            throw IOException("bundled library sha1 mismatch at $dest: expected $sha1, got ${DigestAlgorithm.SHA1.of(bytes)}")
        }
        writeBytes(dest, bytes)
    }

    /** Copies an installer-produced jar from the loader cache into the shared
     *  root, skip-if-present, verifying [sha1] against the source when known. */
    private fun placeLocal(dest: Path, src: Path, sha1: String?) {
        if (Files.isRegularFile(dest) && (sha1 == null || DigestAlgorithm.SHA1.of(dest).equals(sha1, ignoreCase = true))) return
        if (sha1 != null && !DigestAlgorithm.SHA1.of(src).equals(sha1, ignoreCase = true)) {
            throw IOException("local library sha1 mismatch at $src: expected $sha1, got ${DigestAlgorithm.SHA1.of(src)}")
        }
        Files.createDirectories(dest.parent)
        val tmp = Files.createTempFile(dest.parent, "${dest.fileName}.", ".tmp")
        try {
            Files.copy(src, tmp, StandardCopyOption.REPLACE_EXISTING)
            moveAtomic(tmp, dest)
        } finally {
            val _ = runCatching { Files.deleteIfExists(tmp) }
        }
    }

    private fun moveAtomic(tmp: Path, dest: Path) {
        try {
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: java.nio.file.FileAlreadyExistsException) {
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun verifyOrThrow(bytes: ByteArray, expectedSha1: String, label: String) {
        val actual = DigestAlgorithm.SHA1.of(bytes)
        if (!actual.equals(expectedSha1, ignoreCase = true)) {
            throw IOException("sha1 mismatch for $label: expected $expectedSha1, got $actual")
        }
    }

    companion object {
        const val VERSION_MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
        const val RESOURCES_BASE = "https://resources.download.minecraft.net"
        const val MAVEN_CENTRAL = "https://repo1.maven.org/maven2"

        /** How often the check of an offered tree reports progress, in files. */
        private const val SEED_PROGRESS_EVERY = 200

        /** What the game itself is started through from 1.6 on. What came before has it in its version file, as every version does. */
        const val VANILLA_MAIN_CLASS = "net.minecraft.client.main.Main"
    }
}
