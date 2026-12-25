package dev.hivens.news

import dev.hivens.clock.Clock
import dev.hivens.clock.SystemClock
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.ofKind
import dev.hivens.news.api.NewsChannel
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsPage
import dev.hivens.news.api.NewsRequest
import dev.hivens.news.api.NewsSource
import dev.hivens.news.api.NewsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.util.Collections
import java.util.IdentityHashMap

/**
 * The channel of every [NewsSource] in [taken], in their order, with the pages loaded of each. A channel leaves with its
 * module and starts over when its module is loaded again.
 *
 * One load per channel at a time, whoever asks, so two widgets on one channel read it once and show the same entries.
 */
class NewsBoard(
    private val taken: StateFlow<List<TakenContribution<ModuleContribution>>>,
    private val scope: CoroutineScope,
    private val clock: Clock = SystemClock,
) {
    private class Held(val source: NewsSource, val feed: NewsFeed, var shown: NewsChannel) {
        /** The last page loaded, 0 for none. */
        var page = 0
        var readAt = 0L
        var loading: Job? = null
        var following: Job? = null

        fun leave() {
            loading?.cancel()
            following?.cancel()
        }
    }

    private val lock = Any()

    private var held = LinkedHashMap<String, Held>()

    /** Sources that could not be opened, which are not tried again until their module brings another instance. */
    private val broken: MutableSet<NewsSource> = Collections.newSetFromMap(IdentityHashMap())

    private val _channels = MutableStateFlow<List<NewsChannel>>(emptyList())

    val channels: StateFlow<List<NewsChannel>> = _channels.asStateFlow()

    init {
        take(taken.value)
        scope.launch { taken.collect(::take) }
    }

    fun ask(request: NewsRequest) {
        val kept = synchronized(lock) { held[request.channel] }
        if (kept == null) {
            log.debug("{} of a channel no module brings", request)
            return
        }
        // Outside the lock: the module keeps the address its own way, and the board hears of it like anybody else.
        if (request is NewsRequest.SetAddress) {
            val address = kept.feed.address
            if (address == null) log.warn("The channel '{}' takes no address", request.channel) else address.set(request.address.trim())
            return
        }
        synchronized(lock) {
            if (!kept.shown.configured) return
            when (request) {
                is NewsRequest.Open -> if (kept.loading == null && !kept.isRecent()) load(kept, 1)
                is NewsRequest.More -> if (kept.loading == null && kept.shown.hasMore) load(kept, kept.page + 1)
                is NewsRequest.Reload -> load(kept, 1)
                is NewsRequest.SetAddress -> Unit
            }
        }
    }

    // A fallback is never recent: the channel itself may be back.
    private fun Held.isRecent(): Boolean =
        page > 0 && shown.state == NewsState.Ready && !shown.fallback && clock.nowMillis() - readAt < source.recentFor.inWholeMilliseconds

    private fun take(all: List<TakenContribution<ModuleContribution>>): Unit = synchronized(lock) {
        val now = LinkedHashMap<String, TakenContribution<NewsSource>>()
        all.ofKind<NewsSource>().forEach { each ->
            val id = guarded("read the news channel of '${each.moduleId}'") { each.item.id } ?: return@forEach
            val first = now.putIfAbsent(id, each) ?: return@forEach
            log.warn("The modules '{}' and '{}' both bring the news channel '{}', the second is left out", first.moduleId, each.moduleId, id)
        }
        broken.retainAll { kept -> now.values.any { it.item === kept } }
        held.forEach { (id, kept) -> if (now[id]?.item !== kept.source) kept.leave() }
        val next = LinkedHashMap<String, Held>()
        val ranked = now.entries.sortedBy { (_, each) -> guarded("read the rank of the news channel of '${each.moduleId}'") { each.item.rank } ?: Int.MAX_VALUE }
        ranked.forEach { (id, each) ->
            val kept = held[id]?.takeIf { it.source === each.item } ?: open(id, each)
            if (kept != null) next[id] = kept
        }
        held = next
        publish()
    }

    private fun open(id: String, taken: TakenContribution<NewsSource>): Held? {
        val source = taken.item
        if (source in broken) return null
        val opened = guarded("open the news channel '$id' of '${taken.moduleId}'") {
            val feed = source.open(taken.services)
            Held(source, feed, NewsChannel(id, taken.moduleId, source.label, source.order, feed.address?.value?.value))
        }
        if (opened == null) broken += source
        opened?.feed?.address?.let { address -> opened.following = scope.launch { address.value.collect { moved(opened, it) } } }
        return opened
    }

    /** The channel reads [address] from now on, so nothing loaded before is of it. */
    private fun moved(kept: Held, address: String): Unit = synchronized(lock) {
        if (kept.shown.address == address) return
        kept.loading?.cancel()
        kept.loading = null
        kept.page = 0
        kept.shown = kept.shown.copy(address = address, items = emptyList(), state = NewsState.Unread, hasMore = false, fallback = false)
        publish()
    }

    private fun load(kept: Held, page: Int) {
        kept.loading?.cancel()
        kept.shown = kept.shown.copy(state = NewsState.Loading)
        publish()
        // Lazy, so the job is in place before the load can end and look for itself there.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val read = try {
                kept.feed.page(page)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (!e.isSourceFault) throw e
                log.warn("Page {} of the news channel '{}' could not be read", page, kept.shown.id, e)
                null
            }
            synchronized(lock) {
                if (kept.loading !== coroutineContext[Job]) return@launch
                kept.loading = null
                settle(kept, page, read)
                publish()
            }
        }
        kept.loading = job
        job.start()
    }

    private fun settle(kept: Held, page: Int, read: NewsPage?) {
        if (read == null) {
            kept.shown = kept.shown.copy(state = NewsState.Failed)
            return
        }
        val before = if (page == 1) emptyList() else kept.shown.items
        // An entry published while the archive is walked pushes every later page down by one, so its row comes twice.
        val items = (before + read.items).distinctBy { it.id }
        kept.page = page
        if (page == 1) kept.readAt = clock.nowMillis()
        kept.shown = kept.shown.copy(
            items = items,
            state = NewsState.Ready,
            // A page that brought nothing new ends the walk, or it would go on with nothing to show for it.
            hasMore = read.hasMore && items.size > before.size,
            fallback = read.fallback,
        )
    }

    private fun publish() {
        _channels.value = held.values.map { it.shown }
    }

    private inline fun <T> guarded(what: String, block: () -> T): T? = try {
        block()
    } catch (e: Throwable) {
        if (!e.isSourceFault) throw e
        log.error("Could not {}, and it is left out", what, e)
        null
    }

    private companion object {
        val log = LoggerFactory.getLogger(NewsBoard::class.java)

        /** What a module's own code can throw: an exception, or a class it cannot link, a jar built against another launcher say. */
        val Throwable.isSourceFault: Boolean get() = this !is CancellationException && (this is Exception || this is LinkageError)
    }
}
