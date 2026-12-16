package dev.hivens.pixel.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import kotlin.concurrent.thread

private val title = PixelFace("press_start_2p.ttf")
private val body = PixelFace("monocraft.ttf")

@Composable
actual fun titleFace(): FontFamily = title.family()

@Composable
actual fun bodyFace(): FontFamily = body.family()

/**
 * A bundled face, read on a thread of its own the first time it is asked for. The resources library's own Font waits
 * for a coroutine, and where the composition itself runs inside a coroutine the two wait for each other for good.
 */
private class PixelFace(private val file: String) {
    private var read: FontFamily? by mutableStateOf(null)

    private val reading by lazy { thread(isDaemon = true, name = "pixel-face") { read = FontFamily(Font(file, bytes())) } }

    fun family(): FontFamily = read ?: FontFamily.Default.also { reading }

    private fun bytes(): ByteArray {
        val path = "composeResources/dev.hivens.pixel.ui.generated.resources/font/$file"
        return checkNotNull(PixelFace::class.java.classLoader.getResourceAsStream(path)) { "$path is not in the module" }.use { it.readBytes() }
    }
}
