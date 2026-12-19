package dev.hivens.console.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import kotlin.concurrent.thread

@Composable
actual fun nexiraBrailleFamily(): FontFamily = BrailleFace.family()

/**
 * The face, read on a thread of its own the first time it is asked for. The resources library's own Font waits for a
 * coroutine, and where the composition itself runs inside a coroutine the two wait for each other for good.
 */
private object BrailleFace {
    private const val FILE = "dejavu_sans.ttf"

    private var read: FontFamily? by mutableStateOf(null)

    private val reading by lazy { thread(isDaemon = true, name = "braille-face") { read = FontFamily(Font(FILE, bytes())) } }

    fun family(): FontFamily = read ?: FontFamily.Monospace.also { reading }

    private fun bytes(): ByteArray {
        val path = "composeResources/dev.hivens.console.page.generated.resources/font/$FILE"
        return checkNotNull(BrailleFace::class.java.classLoader.getResourceAsStream(path)) { "$path is not in the module" }.use { it.readBytes() }
    }
}
