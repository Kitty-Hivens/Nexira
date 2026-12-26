package dev.hivens.pictures

import coil3.ComponentRegistry
import coil3.EventListener
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.network.CacheStrategy
import coil3.network.ConnectivityChecker
import coil3.network.DeDupeConcurrentRequestStrategy
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.NullRequestDataException
import coil3.request.Options
import coil3.size.Precision
import coil3.getExtra
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import okhttp3.Call
import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The most the picture cache keeps on disk before it evicts the least recently used. */
private const val DISK_CACHE_BYTES = 256L * 1024 * 1024

/** The decoded pictures nothing draws that are kept once no picture is asked for: the icons of the packs fit it many times over. */
private const val RESTING_BYTES = 24L * 1024 * 1024

/**
 * The loader every picture off the network goes through.
 *
 * A picture kept on disk is drawn at once, whatever its age and whether or not its server
 * answers, and one its server may have changed is asked about behind it ([rechecks]). The
 * new picture is drawn the next time it is asked for.
 *
 * A picture already decoded is drawn at a size near the one it was decoded for, rather than
 * read and decoded again. The size a request resolved to is kept on the entry and checked
 * against the next request for the same address, and the exact precision every drawn picture
 * asks with by default refused a mark decoded at a hundred points for a slot of ninety-six:
 * a project page opened with a hole where an icon that had been on screen a moment earlier
 * belonged. A request for a size LARGER than what is kept still reads the picture again, so
 * nothing is stretched out of a decode that is too small for it.
 *
 * [directory] is in the launcher's own data, not the default under the system temp dir:
 * that one is a tmpfs on many Linux machines, emptied on every boot, so every icon and
 * banner was downloaded again each day, and it is shared with any other program built on
 * the same library.
 *
 * Two requests for one address at the same time download it once, since a picture fetched
 * ahead of being drawn can be drawn before it lands.
 *
 * Decoded pictures are let go once none was asked for in [restAfter], see [RestingMemory].
 */
@OptIn(ExperimentalCoilApi::class)
fun pictureLoader(
    context: PlatformContext,
    directory: Path,
    calls: Call.Factory,
    rechecks: PictureRechecks,
    restAfter: Duration = 30.seconds,
    decoders: ComponentRegistry.Builder.() -> Unit = {},
): ImageLoader {
    val resting = RestingMemory(restAfter)
    val loader = ImageLoader.Builder(context)
        .precision(Precision.INEXACT)
        .diskCache {
            DiskCache.Builder()
                .directory(directory.toFile())
                .maxSizeBytes(DISK_CACHE_BYTES)
                .build()
        }
        .eventListener(PictureFailures())
        .components {
            add(resting)
            val oneDownload = DeDupeConcurrentRequestStrategy()
            add(
                OkHttpNetworkFetcherFactory(
                    callFactory               = { calls },
                    cacheStrategy             = { KeptFirst(rechecks) },
                    connectivityChecker       = ::ConnectivityChecker,
                    concurrentRequestStrategy = { oneDownload },
                ),
            )
            decoders()
        }
        .build()
    rechecks.loader = loader
    resting.memory = loader.memoryCache
    return loader
}

/**
 * Lets decoded pictures go, the least recently drawn first, once none was asked for in [after].
 *
 * The library keeps a quarter of the most the heap may grow to, a gigabyte and more on most machines, and what it keeps
 * lies outside the heap, so the covers of a catalogue left long ago were never let go. A picture still on screen is held
 * by what draws it and is found again through that.
 */
private class RestingMemory(after: Duration) : Interceptor {
    @Volatile
    var memory: MemoryCache? = null

    private val asked = MutableSharedFlow<Unit>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        // The loader is the process's, and so is this.
        CoroutineScope(Dispatchers.Default).launch {
            asked.collectLatest {
                delay(after)
                memory?.trimToSize(RESTING_BYTES)
            }
        }
    }

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val _ = asked.tryEmit(Unit)
        return chain.proceed()
    }
}

/**
 * What the log says about a picture that did not arrive.
 *
 * A mark drawn without its picture is reported as a missing icon, and the three things
 * behind it are a server that refused the fetch, bytes that would not decode, and a request
 * dropped because what asked for it left the screen. Only the first two are faults, they are
 * told apart by what stopped the fetch, and before this the log said nothing at all.
 */
private class PictureFailures : EventListener() {
    private val log = LoggerFactory.getLogger(PictureFailures::class.java)

    override fun onError(request: ImageRequest, result: ErrorResult) {
        // One placeholder, because the throwable is the last argument and the logger takes it as the
        // stack to print rather than as something to substitute. A second placeholder for it could
        // never be filled, and every one of these lines carried a literal pair of braces instead.
        //
        // A request with no address at all is a caller asking for a picture it does not have, which
        // is a different thing from a fetch that failed. It is said in words and without the stack,
        // since the stack of a deferred request names the loader's own plumbing and no caller.
        if (result.throwable is NullRequestDataException) {
            log.warn("A picture was asked for with no address, so nothing was fetched")
        } else {
            log.warn("A picture did not arrive: {}", request.data, result.throwable)
        }
    }

    override fun onCancel(request: ImageRequest) {
        log.debug("A picture was no longer wanted before it arrived: {}", request.data)
    }
}

/**
 * Draws what is kept and has [rechecks] ask about it when its own headers say it may have
 * changed. Art on the mirror keeps one address when the picture behind it changes, so
 * what is kept has to be asked about, and nobody should wait for the answer.
 *
 * An answer that says the picture is gone replaces it. One that says the server is in
 * trouble does not.
 */
@OptIn(ExperimentalCoilApi::class)
internal class KeptFirst(
    private val rechecks: PictureRechecks,
    private val headers: CacheStrategy = CacheControlCacheStrategy(),
) : CacheStrategy {

    override suspend fun read(cacheResponse: NetworkResponse, networkRequest: NetworkRequest, options: Options): CacheStrategy.ReadResult {
        val verdict = headers.read(cacheResponse, networkRequest, options)
        val fresh = verdict.response != null
        if (fresh || options.getExtra(Rechecking) || !cacheResponse.holdsPicture) return verdict
        rechecks.ask(networkRequest.url, options.context)
        return CacheStrategy.ReadResult(cacheResponse)
    }

    override suspend fun write(
        cacheResponse: NetworkResponse?,
        networkRequest: NetworkRequest,
        networkResponse: NetworkResponse,
        options: Options,
    ): CacheStrategy.WriteResult {
        if (cacheResponse != null && cacheResponse.holdsPicture && !networkResponse.holdsPicture && networkResponse.code !in GONE) {
            return CacheStrategy.WriteResult(cacheResponse.copy(body = null))
        }
        val result = headers.write(cacheResponse, networkRequest, networkResponse, options)
        if (options.getExtra(Rechecking) && networkResponse.code != NOT_MODIFIED) rechecks.changed(networkRequest.url)
        return result
    }

    /** A picture rechecked without a change is kept under the 304 that said so. */
    private val NetworkResponse.holdsPicture: Boolean get() = code in 200 until 300 || code == NOT_MODIFIED

    private companion object {
        const val NOT_MODIFIED = 304
        val GONE = setOf(404, 410)
    }
}
