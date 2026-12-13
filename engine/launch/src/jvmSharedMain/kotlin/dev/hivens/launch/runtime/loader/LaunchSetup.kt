package dev.hivens.launch.runtime.loader

import dev.hivens.files.AtomicFiles
import dev.hivens.files.readUtf8
import dev.hivens.http.HttpClientProvider
import dev.hivens.launch.api.loader.InstallerRunner
import dev.hivens.launch.api.loader.LoaderFetch
import dev.hivens.launch.api.loader.LoaderKeep
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.transfer.SkipIfPresent
import dev.hivens.transfer.Transfer
import dev.hivens.transfer.TransferEngine
import dev.hivens.transfer.metadataTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * What the launch offers one loader, see [LoaderSetup]. Everything in it is the launcher's own: the channel the
 * launcher fetches on, the folder it keeps fetched sources in, the json it parses documents with, and the runner
 * that starts an installer where the host can start one. So a loader carries no network, no folder and no
 * process of its own, and two loaders cannot reach each other's.
 */
class LaunchLoaderSetup(
    override val fetch: LoaderFetch,
    override val keep: LoaderKeep,
    override val json: Json,
    override val installer: InstallerRunner?,
) : LoaderSetup

/**
 * What one loader is opened with, by the id its contribution carries.
 *
 * A seam the application answers rather than something the launch builds: what a loader is handed is the
 * launcher's own channel, its loader cache and its installer runner, and which channel that is, where the cache
 * sits and whether this device can start a process are the application's to say. The same reason [dev.hivens.launch.LaunchStates]
 * is a seam, and it is what lets a test open a loader on a folder and a mock engine.
 */
fun interface LoaderSetups {
    fun forLoader(contributionId: String): LoaderSetup
}

/**
 * [LoaderSetups] over the launcher's own: [clientProvider] is the direct channel, since a loader reads its own
 * upstream and not the server the launcher signs in to, [root] is the loader cache, and [installer] is null on a
 * device that cannot start a process.
 */
class LauncherLoaderSetups(
    private val clientProvider: HttpClientProvider,
    private val transfers: TransferEngine,
    private val json: Json,
    private val root: Path?,
    private val installer: InstallerRunner? = null,
) : LoaderSetups {

    private val fetch = ChannelLoaderFetch(clientProvider, transfers)

    override fun forLoader(contributionId: String): LoaderSetup =
        LaunchLoaderSetup(fetch, KeptLoaderSources(root, contributionId), json, installer)
}

/**
 * Reads a loader's upstream over the launcher's direct channel, with the timeout every other read of somebody's
 * metadata gets, and fetches a whole file through the transfer engine, which retries and resumes a cut one
 * instead of leaving it truncated where an installer would choke on it.
 */
class ChannelLoaderFetch(
    private val clientProvider: HttpClientProvider,
    private val transfers: TransferEngine,
) : LoaderFetch {

    override suspend fun textOrNull(url: String): String? =
        clientProvider.current.prepareGet(url) { metadataTimeout() }.execute { resp ->
            if (resp.status == HttpStatusCode.NotFound) return@execute null
            if (!resp.status.isSuccess()) throw IOException("GET $url -> HTTP ${resp.status}")
            resp.bodyAsText()
        }

    /**
     * The installer jars a loader fetches are pinned by nothing but HTTPS to the official maven, since the
     * version is chosen at runtime and there is no hash to hold one to. Staged through the engine all the same.
     */
    override suspend fun file(url: String, dest: Path) {
        transfers.fetch(Transfer(url = url, dest = dest, skip = SkipIfPresent.Never))
    }
}

/**
 * Where one loader's fetched sources are kept: under [loaderId], which is the id its contribution carries, in
 * the launcher's loader cache, a folder per named version. A null root keeps nothing, which is what a loader
 * stood up without a disk is handed.
 */
class KeptLoaderSources(private val root: Path?, private val loaderId: String) : LoaderKeep {

    private val log = LoggerFactory.getLogger(KeptLoaderSources::class.java)

    override fun dirFor(key: String): Path? {
        val dir = root?.resolve(loaderId)?.resolve(key.replace(UNSAFE, "_")) ?: return null
        moveOlder(key, dir)
        return dir
    }

    override fun fileFor(key: String, name: String): Path? = dirFor(key)?.resolve(name)

    override fun readText(file: Path?): String? {
        if (file == null || !Files.isRegularFile(file)) return null
        return runCatching { readUtf8(file) }.getOrNull()
    }

    override fun writeText(file: Path?, text: String) {
        file ?: return
        runCatching {
            Files.createDirectories(file.parent)
            AtomicFiles.writeString(file, text)
        }.onFailure { log.warn("loader cache: could not keep {}", file, it) }
    }

    override fun discard(file: Path?) {
        file ?: return
        val _ = runCatching { Files.deleteIfExists(file) }
    }

    /**
     * An installed tree the launcher kept beside the cache rather than under the loader's own name, which is
     * where every loader's folder is now. Moved rather than left behind: what is in it is a loader's official
     * installer run, minutes of work on a machine that already did it.
     */
    private fun moveOlder(key: String, dir: Path) {
        val older = root?.resolve("$loaderId-${key.replace(UNSAFE, "_")}") ?: return
        if (!Files.isDirectory(older) || Files.exists(dir)) return
        runCatching {
            Files.createDirectories(dir.parent)
            Files.move(older, dir, StandardCopyOption.ATOMIC_MOVE)
        }.onFailure { log.info("loader cache: {} stays where it is, and the loader installs again", older, it) }
    }

    private companion object {
        val UNSAFE = Regex("[^A-Za-z0-9._-]")
    }
}
