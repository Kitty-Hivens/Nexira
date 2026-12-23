package dev.hivens.source.mirror

import dev.hivens.packs.api.PackRepair
import dev.hivens.packs.api.PackUpdater
import dev.hivens.launcher.PackInstaller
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
        val manifest = client.fetchManifestVersion(build.packId, build.key)
        packs.install(build.packId, summary, manifest, onReserveDir, progress)
    }

    override val updater: PackUpdater = updates

    override val reattacher: PackReattacher = updates

    override val repairer: PackRepairer = PackRepairer { instance, progress ->
        val report = updates.verifyAndRepair(instance, progress)
        PackRepair(report.checked, report.repaired.size, report.failed.keys.toList())
    }

    override suspend fun art(packId: String): PackArt = client.fetchSummary(packId).let { PackArt(it.iconUrl, it.bannerUrl) }
}
