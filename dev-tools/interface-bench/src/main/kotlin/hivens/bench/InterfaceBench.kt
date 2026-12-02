package hivens.bench

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import hivens.sky.BookSection
import hivens.sky.DialogueChoice
import hivens.sky.PackEntry
import hivens.sky.PackPlate
import hivens.sky.PixelBook
import hivens.sky.PixelDialogue
import hivens.sky.SkyNavigation
import hivens.sky.SkyPlace
import hivens.sky.Wordmark
import hivens.village.VillageSource
import java.time.Duration
import java.time.LocalDateTime

/**
 * Opens the bench. `--at=2026-12-02T11:30` starts its clock at that moment instead of now, and lets it run on from
 * there, so day and night can both be looked at whatever the time. `--open=catalogue` starts with that place open.
 */
fun main(args: Array<String>) {
    val start = args.firstOrNull { it.startsWith("--at=") }?.removePrefix("--at=")?.let(LocalDateTime::parse)
    val open = args.firstOrNull { it.startsWith("--open=") }?.removePrefix("--open=") ?: "ничего"
    val began = LocalDateTime.now()
    val clock: () -> LocalDateTime = if (start == null) LocalDateTime::now else { { start.plus(Duration.between(began, LocalDateTime.now())) } }
    VillageSource.clock = clock
    application {
        Window(onCloseRequest = ::exitApplication, title = "Nexira interface bench", state = rememberWindowState(width = 1600.dp, height = 900.dp)) {
            Bench(clock, openAtStart = open)
        }
    }
}

/** The note to SmartyCraft's players on the first start, in the owner's words. */
private val START_NOTE = listOf(
    "Приветики! Раз ты у нас знаешь проект (но если вдруг нет, нажми там кнопочку), то вкратце расскажу, что да как!",
    "Это, так скажем, лаунчер от сообщества. Он неофициальный, но там по основе из-за тёрок с владельцем проекта. Учётная запись та же, а по безопасности можешь спросить свою иишку например. У нас нет особо продвинутых игроков, которые смогут независимо подтвердить безопасность. Ах, так вот, о самой игре!",
    "Сборки можно скачать отдельно, обновляются они по другому. Поэтому если тебе привычно постоянно последней версией, не забудь поставить галочку! Если же есть какие-то проблемы, или предпочтения в игре, ты можешь пожаловаться на форум, в Issue лаунчера, или напрямую на репозитории smrt.hivens.dev!",
    "А теперь, раз ты у нас впервые используешь лаунчер, я бы тебе посоветовал пройти обучение. Оно не душное, правда правда! Без него можно легко запутаться, и будет довольно неприятненько..",
)

private class Pack(val name: String, val line: String, val game: String, val tint: Color)

private val CATALOGUE = listOf(
    Pack("Create", "механизмы и заводы", "1.20.1 Forge", Color(0xFFC89A5A)),
    Pack("Industrial", "заводы и провода", "1.12.2 Forge", Color(0xFF8C8C78)),
    Pack("Galaxy", "космос и техника", "1.12.2 Forge", Color(0xFF7A6AB0)),
    Pack("Ad Astra", "ракеты и планеты", "1.20.1 Forge", Color(0xFF5A78B4)),
    Pack("Thaumic", "магия и алхимия", "1.12.2 Forge", Color(0xFFB466B4)),
    Pack("RPG", "магия и подземелья", "1.16.5 Forge", Color(0xFFA06A3C)),
    Pack("Nevermine", "измерения и боссы", "1.12.2 Forge", Color(0xFF6AAA5A)),
    Pack("Twilight", "сумеречный лес", "1.20.1 NeoForge", Color(0xFF3C8C64)),
    Pack("SkyBlock", "остров в пустоте", "1.12.2 Forge", Color(0xFF6AAAD2)),
    Pack("TerraFirma", "выживание всерьёз", "1.20.1 Forge", Color(0xFF8C7450)),
    Pack("Vanilla+", "игра как есть, чуть лучше", "1.21.1 Fabric", Color(0xFF7AB45A)),
    Pack("Pixelmon", "покемоны в кубах", "1.16.5 Forge", Color(0xFFD25A5A)),
    Pack("Hexxit", "руины и сокровища", "1.12.2 Forge", Color(0xFF9A8A5A)),
    Pack("Dawncraft", "тёмное фэнтези", "1.18.2 Forge", Color(0xFF5A4A7A)),
    Pack("Better MC", "всё и сразу", "1.20.1 Fabric", Color(0xFF5AA06A)),
    Pack("Stoneblock", "мир из камня", "1.18.2 Forge", Color(0xFF7A7A82)),
    Pack("Monifactory", "фабрика без конца", "1.20.1 Forge", Color(0xFFB4783C)),
)

