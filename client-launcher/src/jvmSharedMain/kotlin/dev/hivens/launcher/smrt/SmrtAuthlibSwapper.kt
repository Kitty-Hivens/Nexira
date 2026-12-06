package dev.hivens.launcher.smrt

import dev.hivens.transfer.Digest
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.SkipIfPresent
import dev.hivens.transfer.Transfer
import dev.hivens.transfer.TransferEngine
import dev.hivens.transfer.of
import dev.hivens.core.data.FileData
import dev.hivens.core.data.FileManifest
import dev.hivens.core.data.flatten
import dev.hivens.launcher.network.ServerProtocolConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.Path

/**
 * Supplies the SmartyCraft-patched `authlib` jar for an SC-bound pack launch.
 *
 * A pack runtime is provisioned from official CDNs, so it ships the VANILLA
 * authlib, which sends the in-game join to `sessionserver.mojang.com` and is
 * rejected (403) for an SC session token. SC's own client ships a patched authlib
 * (same Maven artifact, different bytes) that redirects the join to SC's
 * `auth_joinserver.php`. That patched jar is part of the SC client file set the
 * server distributes, which the session's file manifest lists. We fetch it for the
 * bound serverId straight from that distribution and cache it per server, so
 * nothing of SC's is rehosted.
 *
 * The caller swaps the resolved classpath entry to the returned jar; the shared
 * `libraries` root is never touched (a patched jar there would hit every pack of
 * that MC version and be re-downloaded back to vanilla by the runtime
 * provisioner's size check).
 *
 * Every failure path returns null: no manifest, no matching entry, network error,
 * or md5 mismatch all mean "no patched authlib" -- the caller then blocks the
 * launch rather than spawning a guaranteed 403.
 */
class SmrtAuthlibSwapper(
    private val transfers: TransferEngine,
    private val config: ServerProtocolConfig,
    dataDirectory: Path,
) {
    private val log = LoggerFactory.getLogger(SmrtAuthlibSwapper::class.java)
    private val cacheRoot = dataDirectory.resolve("smrt-authlib")

    /**
     * Returns the local path to the SC-patched authlib for [serverId], downloading
     * + md5-verifying it from the SC client distribution on a cold cache, or null
     * when it cannot be located or verified. Idempotent: a warm cache costs one md5.
     *
     * The authlib is matched by ARTIFACT, not by an expected filename: SC freezes
     * its own authlib version per MC release, which can differ from the
     * vanilla-provisioned one (e.g. `authlib-1.5.21.jar` vs `authlib-1.5.25.jar`).
     * The patched jar is cached + returned under its own SC filename; the caller
     * points the classpath entry at it regardless of the vanilla entry's name.
     */
    suspend fun ensurePatchedAuthlib(
        serverId: String,
        fileManifest: FileManifest?,
    ): Path? = withContext(Dispatchers.IO) {
        val manifest = fileManifest ?: run {
            log.warn("authlib swap: no file manifest for '{}'; cannot source patched authlib", serverId)
            return@withContext null
        }
        val entry = findAuthlibEntry(manifest) ?: run {
            log.warn("authlib swap: no authlib jar under libraries in SC manifest for '{}'", serverId)
            return@withContext null
        }
        val (rawPath, data) = entry
        val fileName = rawPath.substringAfterLast('/')
        val dest = cacheRoot.resolve(sanitize(serverId)).resolve(fileName)

        if (verifies(dest, data.md5)) return@withContext dest

        return@withContext try {
            val url = "${config.clientFilesBase}/" +
                rawPath.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            log.info("authlib swap: downloading {} <- {}", fileName, url)
            // The SC channel drops mid-stream periodically and this jar is mandatory
            // -- a miss blocks the launch -- so the transfer is retried, resumed, and
            // verified before it is published. A permanent 4xx still ends it at once:
            // a renamed or absent artifact will not fix itself, and retrying only
            // spends backoff on the way to the same miss.
            transfers.fetch(
                Transfer(
                    url = url,
                    dest = dest,
                    // "any" is the SC manifest's own skip-the-check sentinel; there is
                    // nothing to verify against, so presence has to be the answer.
                    expect = data.md5.takeIf { it.isNotBlank() && it != MD5_ANY }
                        ?.let { Digest(DigestAlgorithm.MD5, it) },
                    size = data.size,
                    skip = if (data.md5 == MD5_ANY) SkipIfPresent.Presence else SkipIfPresent.ByDigest,
                )
            )
            dest
        } catch (e: CancellationException) {
            // An aborted launch must cancel cleanly, not surface as AuthlibUnavailable
            // (which would overwrite the abort's Idle state with an error).
            val _ = runCatching { Files.deleteIfExists(dest) }
            throw e
        } catch (e: Exception) {
            log.warn("authlib swap: download failed for {}", fileName, e)
            val _ = runCatching { Files.deleteIfExists(dest) }
            null
        }
    }

    /**
     * Finds the manifest entry for the authlib jar (basename `authlib-<ver>.jar`)
     * that sits under a `libraries`-rooted path (the SC client keeps authlib at
     * `libraries-<mc>/authlib-<ver>.jar`), returning its raw manifest path +
     * [FileData]. Restricting to a libraries path avoids matching an unrelated mod
     * that happens to share the prefix.
     */
    private fun findAuthlibEntry(manifest: FileManifest): Pair<String, FileData>? {
        return manifest.flatten().entries.firstOrNull { (path, _) ->
            val segments = path.split("/")
            val base = segments.lastOrNull() ?: return@firstOrNull false
            AUTHLIB_JAR.matches(base) && segments.any { it.startsWith("libraries") }
        }?.toPair()
    }

    /** True when [p] satisfies [expectedMd5], honouring the SC "any" skip-check sentinel. */
    private fun verifies(p: Path, expectedMd5: String): Boolean = when {
        expectedMd5 == MD5_ANY -> Files.isRegularFile(p) && Files.size(p) > 0
        expectedMd5.isBlank() -> false
        else -> md5Of(p)?.equals(expectedMd5, ignoreCase = true) == true
    }

    private fun md5Of(p: Path): String? {
        if (!Files.isRegularFile(p)) return null
        return runCatching { DigestAlgorithm.MD5.of(p) }.getOrNull()
    }

    private fun sanitize(id: String): String =
        id.map { if (it.isLetterOrDigit() || it == '.' || it == '-' || it == '_') it else '_' }.joinToString("")

    private companion object {
        private val AUTHLIB_JAR = Regex("^authlib-.*\\.jar$", RegexOption.IGNORE_CASE)

        /** The SC manifest's "do not check this one" hash sentinel. */
        private const val MD5_ANY = "any"
    }
}
