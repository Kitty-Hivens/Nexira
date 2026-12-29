package dev.hivens.settings.page

import dev.hivens.launch.api.JavaRuntime
import dev.hivens.launch.api.JavaRuntimes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/** One Java the launcher can keep for games, as its row shows it. */
internal data class JavaRow(
    val major: Int,
    /** What is on the disk, null where there is none. Says nothing until [looked]. */
    val here: JavaRuntime? = null,
    /** Whether the disk was looked at yet. */
    val looked: Boolean = false,
    /** How much of it has come, 0 to 100, while it is on its way. */
    val percent: Int? = null,
    val leaving: Boolean = false,
    /** The last press did nothing for it. */
    val failed: Boolean = false,
) {
    val busy: Boolean get() = percent != null || leaving
}

/**
 * The Javas as the settings show them. Lives in [scope], the application's, so a download goes on once the page is closed
 * and is found there when it is opened again.
 */
internal class JavaShelf(private val runtimes: JavaRuntimes, private val scope: CoroutineScope) {
    private val all = MutableStateFlow(runtimes.majors.map { JavaRow(it) })

    val rows: StateFlow<List<JavaRow>> = all.asStateFlow()

    /** Looks at the disk again, since a launch brings a Java by itself. */
    fun look() {
        scope.launch {
            try {
                read()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("The Javas kept for games could not be listed", e)
            }
        }
    }

    fun bring(major: Int) = work(major, { it.copy(percent = 0) }) {
        runtimes.install(major) { percent -> row(major) { it.copy(percent = percent) } }
    }

    fun remove(major: Int) = work(major, { it.copy(leaving = true) }) { runtimes.remove(major) }

    private fun work(major: Int, begun: (JavaRow) -> JavaRow, what: suspend () -> Unit) {
        // Taken in one step, so of two presses the second finds it busy.
        var taken = false
        row(major) { row ->
            taken = !row.busy
            if (taken) begun(row).copy(failed = false) else row
        }
        if (!taken) return
        scope.launch {
            var failed = false
            try {
                what()
                read()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("Java {} was neither brought nor taken away", major, e)
                failed = true
            } finally {
                // Read before the row stops being busy, or it would say for a moment what it said before the press.
                row(major) { it.copy(percent = null, leaving = false, failed = failed) }
            }
        }
    }

    private suspend fun read() {
        val here = runtimes.installed().associateBy { it.major }
        all.update { rows -> rows.map { it.copy(here = here[it.major], looked = true) } }
    }

    private fun row(major: Int, change: (JavaRow) -> JavaRow) = all.update { rows -> rows.map { if (it.major == major) change(it) else it } }

    private companion object {
        val log = LoggerFactory.getLogger(JavaShelf::class.java)!!
    }
}