private val SECTIONS = listOf(
    BookSection("Техника", 0, Color(0xFFC44840)),
    BookSection("Магия", 1, Color(0xFFECB048)),
    BookSection("Приключения", 2, Color(0xFF60AA78)),
)

private val PLACES = listOf(
    SkyPlace("packs", "Паки"), SkyPlace("catalogue", "Каталог"), SkyPlace("news", "Новости"),
    SkyPlace("profile", "Профиль"), SkyPlace("wardrobe", "Гардероб"), SkyPlace("settings", "Настройки"),
    SkyPlace("console", "Консоль"), SkyPlace("about", "О программе"),
)

/** The new interface over the village, with a line at the bottom saying what was last opened. */
@Composable
internal fun Bench(clock: () -> LocalDateTime, still: Boolean = false, openAtStart: String = "ничего") {
    val board = remember { LedgeBoard() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var pointer by remember { mutableStateOf<Offset?>(null) }
    var opened by remember { mutableStateOf(openAtStart) }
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
        val margin = with(LocalDensity.current) { (size.height / 40).toDp() }
        if (opened == "start") {
            // The first start: the scene alone, the name in the top right corner, and someone talking at the bottom.
            Wordmark(size.height, Modifier.align(Alignment.TopEnd).padding(margin))
            PixelDialogue(
                START_NOTE,
                listOf(DialogueChoice("Пройти обучение") { opened = "обучение" }, DialogueChoice("Потом") { opened = "ничего" }),
                heightPx = size.height,
                ledges = board,
            )
        } else {
            SkyNavigation(PLACES, onOpen = { opened = it }, ledges = board, still = still, clock = clock)
            Wordmark(size.height, Modifier.align(Alignment.TopStart).padding(margin))
            PackPlate("Demo Pack", "1.21.1 NeoForge", onPlay = { opened = "играть" }, heightPx = size.height, modifier = Modifier.align(Alignment.BottomEnd).padding(margin), ledges = board)
        }
        BasicText("открыто: $opened", style = TextStyle(color = Color(0x99FFFFFF), fontSize = 12.sp), modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
        if (opened == "catalogue" || opened == "packs") {
            // The scene dims behind the book, as a room does behind a lamp.
            Box(Modifier.fillMaxSize().background(Color(0x99080614)))
            PixelBook(
                title = if (opened == "packs") "Паки" else "Каталог",
                pageCount = (CATALOGUE.size + 3) / 4,
                sections = SECTIONS,
                heightPx = size.height,
                onClose = { opened = "ничего" },
                ledges = board,
            ) { page, scale ->
                Column(Modifier.padding(top = (scale * 3).dpOf(), start = (scale * 2).dpOf())) {
                    CATALOGUE.drop(page * 4).take(4).forEachIndexed { k, pack ->
                        PackEntry(
                            pack.name, pack.line, pack.game, pack.tint, page * 4 + k, scale,
                            onPick = { opened = "установить ${pack.name}" },
                            modifier = Modifier.padding(bottom = (scale * 7).dpOf()),
                        )
                    }
                }
            }
        }
        VillageSource.DrawOver(frame, Modifier.fillMaxSize())
    }
}

/** [this] screen pixels as a size Compose lays out with, the bench being drawn at a density of one. */
@Composable
private fun Int.dpOf() = with(LocalDensity.current) { this@dpOf.toDp() }

