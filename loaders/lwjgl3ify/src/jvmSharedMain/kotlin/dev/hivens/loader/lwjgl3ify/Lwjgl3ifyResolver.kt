package dev.hivens.loader.lwjgl3ify

import dev.hivens.launch.api.loader.LibrarySpec
import dev.hivens.launch.api.loader.LoaderProfile
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.launch.api.loader.LoaderStart
import dev.hivens.launch.api.loader.LoaderVersionJson
import dev.hivens.launch.api.loader.LoaderVersionOption
import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.api.loader.MojangLibrary
import dev.hivens.launch.api.loader.flattenArguments
import dev.hivens.loader.kit.ForgeFamily
import dev.hivens.loader.kit.extractTweakClassArgs
import dev.hivens.loader.kit.githubReleaseVersions
import dev.hivens.machine.Platform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.IOException

/**
 * lwjgl3ify resolver: Minecraft 1.7.10 modernised onto LWJGL3 and Java 21+.
 *
 * Unlike Cleanroom (a legacy launchwrapper profile) lwjgl3ify ships a MODERN
 * `arguments` profile even though the game is 1.7.10. Verified against the 3.0.x
 * release `version.json` asset (self-contained, `inheritsFrom` null): the main
 * class is RetroFuturaBootstrap's `MainStartOnFirstThread`, the jvm args carry
 * `-Djava.system.class.loader=...RfbSystemClassLoader` plus the add-opens block
 * under os rules, and RFB itself is shaded into the `lwjgl3ify:forgePatches`
 * jar. Forge 1.7.10, scala, the vanilla libraries and the LWJGL3 set are all
 * resolved to Maven Central / the GTNH nexus in that one file.
 *
 * Two shapes differ from Cleanroom and are handled here:
 *  - the LWJGL3 natives are separate artifacts with the platform in the NAME
 *    (`org.lwjgl:lwjgl-opengl-natives-linux:3.4.2`), not a classifier;
 *    [MavenCoord.nativeClassifier] normalises both, so the native/classpath
 *    partition and the host filter work unchanged.
 *  - the jvm args are flattened for this host ([flattenArguments] applies the os
 *    rules) and the launcher-owned tokens (`-cp ${classpath}`,
 *    `-Djava.library.path`) are stripped. Nothing with a `${}` placeholder
 *    survives, so the command builder takes its flat-classpath path -- the
 *    1.7.10 client belongs ON `-cp`, which the module-path path would drop.
 *
 * The LWJGL swap reuses the loader model: [LoaderProfile.removeFromBase] drops
 * the vanilla LWJGL2 group and [LoaderProfile.nativesOverride] adds the LWJGL3
 * host natives, while unrelated vanilla natives (jinput) survive.
 *
 * Empty-url library entries (jinput / twitch platform natives) are skipped: they
 * carry no download source here because they come from the vanilla 1.7.10 base,
 * which the provisioner already resolves and merges under the overlay.
 *
 * The Java is the one the release's `version.json` names, and it moves with the releases: 17
 * up to 2.1, 21 in the first of 3.0, 25 since.
 */
