package dev.hivens.launcher

import dev.hivens.packs.api.InstanceFolders
import dev.hivens.launcher.util.instanceDirName
import dev.hivens.core.api.dto.smrt.SmrtPackManifest
import dev.hivens.core.api.dto.smrt.SmrtPackSummary
import dev.hivens.core.api.dto.smrt.toBaselineManifest
import dev.hivens.core.api.dto.smrt.toDomain
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.InstanceRuntime
import dev.hivens.core.data.OptionalContentRules
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackReference
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launcher.smrt.SmrtSyncService
import dev.hivens.launcher.sources.EngineSources
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.time.Instant
import java.util.UUID

/**
 * Composes a mirror-hosted pack install: download via
 * [SmrtSyncService], record the resulting [PackInstance] in the
 * launcher's [PackRepository]. Each call creates a NEW instance
 * (own UUID, own instance directory), so installing the same pack
 * twice yields two independent installs the way Modrinth /
 * Prism do -- the user can fork-style experiment without touching
 * the original.
 *
 * The progress callback wraps [SmrtSyncService]'s progress hook so
 * the UI can render a single (current, total, filename) tuple
 * without knowing the internal sync stages.
 *
 * Exceptions: any failure inside [SmrtSyncService.sync] (SHA
 * mismatch, network, schema bump) propagates. We do NOT call
 * `repository.put(...)` on a failed sync -- a half-downloaded
 * pack should not appear in Library as if usable. The half-written
 * directory under `instances/` is left behind on disk for forensics;
 * a follow-up cleanup pass can remove orphan instance dirs that
 * have no matching registry entry.
 */
class PackInstaller(
    private val syncService: SmrtSyncService,
    private val runtimeProvisioner: RuntimeProvisioner,
    private val repository: PackRepository,
    private val dataDir: Path,
) {
    private val log = LoggerFactory.getLogger(PackInstaller::class.java)

    suspend fun install(
        packId: String,
        summary: SmrtPackSummary,
        manifest: SmrtPackManifest,
        onReserveDir: (Path) -> Unit = {},
        progress: (current: Int, total: Int, filename: String) -> Unit = { _, _, _ -> },
    ): PackInstance {
        val instanceId  = UUID.randomUUID().toString()
        val instanceDir = instanceDirName(packId, instanceId)
        val clientDir   = InstanceFolders.of(dataDir, instanceDir)

        // Reserve before any bytes land, so a cancel that fires inside sync
        // still knows which partial dir to remove.
        onReserveDir(clientDir)

        log.info("install: pack={} version={} -> instance={} dir={}",
            packId, manifest.packVersion, instanceId, clientDir)

        // Optional-content defaults from the manifest: each optional mod
        // (required=false) seeds at its default_enabled, each optional asset on.
        // Sync places toggled-off optionals as `.disabled` so a later flip is a
        // rename, not a re-download.
        val optionalToggles = OptionalContentRules.defaultToggles(manifest)
        // The same manifest object everything below is recorded from. Handing sync a
        // pack id instead let it fetch the pack's current build, so a user who picked
        // an older one got that build's pin and baseline over the newest build's files.
        syncService.sync(
            manifest  = manifest,
            clientDir = clientDir,
            progress  = progress,
            enabledState = OptionalContentRules.enabledState(manifest.mods, optionalToggles),
            assetState = OptionalContentRules.assetState(manifest.assets, optionalToggles),
        )

        // Provision the canonical runtime (vanilla + loader libraries + client +
        // assets) into the shared roots -- once per MC version, shared across
        // instances. Heavy first-run download with progress; idempotent after.
        runtimeProvisioner.ensureRuntime(
            mcVersion = manifest.minecraft.version,
            loaderName = manifest.loader.name,
            loaderVersion = manifest.loader.version,
            progress = progress,
        )

        val instance = PackInstance(
            id                    = instanceId,
            packRef               = PackReference(
                origin  = EngineSources.Mirror,
                id      = packId,
                // A mirror build that declares no version floats, same as the
                // mrpack and CurseForge installers resolve it. The empty string
                // would read as a pin at every later comparison.
                version = manifest.packVersion.ifBlank { null },
            ),
            displayName           = summary.displayName,
            iconUrl               = summary.iconUrl,
            bannerUrl             = summary.bannerUrl,
            instanceDirName       = instanceDir,
            createdAtEpoch        = Instant.now().epochSecond,
            lastPlayedEpochOrZero = 0L,
            pinnedPackVersion     = manifest.packVersion.ifBlank { null },
            runtime               = InstanceRuntime(),  // heap left to the global adaptive sizer
            optionalContent       = optionalToggles,
            forkedFrom            = null,
            notes                 = "",
            cachedManifest        = CachedManifestSnapshot(
                minecraftVersion = manifest.minecraft.version,
                loaderName       = manifest.loader.name,
                loaderVersion    = manifest.loader.version,
                javaMajor        = manifest.java.major,
                javaDeclared     = true,
                authRequirement  = manifest.auth?.toDomain(),
            ),
            installedManifest     = manifest.toBaselineManifest(),
        )
        repository.put(instance)
        log.info("install: registered instance {} in repository", instanceId)
        return instance
    }
}
