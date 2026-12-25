package dev.hivens.launcher.imports

import dev.hivens.packs.api.InstanceFolders
import dev.hivens.launcher.util.instanceDirName
import dev.hivens.launch.IJavaManager
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.InstanceRuntime
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.launch.runtime.RuntimeProvisioner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.util.UUID

/**
 * Creates an empty local pack from scratch: pick a Minecraft version and loader,
 * get a registered, launchable [PackInstance] with nothing in it -- the starting
 * point for authoring a pack by hand (add mods from the Content tab's Modrinth
 * browser or drop in local jars). The from-nothing sibling of the installers /
 * [ForeignInstanceImporter], which all start from existing content.
 *
 * [loader] is the LoaderRegistry id (`forge` / `neoforge` / `fabric` / `quilt`)
 * or null for vanilla. A blank [loaderVersion] asks the resolver for its latest,
 * and the version it resolved is what the pack records. Cleanroom and lwjgl3ify
 * have no latest to offer and need one named. ensureRuntime surfaces an
 * unresolvable loader as an error rather than a broken instance.
 */
class LocalPackCreator(
    private val runtimeProvisioner: RuntimeProvisioner,
    private val javaManager: IJavaManager,
    private val repository: PackRepository,
    private val dataDir: Path,
) {
    private val log = LoggerFactory.getLogger(LocalPackCreator::class.java)

    suspend fun create(
        name: String,
        mcVersion: String,
        loader: String?,
        loaderVersion: String = "",
        onReserveDir: (Path) -> Unit = {},
        progress: (current: Int, total: Int, file: String) -> Unit = { _, _, _ -> },
    ): PackInstance = withContext(Dispatchers.IO) {
        val mc = mcVersion.trim().takeIf { it.isNotEmpty() }
            ?: throw IOException("Cannot create a pack without a Minecraft version.")
        val displayName = name.trim().ifEmpty { "New pack" }
        val loaderId = loader?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "vanilla" }
        val instanceId = UUID.randomUUID().toString()
        val instanceDirName = instanceDirName(displayName, instanceId)
        val clientDir = InstanceFolders.of(dataDir, instanceDirName)
        onReserveDir(clientDir)
        // Seed the folders the Content-tab browser writes into, so adding the
        // first mod does not have to create them.
        Files.createDirectories(clientDir.resolve("mods"))
        Files.createDirectories(clientDir.resolve("config"))
        log.info("create: '{}' ({} {} on {}) -> {}", displayName, loaderId ?: "vanilla", loaderVersion, mc, clientDir)

        // What the loader resolved to, recorded instead of a blank: a blank version
        // was "the latest" again on every launch.
        val resolved = runtimeProvisioner.ensureRuntime(mc, loaderId, loaderVersion, progress)

        val instance = PackInstance(
            id = instanceId,
            packRef = PackReference(origin = PackOrigin.Local, id = sanitize(displayName).lowercase(), version = null),
            displayName = displayName,
            instanceDirName = instanceDirName,
            createdAtEpoch = Instant.now().epochSecond,
            runtime = InstanceRuntime(),
            // No note. A note is for something the player has to know and cannot
            // see -- an import that left files unresolved. That this pack was
            // built here is already on the page as the Local badge, and saying it
            // again in a banner is a permanent notice carrying no information.
            notes = "",
            cachedManifest = CachedManifestSnapshot(
                minecraftVersion = mc,
                loaderName = loaderId ?: "vanilla",
                loaderVersion = resolved.loaderVersion ?: "",
                javaMajor = javaManager.detectJavaVersion(mc),
                javaDeclared = false,
            ),
        )
        repository.put(instance)
        log.info("create: registered instance {}", instanceId)
        instance
    }

    private fun sanitize(raw: String): String = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").take(96)
}