class Lwjgl3ifyResolver(
    private val setup: LoaderSetup,
    osName: String = (System.getProperty("os.name") ?: ""),
    private val releaseBase: String = LWJGL3IFY_RELEASES,
    private val releasesApi: String = LWJGL3IFY_RELEASES_API,
) : LoaderResolver {

    private val log = LoggerFactory.getLogger(Lwjgl3ifyResolver::class.java)
    private val mojangOs: String = Platform.classify(osName).mojang
    private val json get() = setup.json

    override fun knownJava(mcVersion: String, loaderVersion: String): Int = kept(loaderVersion)?.javaVersion?.majorVersion ?: LWJGL3IFY_JAVA_MAJOR

    /** The release's own json where it was fetched before and still reads. */
    private fun kept(loaderVersion: String): LoaderVersionJson? =
        setup.keep.readText(setup.keep.fileFor(loaderVersion, "version.json"))
            ?.let { runCatching { json.decodeFromString(LoaderVersionJson.serializer(), it) }.getOrNull() }

    override suspend fun resolve(mcVersion: String, loaderVersion: String): LoaderProfile =
        withContext(Dispatchers.IO) {
            // No index to ask for the latest, as with Cleanroom.
            if (loaderVersion.isBlank()) throw IOException("lwjgl3ify needs a version to install, and none was given")
            // As with Cleanroom: one Minecraft version, and nothing else to layer onto.
            if (mcVersion != LWJGL3IFY_MINECRAFT) throw IOException("lwjgl3ify runs on Minecraft $LWJGL3IFY_MINECRAFT, not $mcVersion")
            val parsed = kept(loaderVersion) ?: run {
                val url = "${releaseBase.trimEnd('/')}/$loaderVersion/version.json"
                log.info("lwjgl3ify: fetching profile {}", url)
                val text = setup.fetch.textOrNull(url)
                    ?: throw IOException("lwjgl3ify $loaderVersion: nothing is published at $url")
                json.decodeFromString(LoaderVersionJson.serializer(), text).also { setup.keep.writeText(setup.keep.fileFor(loaderVersion, "version.json"), text) }
            }
            buildProfile(parsed).copy(version = loaderVersion)
        }

    override fun start(mcVersion: String, profile: LoaderProfile): LoaderStart =
        LoaderStart(
            bootsThrough = ForgeFamily::bootsThrough,
            codeProperties = ForgeFamily.CODE_PROPERTIES,
            remade = ForgeFamily.remadeByLaunchwrapper(mcVersion),
        )

    override suspend fun availableVersions(mcVersion: String): List<LoaderVersionOption> =
        if (mcVersion != LWJGL3IFY_MINECRAFT) emptyList()
        else withContext(Dispatchers.IO) {
            githubReleaseVersions(setup, releasesApi) { "version.json" }
        }

    /**
     * Translates the release `version.json` into a launch profile. Pure over the
     * parsed model (host os fixed at construction), so it is tested against a
     * real profile without a download.
     */
    internal fun buildProfile(version: LoaderVersionJson): LoaderProfile {
        val specs = version.libraries.mapNotNull { toSpecOrNull(it) }
        val (natives, classpath) = specs.partition { it.coord.nativeClassifier != null }
        val args = version.arguments
        return LoaderProfile(
            libraries = classpath,
            mainClass = version.mainClass,
            version = "",
            jvmArgs = listOf(ForgeFamily.ANY_CLIENT_SIGNATURE) + stripCommandOwnedArgs(flattenArguments(args?.jvm.orEmpty(), mojangOs)),
            gameArgs = extractTweakClassArgs(flattenArguments(args?.game.orEmpty(), mojangOs)),
            removeFromBase = { it.group == LWJGL2_GROUP || it.groupArtifact in SUPERSEDED_BY_FORGEPATCHES },
            nativesOverride = natives,
            javaMajor = version.javaVersion?.majorVersion ?: LWJGL3IFY_JAVA_MAJOR,
        )
    }

    /** A version.json library as a Maven download spec, or null when its url is
     *  empty -- those entries (jinput / twitch platform natives) come from the
     *  vanilla 1.7.10 base and the provisioner resolves them there. */
    private fun toSpecOrNull(lib: MojangLibrary): LibrarySpec? {
        val artifact = lib.downloads?.artifact ?: return null
        val url = artifact.url.ifBlank { return null }
        return LibrarySpec(MavenCoord.parse(lib.name), url = url, sha1 = artifact.sha1, size = artifact.size)
    }

    /**
     * Drops the tokens the launch command emits for itself -- its own
     * `-cp ${classpath}` pair and `-Djava.library.path` -- from the flattened jvm
     * args, leaving RFB's system-classloader arg and the add-opens block. None of
     * those carry a `${}` placeholder, so the command builder keeps this on the
     * flat-classpath path (client jar on `-cp`), which 1.7.10 requires.
     */
    internal fun stripCommandOwnedArgs(flat: List<String>): List<String> {
        val out = ArrayList<String>(flat.size)
        var i = 0
        while (i < flat.size) {
            val token = flat[i]
            when {
                token == "-cp" || token == "-classpath" || token == "--class-path" ->
                    i += if (i + 1 < flat.size) 2 else 1
                token == $$"${classpath}" -> i += 1
                token.startsWith("-Djava.library.path") -> i += 1
                else -> {
                    out += token
                    i += 1
                }
            }
        }
        return out
    }

    companion object {
        const val LWJGL3IFY_RELEASES = "https://github.com/GTNewHorizons/lwjgl3ify/releases/download"
        const val LWJGL3IFY_RELEASES_API = "https://api.github.com/repos/GTNewHorizons/lwjgl3ify/releases?per_page=50"
        /** Vanilla's LWJGL2 maven group, dropped so LWJGL3 is the only LWJGL on -cp. */
        const val LWJGL2_GROUP = "org.lwjgl.lwjgl"

        /**
         * Vanilla 1.7.10 Apache Commons that forgePatches ships newer copies of.
         * The RFB Pack200 unpacker (commons-compress harmony, shaded in
         * forgePatches) calls `BoundedInputStream.builder()`, which only exists in
         * the newer commons-io; left on -cp the vanilla `commons-io:2.4` shadows
         * it and the binpatch step dies with NoSuchMethodError. The lwjgl3ify MMC
         * profile drops these three for the same reason -- keep commons-logging /
         * commons-codec, which forgePatches does not supersede.
         */
        val SUPERSEDED_BY_FORGEPATCHES = setOf(
            "commons-io:commons-io",
            "org.apache.commons:commons-compress",
            "org.apache.commons:commons-lang3",
        )
        /** The one Minecraft version lwjgl3ify builds on. */
        const val LWJGL3IFY_MINECRAFT = "1.7.10"
        /** What its releases have been made for since the middle of 3.0, for one whose json is not here yet. */
        const val LWJGL3IFY_JAVA_MAJOR = 25
    }
}
