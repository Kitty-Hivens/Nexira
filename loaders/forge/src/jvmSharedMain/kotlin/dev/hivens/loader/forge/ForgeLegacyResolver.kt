package dev.hivens.loader.forge

import dev.hivens.launch.api.loader.LibrarySpec
import dev.hivens.launch.api.loader.LoaderProfile
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.launch.api.loader.LoaderStart
import dev.hivens.launch.api.loader.LoaderVersionJson
import dev.hivens.launch.api.loader.LoaderVersionOption
import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.api.loader.MojangLibrary
import dev.hivens.loader.kit.ForgeFamily
import dev.hivens.loader.kit.extractTweakClassArgs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipFile

/**
 * Forge resolver for the launchwrapper era (<= 1.12.2). These versions need NO
 * install-time processors: the official vanilla client plus the forge libraries
 * on the classpath is enough, validated against a full 1.12.2 modpack. Modern
 * Forge / NeoForge (1.13+) DO patch the client and are a separate resolver.
 *
 * The official installer carries a `version.json` that is a vanilla overlay:
 * `mainClass` = launchwrapper, the forge library set, and
 * `--tweakClass net.minecraftforge.fml.common.launcher.FMLTweaker` inside
 * `minecraftArguments`. Library artifacts with a URL are downloaded by the
 * provisioner; the forge universal jar carries an EMPTY url and lives in the
 * installer's `maven/<path>` tree, so it is returned as bundled bytes.
 *
 * A named version's installer is kept, beside the build it resolved to. Fetched into a temp file and thrown away
 * before, every launch of every 1.12.2 pack read the maven's metadata and downloaded the installer again, and
 * none of them could start offline.
 */
