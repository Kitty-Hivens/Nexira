package dev.hivens.worlds

import dev.hivens.packs.api.PackLaunch
import dev.hivens.worlds.api.PackWorlds
import dev.hivens.worlds.api.Shelf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Path

/**
 * What each pack somebody asked about holds. A pack is read again when its game ends, which is when its worlds changed, and
 * leaves with the pack.
 */
internal class WorldsBook(
    /** The folder of every installed pack, by pack id. */
    private val folders: StateFlow<Map<String, Path>>,
    launches: Flow<Map<String, PackLaunch>>,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val held = MutableStateFlow<Map<String, PackWorlds>>(emptyMap())
    private val reading = HashMap<String, Job>()

    val packs: StateFlow<Map<String, PackWorlds>> = held.asStateFlow()

    init {
        scope.launch { folders.collect { installed -> held.update { packs -> packs.filterKeys(installed::containsKey) } } }
        scope.launch {
            var up = emptySet<String>()
            launches.collect { all ->
                val now = all.filterValues { it == PackLaunch.Running || it == PackLaunch.Stopping }.keys
                (up - now).filter(held.value::containsKey).forEach(::read)
                up = now
            }
        }
    }

    /** Reads the pack [id]. What was read before stays until the new answer, a failure excepted: that one is asked again from nothing. */
    fun read(id: String) {
        val folder = folders.value[id]
        if (folder == null) {
            log.debug("The worlds of {} were asked for, and it is not installed", id)
            return
        }
        held.update { packs -> packs + (id to packs[id].orUnread()) }
        synchronized(reading) {
            reading[id]?.cancel()
            reading[id] = scope.launch(io) {
                val now = PackWorlds(shelf(folder, WorldFolders::read), shelf(folder, ServerList::read))
                // Gone meanwhile, and not put back by the answer about it.
                held.update { packs -> if (id in packs) packs + (id to now) else packs }
            }
        }
    }

    private fun PackWorlds?.orUnread(): PackWorlds =
        if (this == null) PackWorlds() else PackWorlds(worlds.unlessFailed(), servers.unlessFailed())

    private fun <T> Shelf<T>.unlessFailed(): Shelf<T> = if (this == Shelf.Unreadable) Shelf.Unread else this

    private fun <T> shelf(folder: Path, read: (Path) -> List<T>): Shelf<T> = try {
        Shelf.Read(read(folder))
    } catch (e: IOException) {
        log.warn("{} could not be read", folder, e)
        Shelf.Unreadable
    }

    private companion object {
        val log = LoggerFactory.getLogger(WorldsBook::class.java)
    }
}
