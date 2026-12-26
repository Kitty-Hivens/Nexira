package dev.hivens.source.modrinth

import dev.hivens.core.api.dto.modrinth.ModrinthVersion
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackUpdater
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.launcher.mrpack.MrpackInstaller
import dev.hivens.launcher.mrpack.MrpackSource
import dev.hivens.packs.api.PackArt
import dev.hivens.packs.api.SourceInstaller
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.launcher.update.ArchiveBuild
import dev.hivens.launcher.update.ArchiveFeed
import dev.hivens.launcher.update.ArchiveFile
import dev.hivens.launcher.update.ArchivePackUpdater
import dev.hivens.packs.api.PackReattacher
import java.io.IOException
import java.nio.file.Path

/**
 * What Modrinth does to the packs it installs: a build's `.mrpack` installed through the
 * engine's archive installer, updates and reattach through the engine's archive updater
 * over [ModrinthArchiveFeed], and the project's icon and featured shot as its cover. No
 * repair: Modrinth publishes no per-file list of a build to measure a pack against.
 */
class ModrinthPackWork(
    private val client: ModrinthClient,
    private val mrpack: MrpackInstaller,
    archives: ArchivePackUpdater,
) : SourcePackWork {
    private val origin = PackOrigin(ModrinthPackSource.ID)

    override val installer: SourceInstaller = SourceInstaller { build, onReserveDir, progress ->
        val archive = build.download ?: throw IOException("Modrinth version ${build.key} carries no .mrpack download URL")
        val sha1 = archive.sha1 ?: throw IOException("Modrinth version ${build.key} publishes no digest for its .mrpack")
        mrpack.installFromUrl(
            url = archive.url,
            sha1 = sha1,
            size = archive.size ?: -1L,
            // Stamped so the update flow finds newer versions of this project later.
            source = MrpackSource(origin, build.packId, build.version, buildKey = build.key),
            title = build.title,
            iconUrl = build.iconUrl,
            bannerUrl = build.bannerUrl,
            onReserveDir = onReserveDir,
            progress = progress,
        )
    }

    override val updater: PackUpdater = archives

    override val reattacher: PackReattacher = archives

    override suspend fun art(packId: String): PackArt = client.resolveProject(packId).let { p ->
        PackArt(
            iconUrl = p.iconUrl,
            // Full-res (raw_url): the hero banner upscales a 350px `url` thumbnail.
            bannerUrl = (p.gallery.firstOrNull { it.featured } ?: p.gallery.firstOrNull())?.let { it.rawUrl ?: it.url },
        )
    }
}

/** Modrinth's builds of a pack as the archive updater reads them: its version list, its CDN and the project's title. */
class ModrinthArchiveFeed(private val client: ModrinthClient) : ArchiveFeed {
    override val sourceName: String = "Modrinth"

    override suspend fun builds(packId: String): List<ArchiveBuild> = client.listVersions(packId).map { it.toArchiveBuild() }

    override suspend fun download(url: String, target: Path, sha1: String) = client.downloadTo(url, target, sha1)

    override suspend fun title(packId: String): String = client.resolveProject(packId).title
}

/**
 * A modpack version's primary file is its `.mrpack`. A pack of bare Minecraft is listed there under the game or under the
 * format itself, neither of which is a loader.
 */
internal fun ModrinthVersion.toArchiveBuild(): ArchiveBuild = ArchiveBuild(
    id = id,
    packId = projectId,
    versionNumber = versionNumber,
    versionType = versionType,
    datePublished = datePublished,
    gameVersions = gameVersions,
    loaders = loaders.filterNot { it == RESOURCE_PACK_LOADER || it == MODPACK_LOADER },
    changelog = changelog,
    archive = (files.firstOrNull { it.primary } ?: files.firstOrNull())?.let { ArchiveFile(it.url, it.hashes.sha1) },
)
