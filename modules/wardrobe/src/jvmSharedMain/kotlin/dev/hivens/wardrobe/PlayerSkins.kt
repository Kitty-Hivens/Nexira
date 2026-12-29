package dev.hivens.wardrobe

import dev.hivens.clock.Clock
import dev.hivens.clock.SystemClock
import dev.hivens.files.AtomicFiles
import dev.hivens.http.HttpClientProvider
import dev.hivens.raster.api.Rasters
import dev.hivens.wardrobe.api.PlayerRef
import dev.hivens.wardrobe.api.PlayerSkinView
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.readBytes

/**
 * The skins of players, each kept as the file `raw_<key>.png` under [folder] and asked for again once it is
 * half an hour old.
 *
 * Where a texture is [textureOf] answers, which is whoever holds that account: the address the account's own service
 * would name may be one this machine cannot reach. A name becomes part of a file name and of nothing else, and only its
 * letters, digits, `_` and `-` do, so no name leads out of [folder].
 */
internal class PlayerSkins(
    private val http: HttpClientProvider,
    private val folder: Path,
    private val textureOf: suspend (player: PlayerRef, again: Boolean) -> String?,
    private val clock: Clock = SystemClock,
    private val rasters: Rasters? = Rasters.found,
) {
    private val log = LoggerFactory.getLogger(PlayerSkins::class.java)
    private val _views = MutableStateFlow<Map<String, PlayerSkinView>>(emptyMap())
    private val one = Mutex()

    val views: StateFlow<Map<String, PlayerSkinView>> = _views.asStateFlow()

    /**
     * Finds the skin of [player] and answers its PNG, or null where there is none. With [again] the kept one is not
     * taken. One too old to be taken as it is still stands in where the network cannot be reached.
     */
    suspend fun find(player: PlayerRef, again: Boolean = false): ByteArray? {
        _views.update { all -> all + (player.key to (all[player.key] ?: PlayerSkinView(PlayerSkinView.Status.Looking))) }
        val file = file(player)
        val png = one.withLock {
            if (again) Files.deleteIfExists(file)
            kept(file) ?: when (val answer = runCatching { textureOf(player, again) }.getOrNull()?.let { fetch(it) }) {
                is Fetched.Picture -> answer.png.also { fresh ->
                    runCatching { AtomicFiles.writeBytes(file, fresh) }.onFailure { log.warn("The skin of a player could not be kept", it) }
                }
                Fetched.Unreachable -> read(file)
                Fetched.None, null -> null
            }
        }
        val view = if (png == null || !file.exists()) PlayerSkinView(PlayerSkinView.Status.None)
        else PlayerSkinView(PlayerSkinView.Status.Found, file.toString(), file.getLastModifiedTime().toMillis())
        _views.update { it + (player.key to view) }
        return png
    }

    /** The picture at [url] as the file [name] of this folder, fetched once: for what never changes under its address. */
    suspend fun picture(url: String, name: String): Path? {
        val file = folder.resolve(name)
        if (read(file) != null) return file
        val png = (fetch(url) as? Fetched.Picture)?.png ?: return null
        return runCatching { AtomicFiles.writeBytes(file, png) }.map { file }.getOrNull()
    }

    /**
     * The picture at [url] as it is now, for what can change under its address: fetched every time, kept as the file
     * [name] of this folder, and that kept one answered where nobody could be reached. An address with nothing at it
     * drops what was kept, since that is what the service says is there.
     */
    suspend fun current(url: String, name: String): Fetched {
        val file = folder.resolve(name)
        return when (val answer = fetch(url)) {
            is Fetched.Picture -> answer.also { fresh ->
                runCatching { AtomicFiles.writeBytes(file, fresh.png) }.onFailure { log.warn("A picture could not be kept", it) }
            }
            Fetched.None -> answer.also { val _ = runCatching { Files.deleteIfExists(file) } }
            Fetched.Unreachable -> read(file)?.let(Fetched::Picture) ?: answer
        }
    }

    internal fun file(player: PlayerRef): Path = folder.resolve("raw_${player.key.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64)}.png")

    internal fun stale(file: Path): Boolean = clock.nowMillis() - file.getLastModifiedTime().toMillis() > KEPT_MS

    private fun kept(file: Path): ByteArray? = if (!file.exists() || stale(file)) null else read(file)

    private fun read(file: Path): ByteArray? = if (!file.exists()) null else runCatching { file.readBytes() }.getOrNull()?.takeIf(::isPicture)

    /** Whether [bytes] decode as a picture. With no codec in the assembly nothing does, and no skin is taken in. */
    private fun isPicture(bytes: ByteArray): Boolean = rasters?.decode(bytes) != null

    /** What came of fetching: a picture, a server that has none, or nobody who answered. */
    sealed interface Fetched {
        class Picture(val png: ByteArray) : Fetched
        data object None : Fetched
        data object Unreachable : Fetched
    }

    private suspend fun fetch(url: String): Fetched = try {
        val response = http.current.get(url) { header(HttpHeaders.UserAgent, "Mozilla/5.0") }
        when {
            response.status.isSuccess() -> response.bodyAsBytes().takeIf(::isPicture)?.let(Fetched::Picture) ?: Fetched.None
            response.status.value in 400..499 -> Fetched.None
            else -> Fetched.Unreachable
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.debug("A skin could not be fetched: {}", e.message)
        Fetched.Unreachable
    }

    private companion object {
        const val KEPT_MS = 30 * 60 * 1000L
    }
}
