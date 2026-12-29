package dev.hivens.launcher.curseforge

import dev.hivens.launcher.readingArchive
import dev.hivens.packs.api.InstanceFolders
import dev.hivens.launcher.util.instanceDirName
import dev.hivens.core.api.dto.curseforge.CfManifest
import dev.hivens.files.UnpackBudget
import dev.hivens.files.UnpackLimits
import dev.hivens.core.api.dto.curseforge.CfModLoader
import dev.hivens.launch.IJavaManager
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.InstanceRuntime
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.launch.runtime.RuntimeProvisioner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipFile

/**
 * Best-effort install of a CurseForge modpack export (`.zip` with a
 * `manifest.json`). Without the CurseForge API, the `files[]` (project/file ids)
 * cannot be resolved to download URLs, so only the `overrides/` tree (configs
 * and any jars the author bundled) installs; the count of unresolved mods is
 * recorded on the instance notes for the user to fetch manually. The resulting
 * instance is [PackOrigin.Local] -- with no API there is no version feed to
 * track for updates, so a tracked CurseForge origin would promise nothing.
 */
class CurseForgeZipInstaller(
    private val json: Json,
    private val javaManager: IJavaManager,
    private val runtimeProvisioner: RuntimeProvisioner,
    private val repository: PackRepository,
    private val dataDir: Path,
) {
    private val log = LoggerFactory.getLogger(CurseForgeZipInstaller::class.java)

    suspend fun install(
        zip: Path,
        onReserveDir: (Path) -> Unit = {},
        progress: (current: Int, total: Int, filename: String) -> Unit = { _, _, _ -> },
    ): PackInstance = withContext(Dispatchers.IO) {
        ZipFile(zip.toFile()).use { z ->
            val manifestEntry = z.getEntry(MANIFEST)
                ?: throw IOException("not a CurseForge export: no $MANIFEST at the archive root")
            val manifest = json.decodeFromString(
                CfManifest.serializer(),
                readingArchive(z.name) { z.getInputStream(manifestEntry).readBytes() }.decodeToString(),
            )
            val mcVersion = manifest.minecraft.version.ifBlank {
                throw IOException("CurseForge manifest has no minecraft.version")
            }
            val (loaderName, loaderVersion) = resolveCfLoader(manifest.minecraft.modLoaders) { runtimeProvisioner.loaders.called(it)?.loader }
            val displayName = manifest.name.ifBlank { "Imported pack" }

            val instanceId = UUID.randomUUID().toString()
            val instanceDirName = instanceDirName(displayName, instanceId)
            val clientDir = InstanceFolders.of(dataDir, instanceDirName)
            // Reserved before it exists, as the other installers do: a directory that
            // already existed when reserved is not one a cancel or a failure removes.
            onReserveDir(clientDir)
            Files.createDirectories(clientDir)

            // Only the overrides tree installs (configs + any bundled jars); the
            // project/file-id mods need the CF API we deliberately don't use.
            val overridesPrefix = manifest.overrides.trimEnd('/') + "/"
            extractOverrides(z, overridesPrefix, clientDir, UnpackLimits.packContent(Files.size(zip)), progress)

            runtimeProvisioner.ensureRuntime(mcVersion, loaderName, loaderVersion, progress)

            val unresolved = manifest.files.size
            val notes = if (unresolved > 0) {
                "Imported from CurseForge. $unresolved mod(s) reference CurseForge project/file ids " +
                    "and need a manual download (Nexira uses no CurseForge API key)."
            } else {
                "Imported from CurseForge."
            }
            val instance = PackInstance(
                id = instanceId,
                packRef = PackReference(
                    origin = PackOrigin.Local,
                    id = instanceId,
                    version = manifest.version.ifBlank { null },
                ),
                displayName = displayName,
                instanceDirName = instanceDirName,
                createdAtEpoch = Instant.now().epochSecond,
                pinnedPackVersion = manifest.version.ifBlank { null },
                runtime = InstanceRuntime(),
                notes = notes,
                cachedManifest = CachedManifestSnapshot(
                    minecraftVersion = mcVersion,
                    loaderName = loaderName ?: "vanilla",
                    loaderVersion = loaderVersion,
                    javaMajor = javaManager.detectJavaVersion(mcVersion),
                    javaDeclared = false,
                ),
            )
            repository.put(instance)
            log.info(
                "curseforge: registered instance {} ('{}'); overrides-only, {} mod(s) need manual download",
                instanceId, displayName, unresolved,
            )
            instance
        }
    }

    private suspend fun extractOverrides(
        zip: ZipFile,
        prefix: String,
        clientDir: Path,
        limits: UnpackLimits,
        progress: (current: Int, total: Int, filename: String) -> Unit,
    ) {
        val budget = UnpackBudget(limits, "CurseForge overrides")
        val overrides = zip.entries().asSequence()
            .filter { !it.isDirectory && it.name.startsWith(prefix) && it.name.length > prefix.length }
            .toList()
        overrides.forEachIndexed { index, entry ->
            currentCoroutineContext().ensureActive()
            val relative = entry.name.removePrefix(prefix)
            progress(index, overrides.size, relative)
            val dest = safeResolve(clientDir, relative)
            Files.createDirectories(dest.parent)
            budget.entry()
            readingArchive(entry.name) { zip.getInputStream(entry).use { input -> budget.copyTo(input, dest) } }
        }
    }

    /** Resolves [relative] under [base], rejecting traversal that escapes it. */
    private fun safeResolve(base: Path, relative: String): Path {
        val root = base.normalize()
        val resolved = root.resolve(relative).normalize()
        if (!resolved.startsWith(root)) {
            throw SecurityException("CurseForge entry escapes the instance dir: $relative")
        }
        return resolved
    }

    private companion object {
        const val MANIFEST = "manifest.json"
    }
}

/**
 * Map the CurseForge primary mod-loader entry to a (loader id, version) pair. CF ids are `name-version`
 * (`forge-47.2.0`), and [called] answers which loader a name is. A name nobody brought a loader for is kept, so the
 * runtime refuses the pack by it rather than start it as vanilla. Returns (null, "") for a vanilla pack.
 */
internal fun resolveCfLoader(modLoaders: List<CfModLoader>, called: (name: String) -> String?): Pair<String?, String> {
    val primary = modLoaders.firstOrNull { it.primary } ?: modLoaders.firstOrNull() ?: return null to ""
    val dashes = primary.id.indices.filter { it > 0 && primary.id[it] == '-' }
    if (dashes.isEmpty()) return null to ""
    // A name can hold a dash of its own and so can a version, so the longest name that is somebody's is the one.
    for (dash in dashes.reversed()) {
        called(primary.id.substring(0, dash))?.let { return it to primary.id.substring(dash + 1) }
    }
    return primary.id.substringBefore('-') to primary.id.substringAfter('-')
}
