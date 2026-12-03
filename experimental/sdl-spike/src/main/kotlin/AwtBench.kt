import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

/** The current path: an AWT window, Skiko's GL layer, presented through XWayland. Thirty frames a second. */
fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "bench-awt", undecorated = true, state = rememberWindowState(width = W.dp, height = H.dp)) {
        var time by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            var last = -1L
            while (true) withFrameNanos { now ->
                if (last < 0) last = now
                if (now - last >= 30_000_000L) { time += (now - last) / 1e9f; last = now }
            }
        }
        BenchScene { time }
    }
}
