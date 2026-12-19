package dev.hivens.look.type.nx

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlin.concurrent.thread

// The files are read here and not through the resources library's own Font. That one waits for a coroutine, and
// where the composition itself runs inside a coroutine the two wait for each other for good.

private val sans by lazy {
    FontFamily(
        face("roboto_flex_regular.ttf", FontWeight.Normal),
        face("roboto_flex_medium.ttf", FontWeight.Medium),
        face("roboto_flex_semibold.ttf", FontWeight.SemiBold),
        face("roboto_flex_bold.ttf", FontWeight.Bold),
    )
}

private val mono by lazy {
    FontFamily(
        face("jetbrains_mono_regular.ttf", FontWeight.Normal),
        face("jetbrains_mono_medium.ttf", FontWeight.Medium),
        face("jetbrains_mono_semibold.ttf", FontWeight.SemiBold),
        face("jetbrains_mono_bold.ttf", FontWeight.Bold),
    )
}

@Composable
internal actual fun nexiraSansFamily(): FontFamily = sans

@Composable
internal actual fun nexiraMonoFamily(): FontFamily = mono

internal actual fun readFaces() {
    check(sans !== mono)
}

@Composable
internal actual fun nexiraCjkFamily(): FontFamily = CjkFace.family ?: sans.also { CjkFace.reading }

private object CjkFace {
    var family: FontFamily? by mutableStateOf(null)
        private set

    val reading: Thread by lazy { thread(isDaemon = true, name = "cjk-face") { family = FontFamily(face("noto_cjk_jp.ttf", FontWeight.Normal)) } }
}

private fun face(file: String, weight: FontWeight): Font {
    val path = "composeResources/dev.hivens.look.type.nx.generated.resources/font/$file"
    val bytes = checkNotNull(CjkFace::class.java.classLoader.getResourceAsStream(path)) { "$path is not in the module" }.use { it.readBytes() }
    return Font(file, bytes, weight)
}
