package dev.hivens.mottie

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.hivens.launch.api.JavaRuntime
import dev.hivens.launch.api.JavaRuntimes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/** The Javas as the settings show them. Lives with the window, so a download goes on once the settings are closed. */
class Javas(private val runtimes: JavaRuntimes, private val scope: CoroutineScope) {
    val majors: List<Int> = runtimes.majors

    /** What is on the disk by its major, and nothing until it has been looked at. */
    var here by mutableStateOf<Map<Int, JavaRuntime>?>(null)
        private set

    /** How much of each has come, for those that are on their way. */
    val coming = mutableStateMapOf<Int, Int>()

    /** Those the last press did nothing for. */
    val failed = mutableStateMapOf<Int, Unit>()

    private val leaving = mutableStateMapOf<Int, Unit>()

    fun look() { scope.launch { read() } }
    fun isBusy(major: Int) = major in coming || major in leaving

    fun bring(major: Int) {
        if (isBusy(major)) return
        coming[major] = 0
        work(major, { coming.remove(major) }) { runtimes.install(major) { coming[major] = it } }
    }

    fun remove(major: Int) {
        if (isBusy(major)) return
        leaving[major] = Unit
        work(major, { leaving.remove(major) }) { runtimes.remove(major) }
    }

    private fun work(major: Int, done: () -> Unit, what: suspend () -> Unit) {
        failed.remove(major)
        scope.launch {
            try {
                what()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("Java {} was neither brought nor taken away", major, e)
                failed[major] = Unit
            }
            // Read before the row stops being busy, or it would say for a moment what it said before the press.
            read()
            done()
        }
    }

    private suspend fun read() { here = runtimes.installed().associateBy { it.major } }

    private companion object {
        val log = LoggerFactory.getLogger(Javas::class.java)!!
    }
}

/** Room on the disk, in the larger of two units a person would say it in. */
internal fun room(bytes: Long): String {
    val mb = bytes / (1024 * 1024)
    return if (mb < 1024) "$mb ${Words["mb"]}" else "${mb / 1024},${mb % 1024 * 10 / 1024} ${Words["gb"]}"
}
