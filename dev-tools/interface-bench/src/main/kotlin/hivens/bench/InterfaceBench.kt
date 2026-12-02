package hivens.bench

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import hivens.background.api.BackgroundFrame
import hivens.background.api.LedgeBoard
import hivens.sky.PackPlate
import hivens.sky.SkyNavigation
import hivens.sky.SkyPlace
import hivens.sky.Wordmark
import hivens.village.VillageSource
import java.time.Duration
import java.time.LocalDateTime

/**
 * Opens the bench. `--at=2026-12-02T11:30` starts its clock at that moment instead of now, and lets it run on from
 * there, so day and night can both be looked at whatever the time.
 */
fun main(args: Array<String>) {
    val start = args.firstOrNull { it.startsWith("--at=") }?.removePrefix("--at=")?.let(LocalDateTime::parse)
    val began = LocalDateTime.now()
    val clock: () -> LocalDateTime = if (start == null) LocalDateTime::now else { { start.plus(Duration.between(began, LocalDateTime.now())) } }
    VillageSource.clock = clock
    application {
        Window(onCloseRequest = ::exitApplication, title = "Nexira interface bench", state = rememberWindowState(width = 1600.dp, height = 900.dp)) {
            Bench(clock)
        }
    }
}

private val PLACES = listOf(
    SkyPlace("packs", "Паки"), SkyPlace("catalogue", "Каталог"), SkyPlace("news", "Новости"),
    SkyPlace("profile", "Профиль"), SkyPlace("wardrobe", "Гардероб"), SkyPlace("settings", "Настройки"),
    SkyPlace("console", "Консоль"), SkyPlace("about", "О программе"),
)

/** The new interface over the village, with a line at the bottom saying what was last opened. */
@Composable
internal fun Bench(clock: () -> LocalDateTime, still: Boolean = false) {
    val board = remember { LedgeBoard() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var pointer by remember { mutableStateOf<Offset?>(null) }
    var opened by remember { mutableStateOf("ничего") }
    val frame = remember {
        BackgroundFrame(
            pointer = {
                val at = pointer
                if (at == null || size.width <= 0 || size.height <= 0) Offset(0.5f, 0.5f)
                else Offset((at.x / size.width).coerceIn(0f, 1f), (at.y / size.height).coerceIn(0f, 1f))
            },
            ledges = board::ledges,
            still = still,
        )
    }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            // Where the pointer is, seen on the way down before anything takes it, for the scene's parallax and wind.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) pointer = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()?.position
                }
            },
    ) {
        VillageSource.Draw(frame, Modifier.fillMaxSize())
        SkyNavigation(PLACES, onOpen = { opened = it }, ledges = board, still = still, clock = clock)
        val margin = with(LocalDensity.current) { (size.height / 40).toDp() }
        Wordmark(size.height, Modifier.align(Alignment.TopStart).padding(margin))
        PackPlate("Demo Pack", "1.21.1 NeoForge", onPlay = { opened = "играть" }, heightPx = size.height, modifier = Modifier.align(Alignment.BottomEnd).padding(margin), ledges = board)
        BasicText("открыто: $opened", style = TextStyle(color = Color(0x99FFFFFF), fontSize = 12.sp), modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
        VillageSource.DrawOver(frame, Modifier.fillMaxSize())
    }
}
