package dev.hivens.launcher.runtime

import dev.hivens.transfer.Digest
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.Transfer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Path

/**
 * Gives a phone the LWJGL natives for the release a game carries, fetched once and kept.
 *
 * Each archive is held by the transfer engine to the digest pinned in the [catalog]: one already on disk with that
 * digest is not fetched again, and one that is there with another is replaced. The archives stay archives, since
 * unpacking them into an instance's natives folder is the environment preparer's business, the same as for the jars
 * Mojang names.
 *
 * [fetch] is the transfer engine's `fetch`, passed as a function so the installer can be tested without a network.
 */
class AndroidNativesInstaller(
    private val dir: Path,
    private val catalog: AndroidNativesCatalog,
    private val fetch: suspend (Transfer, (done: Long, total: Long) -> Unit) -> Unit,
) : HostNativeSource {
    private val log = LoggerFactory.getLogger(AndroidNativesInstaller::class.java)

    override suspend fun natives(lwjglVersion: String, onProgress: (String) -> Unit): List<Path> = withContext(Dispatchers.IO) {
        val release = catalog.forLwjgl(lwjglVersion)
        if (release == null) {
            log.warn("no natives are pinned for LWJGL {}, the ones this phone has are for {}", lwjglVersion, catalog.versions)
            return@withContext emptyList()
        }
        release.assets.map { asset ->
            // The digest is in the name because a natives folder is rebuilt when the names of its archives change, and
            // an archive like the host's keeps its own name from one build to the next.
            val dest = dir.resolve("lwjgl-${release.lwjglVersion}").resolve("${asset.sha256.take(DIGEST_IN_NAME)}-${asset.name}")
            onProgress("Fetching ${asset.name}...")
            fetch(Transfer(url = asset.url, dest = dest, expect = Digest(DigestAlgorithm.SHA256, asset.sha256))) { _, _ -> }
            dest
        }
    }

    private companion object {
        const val DIGEST_IN_NAME = 16
    }
}