class ForgeLegacyResolver(
    private val setup: LoaderSetup,
    private val forgeMavenBase: String = FORGE_MAVEN,
) : LoaderResolver {

    private val log = LoggerFactory.getLogger(ForgeLegacyResolver::class.java)
    private val json get() = setup.json
    private val keep get() = setup.keep

    override suspend fun resolve(mcVersion: String, loaderVersion: String): LoaderProfile =
        withContext(Dispatchers.IO) {
            // Kept by the version the pack names, which for a build nobody published
            // is not the one installed: the answer to that is kept alongside.
            val named = loaderVersion.takeIf { it.isNotBlank() }
            named?.let { fromCache(mcVersion, it) }?.let { return@withContext it }

            val build = resolveForgeBuild(mcVersion, loaderVersion)
            val key = "$mcVersion-${named ?: build}"
            val slug = "$mcVersion-$build"
            val installerUrl =
                "${forgeMavenBase.trimEnd('/')}/net/minecraftforge/forge/$slug/forge-$slug-installer.jar"
            log.info("forge: fetching installer {}", installerUrl)
            val kept = keep.fileFor(key, INSTALLER)
            val installer = kept ?: Files.createTempFile("forge-$slug-installer", ".jar")
            try {
                setup.fetch.file(installerUrl, installer)
                profileFrom(installer, slug, build).also { keep.writeText(keep.fileFor(key, BUILD), build) }
            } finally {
                if (kept == null) Files.deleteIfExists(installer)
            }
        }

    /** The profile from a kept installer, or null when there is none or it does not read. */
    private fun fromCache(mcVersion: String, named: String): LoaderProfile? {
        val key = "$mcVersion-$named"
        val build = keep.readText(keep.fileFor(key, BUILD))?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val installer = keep.fileFor(key, INSTALLER)?.takeIf { Files.isRegularFile(it) } ?: return null
        return runCatching { profileFrom(installer, "$mcVersion-$build", build) }
            .onFailure {
                log.warn("forge: kept installer for {} does not read, fetching it again", key, it)
                keep.discard(installer)
            }
            .getOrNull()
    }

    private fun profileFrom(installer: Path, slug: String, build: String): LoaderProfile =
        ZipFile(installer.toFile()).use { zip ->
            val versionEntry = zip.getEntry("version.json")
                ?: throw IOException("forge installer $slug has no version.json")
            val version = json.decodeFromString(
                LoaderVersionJson.serializer(),
                zip.getInputStream(versionEntry).readBytes().decodeToString(),
            )
            LoaderProfile(
                libraries = version.libraries.map { toSpec(it, zip) },
                mainClass = version.mainClass,
                version = build,
                jvmArgs = listOf(ForgeFamily.ANY_CLIENT_SIGNATURE),
                gameArgs = extractTweakArgs(version.minecraftArguments),
            )
        }

    private fun toSpec(lib: MojangLibrary, zip: ZipFile): LibrarySpec {
        val coord = MavenCoord.parse(lib.name)
        val artifact = lib.downloads?.artifact
            ?: throw IOException("forge library ${lib.name} has no downloads.artifact")
        if (artifact.url.isNotBlank()) {
            return LibrarySpec(coord, url = artifact.url, sha1 = artifact.sha1, size = artifact.size)
        }
        val entry = zip.getEntry("maven/${artifact.path}")
            ?: throw IOException("forge bundled library missing from installer: maven/${artifact.path}")
        return LibrarySpec(
            coord = coord,
            sha1 = artifact.sha1,
            size = artifact.size,
            bundled = zip.getInputStream(entry).readBytes(),
        )
    }

    /**
     * Extracts only the forge-added `--tweakClass <x>` from the installer's
     * `minecraftArguments`; the vanilla game args (username, gameDir, ...) are
     * produced by the command builder. Falls back to the canonical FML tweaker.
     */
    internal fun extractTweakArgs(minecraftArguments: String?): List<String> =
        extractTweakClassArgs(minecraftArguments).ifEmpty { DEFAULT_TWEAK_ARGS }

    /**
     * The Forge build to actually install. Returns [requested] when it is
     * published on Forge maven; otherwise the latest official build for
     * [mcVersion]. SmartyCraft declares custom/patched build numbers that were
     * never released (e.g. 1.12.2-14.23.5.2922; official 1.12.2 tops out at
     * 2864) -- a nearby official build runs the same pack, since the FML
     * handshake matches on the mod list, not the Forge build.
     */
    internal suspend fun resolveForgeBuild(mcVersion: String, requested: String): String {
        val builds = ForgeMaven.builds(setup, forgeMavenBase, mcVersion)
        if (builds.isEmpty()) throw IOException("no Forge builds for Minecraft $mcVersion on Forge maven")
        // Accepted with its Minecraft prefix too (`1.12.2-14.23.5.2860`), the way
        // other launchers write it, rather than read as a build nobody published.
        val build = requested.removePrefix("$mcVersion-")
        if (build in builds) return build
        val latest = builds.maxWith { a, b -> ForgeMaven.compareBuilds(a, b) }
        log.warn(
            "forge build {} is not published for {} (custom/non-official?); using nearest official {}",
            requested, mcVersion, latest,
        )
        return latest
    }

    override fun start(mcVersion: String, profile: LoaderProfile): LoaderStart =
        LoaderStart(bootsThrough = ForgeFamily::bootsThrough, splash = ForgeFamily.SPLASH, codeProperties = ForgeFamily.CODE_PROPERTIES)

    /** Every Forge build for [mcVersion], newest first, the promoted one marked, which one maven serves for both eras. */
    override suspend fun availableVersions(mcVersion: String): List<LoaderVersionOption> = withContext(Dispatchers.IO) {
        ForgeMaven.versions(setup, forgeMavenBase, mcVersion)
    }

    companion object {
        const val FORGE_MAVEN = ForgeMaven.MAVEN
        private const val INSTALLER = "installer.jar"
        private const val BUILD = "build"
        val DEFAULT_TWEAK_ARGS = listOf("--tweakClass", "net.minecraftforge.fml.common.launcher.FMLTweaker")
    }
}
