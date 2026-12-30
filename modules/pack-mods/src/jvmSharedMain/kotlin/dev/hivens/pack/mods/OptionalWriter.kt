package dev.hivens.pack.mods

import dev.hivens.actions.ActionRing
import dev.hivens.files.DirectoryLock
import dev.hivens.pack.content.OffPacks
import dev.hivens.pack.content.Switched
import dev.hivens.pack.mods.api.OptionalChoices
import dev.hivens.packs.api.BuildContents
import dev.hivens.packs.api.ContentToggle
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackWorks
import dev.hivens.packs.api.carried
import dev.hivens.packs.api.switches
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** [OptionalChoices] over the records and the files of the packs in [dataDir]. */
internal class OptionalWriter(
    private val packs: PackRepository,
    private val works: PackWorks,
    private val dataDir: Path,
    /** The app's scope, which outlives the screen a switch was pressed on. */
    private val scope: CoroutineScope,
) : OptionalChoices {
    private val log = LoggerFactory.getLogger(OptionalWriter::class.java)

    // The scope is multi-threaded, so without the count two writes could land in either order and the older choice be the
    // one left on disk.
    private val latest = ConcurrentHashMap<String, AtomicLong>()
    private val turns = ConcurrentHashMap<String, Mutex>()

    override fun choose(pack: PackInstance, contents: BuildContents, toggles: List<ContentToggle>): Deferred<Boolean> {
        val asked = latest.computeIfAbsent(pack.id) { AtomicLong() }.incrementAndGet()
        return scope.async {
            turns.computeIfAbsent(pack.id) { Mutex() }.withLock {
                if (latest[pack.id]?.get() != asked) return@withLock true
                try {
                    write(pack, contents, toggles)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.warn("The optional content of {} could not be switched", pack.displayName, e)
                    ActionRing.record("${pack.displayName}: the optional content could not be switched")
                    false
                }
            }
        }
    }

    /** Where the files could not be switched the record gets the choice it had back, and the failure is thrown. */
    private suspend fun write(pack: PackInstance, contents: BuildContents, toggles: List<ContentToggle>) {
        // The one field this owns, set on the record as it stands. The caller's was read when a screen was drawn, and an
        // update committed since moved the pin and both manifests: written back whole, it would undo the update.
        var before: List<ContentToggle>? = null
        val updated = packs.update(pack.id) {
            before = it.optionalContent
            it.copy(optionalContent = toggles)
        } ?: pack.copy(optionalContent = toggles)
        val folder = updated.folderIn(dataDir)
        val deferred = withContext(Dispatchers.IO) {
            DirectoryLock.withLock(folder) {
                try {
                    val _ = OffPacks.putBack(folder)
                    // An update that held the lock until now may have brought another build, whose files have other names.
                    val build = buildSince(pack)
                    Switched(folder).apply(if (build == null) contents.switches(toggles) else build.switches(build.carried(toggles)))
                } catch (e: Exception) {
                    before?.let { kept ->
                        val _ = runCatching { Switched(folder).apply(contents.switches(kept)) }
                        val _ = packs.update(pack.id) { it.copy(optionalContent = kept) }
                    }
                    throw e
                }
            }
        }
        if (deferred.isEmpty()) {
            ActionRing.record("Optional content updated: ${pack.displayName}")
        } else {
            // The choice is kept. A running game on Windows holds its jars, and the next launch switches the files.
            ActionRing.record("${pack.displayName}: ${deferred.size} content change(s) apply after the game restarts")
        }
    }

    /** What the build [seen] is on by now holds, or null where it is the one it was seen on. */
    private suspend fun buildSince(seen: PackInstance): BuildContents? {
        val now = packs.get(seen.id)?.takeIf { it.installedVersion != seen.installedVersion } ?: return null
        return works.work(now.packRef.origin)?.contents?.read(now.packRef.id, now.installedVersion)
    }
}
