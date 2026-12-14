package dev.hivens.wardrobe.page.skins

import androidx.compose.ui.graphics.ImageBitmap
import dev.hivens.http.HttpClientProvider
import dev.hivens.files.AtomicFiles
import dev.hivens.clock.Clock
import dev.hivens.clock.SystemClock
import dev.hivens.launcher.platform.PlatformPaths
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.File
import dev.hivens.ui.nx.RasterImage
import dev.hivens.ui.nx.decodeRaster

/**
 * Skin manager with persistent disk cache. Serves the raw skin texture for the
 * 3D renderer ([dev.hivens.ui.skin3d.SkinView3D]); the old 2D front/back bake is
 * gone -- projection happens live at draw time, so only the original texture is
 * fetched + cached.
 *
 * Cache layout:
 *   <dataDir>/skin-cache/raw_<nick>.png   (original texture)
 *
 * Cache is invalidated on explicit call or after [CACHE_TTL_MS].
 *
 * One boundary transform on the nickname: safeCacheBase(), the filesystem sanitization used for
 * every disk cache filename, so a nickname carrying `..`, `/`, `\` or any reserved Windows
 * character cannot escape skinCacheDir or write outside it. Memory-cache keys remain the raw
 * nickname, being a JVM map with no filesystem behind it. The address is not built here at all
 * any more, so there is nothing to escape into one.
 */
class SkinManager(
    private val clientProvider: HttpClientProvider,
    private val paths: PlatformPaths,
    /**
     * Where a player's texture is, answered by whoever holds that account. It is asked for rather
     * than built here: the address the account's own service would name may be one this machine
     * cannot reach, and which address it is belongs to whoever knows that.
     */
    private val textureOf: suspend (String) -> String?,
    private val clock: Clock = SystemClock,
) {
    private val httpClient get() = clientProvider.current

    private companion object {
        private const val CACHE_TTL_MS   = 30 * 60 * 1000L // 30 minutes
        /** Hard cap on per-cache entries to bound GPU texture memory. */
        private const val SKIN_CACHE_MAX = 64
    }

    private val logger = LoggerFactory.getLogger("SkinManager")

    // In-memory LRU (small, just for the current session). Bounded --
    // each ImageBitmap holds GPU texture memory and an unbounded session
    // cache (server admins switching between dozens of alt accounts) led
    // to OOM crashes during long sessions. Cap at SKIN_CACHE_MAX entries
    // per cache; eldest gets evicted on overflow. Access-order (3rd ctor
    // arg = true) so freshly-viewed skins survive evictions.
    private val rawCache = lruCache()

    private fun lruCache(): MutableMap<String, ImageBitmap> =
        java.util.Collections.synchronizedMap(
            object : java.util.LinkedHashMap<String, ImageBitmap>(SKIN_CACHE_MAX, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
                    size > SKIN_CACHE_MAX
            },
        )

    // Disk cache directory -- lazy-initialized
    private val cacheDir: File by lazy {
        paths.skinCacheDir.toFile().also { it.mkdirs() }
    }

    // ── Public API ─────────────────────────────────────────────────────────

    fun invalidate(nickname: String) {
        rawCache.remove(nickname)
        File(cacheDir, "raw_${safeCacheBase(nickname)}.png").delete()
        logger.info("Cache invalidated for {}", nickname)
    }

    /**
     * The raw skin texture (64x64 modern, 64x32 legacy, or HD multiples) as a
     * Compose [ImageBitmap]. The 3D renderer ([dev.hivens.ui.skin3d.SkinView3D])
     * projects this live, so SkinManager no longer bakes a fixed 2D view.
     * Memory + disk cached (raw_<nick>.png) via [getOrDownloadRawSkin]; null
     * when the texture cannot be fetched.
     */
    suspend fun getRawSkin(nickname: String): ImageBitmap? = withContext(Dispatchers.IO) {
        rawCache[nickname]?.let { return@withContext it }
        val raw = getOrDownloadRawSkin(nickname) ?: return@withContext null
        val bitmap = raw.use { it.toImageBitmap() }
        rawCache[nickname] = bitmap
        bitmap
    }

    /**
     * The current skin's raw PNG bytes for [nickname] -- the exact cached texture
     * the 3D renderer draws, so callers (the wardrobe auto-importing the current
     * look) can persist it. Ensures the texture is fetched/cached, then returns the
     * cache file's bytes; null when it cannot be fetched.
     */
    suspend fun getRawSkinBytes(nickname: String): ByteArray? = withContext(Dispatchers.IO) {
        (getOrDownloadRawSkin(nickname) ?: return@withContext null).use { }
        val rawFile = File(cacheDir, "raw_${safeCacheBase(nickname)}.png")
        runCatching { rawFile.readBytes() }.getOrNull()
    }

    // ── Disk cache helpers ─────────────────────────────────────────────────

    internal fun isExpired(file: File): Boolean {
        return clock.nowMillis() - file.lastModified() > CACHE_TTL_MS
    }

    private suspend fun getOrDownloadRawSkin(nickname: String): RasterImage? {
        val rawFile = File(cacheDir, "raw_${safeCacheBase(nickname)}.png")

        // Try disk cache for raw texture
        if (rawFile.exists() && !isExpired(rawFile)) {
            val cached = runCatching { decodeRaster(rawFile.readBytes()) }.getOrNull()
            if (cached != null) return cached
            rawFile.delete()
        }

        // Download
        val url = textureOf(nickname) ?: return null
        val image = downloadTexture(url) ?: return null

        // Save raw to disk
        try {
            // Re-encode as PNG for caching
            image.encodePng()?.let { AtomicFiles.writeBytes(rawFile.toPath(), it) }
        } catch (e: Exception) {
            logger.warn("Failed to save raw skin to disk: {}", e.message)
        }

        return image
    }

    // ── Network ────────────────────────────────────────────────────────────

    private suspend fun downloadTexture(url: String): RasterImage? {
        return try {
            val response = httpClient.get(url) {
                header(HttpHeaders.UserAgent, "Mozilla/5.0")
            }
            if (!response.status.isSuccess()) return null
            val bytes = response.bodyAsBytes()
            decodeRaster(bytes)
        } catch (e: Exception) {
            logger.debug("Failed to download texture from {}: {}", url, e.message)
            null
        }
    }

    // ── URL encoding -- only for network requests, never for file paths ─────
    /**
     * Maps a nickname to a filesystem-safe base name for the disk cache.
     * Anything outside `[A-Za-z0-9_-]` becomes `_`; the result is capped
     * at 64 chars so we don't blow past PATH_MAX on adversarial input.
     *
     * Used for the `File(cacheDir, "raw_${...}.png")` cache file. Keeps
     * the cache directory closed under path-traversal: `..`, `/`, `\`,
     * NUL, and Windows reserved characters all collapse to `_` before
     * the path is composed, so an attacker who can dictate the nickname
     * cannot write to or read from a location outside skinCacheDir.
     *
     * Deterministic and idempotent so subsequent `invalidate()` and
     * cache lookups for the same nickname find the same file. Collisions
     * between two raw nicknames mapping to the same base are theoretical
     * (SC nicknames are ASCII-letters/digits/underscore in practice) and
     * would only manifest as one user briefly seeing the other's cached
     * skin until the TTL expires -- a strictly smaller blast radius than
     * the path-traversal risk it eliminates.
     */
    private fun safeCacheBase(nickname: String): String {
        val cleaned = nickname.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return if (cleaned.length > 64) cleaned.take(64) else cleaned
    }
}
