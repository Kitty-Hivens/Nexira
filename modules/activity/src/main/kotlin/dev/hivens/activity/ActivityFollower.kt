package dev.hivens.activity

import dev.hivens.activity.api.ActivityReport
import dev.hivens.activity.api.ActivitySource
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.ofKind
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * Reads the list of every [ActivitySource] in [taken] onto [board], for as long as [scope] runs. A module that leaves
 * takes its work off with it, and one loaded again is read again.
 */
internal class ActivityFollower(
    private val taken: StateFlow<List<TakenContribution<ModuleContribution>>>,
    private val board: ActivityBoard,
    private val scope: CoroutineScope,
    private val read: (SourceKey<List<ActivityReport>>) -> StateFlow<List<ActivityReport>>?,
) {
    private class Followed(val source: ActivitySource, val job: Job)

    /** Touched by the one collector [start] launches. */
    private val followed = HashMap<String, Followed>()

    fun start() {
        scope.launch {
            taken.collect { all ->
                val now = all.ofKind<ActivitySource>().associateBy({ "${it.moduleId}:${it.item.id}" }, { it.item })
                followed.entries.filter { (name, each) -> now[name] !== each.source }.forEach { (name, each) ->
                    each.job.cancelAndJoin()
                    followed.remove(name)
                    board.gone(name)
                }
                now.forEach { (name, source) ->
                    if (name !in followed) followed[name] = Followed(source, scope.launch { follow(name, source) })
                }
            }
        }
    }

    /**
     * A source that fails is not read again, since what would be read is what it just failed on. It is said in the log and
     * its work is taken off: left on, it would look like work that never ends.
     */
    private suspend fun follow(name: String, source: ActivitySource) {
        try {
            val list = read(source.key)
            if (list == null) {
                log.warn("The activities of {} are at '{}', which nothing answers", name, source.key.id)
                return
            }
            list.collect { board.take(name, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (e !is Exception && e !is LinkageError) throw e
            log.error("The activities of {} stopped and are not shown again this session", name, e)
            board.gone(name)
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(ActivityFollower::class.java)
    }
}
