package dev.hivens.packs

import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.instance.PackInstanceService.DeleteOutcome
import dev.hivens.packs.api.PackArt
import dev.hivens.packs.api.InstallStatus
import dev.hivens.packs.api.InstallView
import dev.hivens.packs.api.OperationStatus
import dev.hivens.packs.api.PackSource
import dev.hivens.packs.api.PackView
import dev.hivens.packs.api.PlayedBy

// How the engine's records read as the plain data the packs API carries. One place,
// so a field a widget needs is added here and nowhere else.

/** The pack as a widget reads it, with the pictures [art] knows for it. */
fun PackInstance.toPackView(art: PackArt = PackArt(iconUrl, bannerUrl)): PackView = PackView(
    id = id,
    name = displayName,
    source = packRef.toSource(),
    forkedFrom = forkedFrom?.toSource(),
    packVersion = installedVersion,
    gameVersion = cachedManifest?.minecraftVersion?.takeIf { it.isNotBlank() },
    loader = cachedManifest?.loaderName?.takeIf { it.isNotBlank() },
    loaderVersion = cachedManifest?.loaderVersion?.takeIf { it.isNotBlank() },
    iconUrl = art.iconUrl,
    bannerUrl = art.bannerUrl,
    folder = instanceDirName,
    createdAtEpochSecond = createdAtEpoch,
    lastPlayedEpochSecond = lastPlayedEpochOrZero,
    playtimeSeconds = playtimeSeconds,
    followLatest = followLatest,
    playedBy = playedBy(),
)

/** Whose account the game of this pack is played by, or null while nothing has said what its build runs on. */
internal fun PackInstance.playedBy(): PlayedBy? =
    cachedManifest?.takeIf { it.minecraftVersion.isNotBlank() }?.let { PlayedBy(it.authRequirement?.provider) }

private fun PackReference.toSource(): PackSource = PackSource(origin.id, id, version)

/** One install as a widget reads it. */
fun InstallSnapshot.toView(): InstallView = InstallView(
    key = key,
    origin = origin.id,
    packId = packId,
    versionId = versionId,
    title = title,
    iconUrl = iconUrl,
    status = when (val p = phase) {
        is InstallPhase.Running -> InstallStatus.Running(p.current, p.total, p.filename)
        is InstallPhase.Succeeded -> InstallStatus.Succeeded(p.instanceId)
        is InstallPhase.Failed -> InstallStatus.Failed(p.message, p.refusedLoader, p.archive)
        InstallPhase.Cancelled -> InstallStatus.Cancelled
    },
)

/** How a delete ended, as the operation outcome says it. */
internal fun DeleteOutcome.toStatus(): OperationStatus = when (this) {
    DeleteOutcome.Deleted -> OperationStatus.Done()
    DeleteOutcome.GameRunning -> OperationStatus.GameRunning
    is DeleteOutcome.Busy -> OperationStatus.Refused(work)
    DeleteOutcome.Incomplete -> OperationStatus.Incomplete
}
