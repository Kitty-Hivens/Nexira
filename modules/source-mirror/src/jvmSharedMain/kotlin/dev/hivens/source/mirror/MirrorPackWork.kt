package dev.hivens.source.mirror

import dev.hivens.core.api.dto.smrt.SmrtBuildDiff
import dev.hivens.core.smrt.contents
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.BuildChanges
import dev.hivens.packs.api.BuildContents
import dev.hivens.packs.api.BuildReader
import dev.hivens.packs.api.EntryChange
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory
import dev.hivens.packs.api.PackRepair
import dev.hivens.packs.api.PackUpdater
import dev.hivens.launcher.PackInstaller
import dev.hivens.launcher.smrt.DownloadReason
import dev.hivens.launcher.smrt.SmrtPackClient
import dev.hivens.packs.api.PackArt
import dev.hivens.packs.api.PackRepairer
import dev.hivens.packs.api.SourceInstaller
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.packs.api.PackReattacher
import dev.hivens.launcher.update.PackUpdateService

/**
 * What the mirror does to the packs it installs: a build synced from its manifest, updates,
 * reattach and repair against the manifests it publishes per build, and the summary's
 * icon and banner as its cover.
 *
 * The build installed is the one picked, read by its own manifest: the mirror's current
 * build is never fetched in its place.
 */
class MirrorPackWork(
    private val client: SmrtPackClient,
    private val packs: PackInstaller,
    updates: PackUpdateService,
) : SourcePackWork {
    override val installer: SourceInstaller = SourceInstaller { build, onReserveDir, progress ->
        val summary = client.fetchSummary(build.packId)
        val manifest = client.manifestToDownload(build.packId, build.key, DownloadReason.Install)
        packs.install(build.packId, summary, manifest, onReserveDir, progress)
    }

    override val updater: PackUpdater = updates

    override val reattacher: PackReattacher = updates

    override val repairer: PackRepairer = object : PackRepairer {
        override suspend fun repair(instance: PackInstance, progress: ((Int, Int, String) -> Unit)?) = put(instance, modsAlone = false, progress)

        override suspend fun repairForLaunch(instance: PackInstance, progress: ((Int, Int, String) -> Unit)?) = put(instance, modsAlone = true, progress)

        private suspend fun put(instance: PackInstance, modsAlone: Boolean, progress: ((Int, Int, String) -> Unit)?): PackRepair {
            val report = updates.verifyAndRepair(instance, modsAlone, progress)
            return PackRepair(report.checked, report.repaired.size, report.failed.keys.toList())
        }
    }

    override val keepsModsToTheBuild: Boolean = true

    override val namesJava: Boolean = true

    override val contents: BuildReader = object : BuildReader {
        override suspend fun read(packId: String, build: String?): BuildContents =
            (if (build.isNullOrBlank()) client.fetchManifest(packId) else client.fetchManifestVersion(packId, build)).contents()

        /** A manifest names files and not versions. The mirror's own comparison knows them, and without it they are left out. */
        override suspend fun changes(packId: String, from: String, to: String): BuildChanges {
            val changes = super.changes(packId, from, to)
            val compared = try {
                client.fetchDiff(packId, from, to)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.info("The mirror did not compare {} {} with {}, so no versions are shown: {}", packId, from, to, e.toString())
                return changes
            }
            return changes.withVersions(compared)
        }
    }

    override suspend fun art(packId: String): PackArt = client.fetchSummary(packId).let { PackArt(it.iconUrl, it.bannerUrl) }

    private companion object {
        val log = LoggerFactory.getLogger(MirrorPackWork::class.java)
    }
}

/** These changes with the versions the mirror's comparison [compared] knows. */
internal fun BuildChanges.withVersions(compared: SmrtBuildDiff): BuildChanges {
    val updated = compared.modsUpdated.associateBy { it.filename }
    val alone = (compared.modsAdded + compared.modsRemoved).associate { it.filename to it.version }
    return copy(
        entries = entries.map { change ->
            val name = change.entry.fileName
            when {
                !change.entry.isMod -> change
                change is EntryChange.Updated -> updated[name]?.let { change.copy(from = change.from.copy(version = it.versionFrom), entry = change.entry.copy(version = it.versionTo)) } ?: change
                change is EntryChange.Added -> change.copy(entry = change.entry.copy(version = alone[name]))
                change is EntryChange.Removed -> change.copy(entry = change.entry.copy(version = alone[name]))
                else -> change
            }
        },
    )
}
