package dev.hivens.packs.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(PackStartup::class.java)

/**
 * What the packs need once a run: an update a hard crash interrupted is repaired, and then the auto-update pass runs,
 * which asks the settings itself whether it may.
 *
 * One coroutine, so the pass waits for the recovery. The mutation lock makes the two exclusive and says nothing about
 * which goes first, and when the pass got there first the recovery restored an older snapshot over the update that had
 * just landed.
 */
class PackStartup(
    private val recoverInterrupted: suspend () -> Unit,
    private val autoUpdatePacks: suspend () -> Unit,
) {
    /** Starts on [scope], which outlives any interface drawn and goes with the process. */
    fun start(scope: CoroutineScope) {
        scope.launch {
            val recovered = try {
                recoverInterrupted()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Interrupted-update recovery failed, so the auto-update pass is skipped this session", e)
                false
            }
            // Not over an instance recovery could not vouch for: an update applied on top of a half-rolled-back one is
            // a third state nobody can undo.
            if (recovered) autoUpdatePacks()
        }
    }
}
