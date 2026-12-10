package dev.hivens.bench

import dev.hivens.places.api.PlaceHints
import dev.hivens.places.api.PlaceGroups
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.hivens.audio.libsound.LibsoundOutput
import dev.hivens.background.api.BackgroundFrame
import dev.hivens.background.api.LedgeBoard
import dev.hivens.look.sound.api.Sound
import dev.hivens.look.sound.pixel.PixelSounds
import dev.hivens.sound.SoundMixer
import dev.hivens.sound.api.LocalSoundOut
import dev.hivens.sound.api.SoundOut
import dev.hivens.sound.audioLines
import dev.hivens.sky.SkyNavigation
import dev.hivens.sky.SkyPlace
import dev.hivens.sky.SkyWords
import dev.hivens.village.VillageSource
import dev.hivens.module.api.ModuleStrings
import java.time.Duration
import java.time.LocalDateTime
import dev.hivens.pixel.ui.BookSection
import dev.hivens.pixel.ui.DialogueChoice
import dev.hivens.pixel.ui.PackEntry
import dev.hivens.pixel.ui.PackPlate
import dev.hivens.pixel.ui.PixelBook
import dev.hivens.pixel.ui.PixelDialogue
import dev.hivens.pixel.ui.Wordmark

/**
 * Opens the bench. `--at=2026-12-02T11:30` starts its clock at that moment instead of now, and lets it run on from
 * there, so day and night can both be looked at whatever the time. `--open=catalogue` starts with that place open.
 * `--mute` keeps it silent.
 */
fun main(args: Array<String>) {
    val start = args.firstOrNull { it.startsWith("--at=") }?.removePrefix("--at=")?.let(LocalDateTime::parse)
    val open = args.firstOrNull { it.startsWith("--open=") }?.removePrefix("--open=") ?: NOTHING
    val began = LocalDateTime.now()
    val clock: () -> LocalDateTime = if (start == null) LocalDateTime::now else { { start.plus(Duration.between(began, LocalDateTime.now())) } }
    VillageSource.clock = clock
    val output = if ("--mute" in args) null else LibsoundOutput()
    val mixer = output?.let { SoundMixer(audioLines(it)) }
    application {
        Window(
            onCloseRequest = {
                mixer?.close()
                output?.close()
                exitApplication()
            },
            title = "Nexira interface bench",
            // Opened over the whole screen, as the interface is meant to be seen. Restored, it is a 16:9 window.
            state = rememberWindowState(placement = WindowPlacement.Maximized, width = 1600.dp, height = 900.dp),
        ) {
            // Quiet while the window is away, as the launcher will be.
            val focused = LocalWindowInfo.current.isWindowFocused
            LaunchedEffect(focused) { if (focused) mixer?.release(AWAY) else mixer?.quieten(AWAY, 0f) }
            Bench(clock, openAtStart = open, sound = mixer ?: SoundOut.Silent)
        }
    }
}

private const val AWAY = "away"

/** The bench's words and sample content, read from its resource, in Russian. */
private object Words {
    private val table: Map<String, String> =
        Words::class.java.getResourceAsStream("/bench/words.properties").use { ModuleStrings.read(checkNotNull(it) { "the bench's words" }) }

    operator fun get(key: String): String = table[key] ?: key

    /** The sky's own words as it ships them in Russian, a key standing for itself where one is missing. */
    private val sky: Map<String, String> = SkyWords.shipped().tables["ru"].orEmpty()

    fun sky(key: String): String = sky[key] ?: key
}

/** The first start's note to SmartyCraft's players, in the owner's words. */
private val START_NOTE = (1..4).map { Words["note.$it"] }

private class Pack(val name: String, val line: String, val game: String, val tint: Color)

private val CATALOGUE = listOf(
    Pack("Create", Words["pack.1"], "1.20.1 Forge", Color(0xFFC89A5A)),
    Pack("Industrial", Words["pack.2"], "1.12.2 Forge", Color(0xFF8C8C78)),
    Pack("Galaxy", Words["pack.3"], "1.12.2 Forge", Color(0xFF7A6AB0)),
    Pack("Ad Astra", Words["pack.4"], "1.20.1 Forge", Color(0xFF5A78B4)),
    Pack("Thaumic", Words["pack.5"], "1.12.2 Forge", Color(0xFFB466B4)),
    Pack("RPG", Words["pack.6"], "1.16.5 Forge", Color(0xFFA06A3C)),
    Pack("Nevermine", Words["pack.7"], "1.12.2 Forge", Color(0xFF6AAA5A)),
    Pack("Twilight", Words["pack.8"], "1.20.1 NeoForge", Color(0xFF3C8C64)),
    Pack("SkyBlock", Words["pack.9"], "1.12.2 Forge", Color(0xFF6AAAD2)),
    Pack("TerraFirma", Words["pack.10"], "1.20.1 Forge", Color(0xFF8C7450)),
    Pack("Vanilla+", Words["pack.11"], "1.21.1 Fabric", Color(0xFF7AB45A)),
    Pack("Pixelmon", Words["pack.12"], "1.16.5 Forge", Color(0xFFD25A5A)),
    Pack("Hexxit", Words["pack.13"], "1.12.2 Forge", Color(0xFF9A8A5A)),
    Pack("Dawncraft", Words["pack.14"], "1.18.2 Forge", Color(0xFF5A4A7A)),
    Pack("Better MC", Words["pack.15"], "1.20.1 Fabric", Color(0xFF5AA06A)),
    Pack("Stoneblock", Words["pack.16"], "1.18.2 Forge", Color(0xFF7A7A82)),
    Pack("Monifactory", Words["pack.17"], "1.20.1 Forge", Color(0xFFB4783C)),
)

private val SECTIONS = listOf(
    BookSection(Words["section.tech"], 0, Color(0xFFC44840)),
    BookSection(Words["section.magic"], 1, Color(0xFFECB048)),
    BookSection(Words["section.adventure"], 2, Color(0xFF60AA78)),
)

private val PLACES = listOf(
    Triple("packs", PlaceGroups.PLAY, PlaceHints.COTTAGES),
    Triple("catalogue", PlaceGroups.PLAY, PlaceHints.MARKET),
    Triple("news", PlaceGroups.NEWS, PlaceHints.NOTICEBOARD),
    Triple("profile", PlaceGroups.PLAYER, PlaceHints.FLAG_HOUSE),
    Triple("wardrobe", PlaceGroups.PLAYER, PlaceHints.MANNEQUIN),
    Triple("settings", PlaceGroups.LAUNCHER, PlaceHints.SMITHY),
    Triple("console", PlaceGroups.LAUNCHER, PlaceHints.TERMINAL),
    Triple("about", PlaceGroups.LAUNCHER, PlaceHints.LIGHTHOUSE),
).map { (id, group, hint) -> SkyPlace(id, Words["place.$id"], group, hint) }

/** What the bench has open: the start, a place, the Play button, a pack being installed, the guide, or nothing. */
internal const val NOTHING = "none"

/** The new interface over the village, with a line at the bottom saying what was last opened, heard through [sound] in the pixel look's sounds. */
@Composable
internal fun Bench(clock: () -> LocalDateTime, still: Boolean = false, openAtStart: String = NOTHING, sound: SoundOut = SoundOut.Silent) {
    CompositionLocalProvider(LocalSoundOut provides sound, Sound.local provides PixelSounds.answers) {
        BenchContent(clock, still, openAtStart)
    }
}

@Composable
private fun BenchContent(clock: () -> LocalDateTime, still: Boolean, openAtStart: String) {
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
                listOf(DialogueChoice(Words["choice.guide"]) { opened = "guide" }, DialogueChoice(Words["choice.later"]) { opened = NOTHING }),
                heightPx = size.height,
                ledges = board,
            )
        } else {
            SkyNavigation(PLACES, onOpen = { opened = it }, words = Words::sky, ledges = board, still = still, clock = clock)
            Wordmark(size.height, Modifier.align(Alignment.TopStart).padding(margin))
            PackPlate("Demo Pack", "1.21.1 NeoForge", Words.sky(SkyWords.PLAY), onPlay = { opened = "play" }, heightPx = size.height, modifier = Modifier.align(Alignment.BottomEnd).padding(margin), ledges = board)
        }
        val shown = when {
            opened.startsWith("install:") -> Words["status.install"] + opened.removePrefix("install:")
            opened in setOf(NOTHING, "play", "guide") -> Words["status.$opened"]
            else -> opened
        }
        BasicText(Words["status"] + shown, style = TextStyle(color = Color(0x99FFFFFF), fontSize = 12.sp), modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
        val book = opened == "catalogue" || opened == "packs"
        // The village's layer in front of the interface: falling snow and the snow on its ledges. An open book stands
        // nearer still, over it, so nothing falls across its pages, and what lies on the panels behind it is hidden.
        VillageSource.DrawOver(frame, Modifier.fillMaxSize())
        // The scene dims behind the book, falling snow and all, as a room does behind a lamp.
        if (book) Box(Modifier.fillMaxSize().background(Color(0x99080614)))
        if (book) {
            PixelBook(
                title = Words["place.$opened"],
                pageCount = (CATALOGUE.size + 3) / 4,
                sections = SECTIONS,
                heightPx = size.height,
                onClose = { opened = NOTHING },
                ledges = board,
            ) { page, scale ->
                Column(Modifier.padding(top = (scale * 3).dpOf(), start = (scale * 2).dpOf())) {
                    CATALOGUE.drop(page * 4).take(4).forEachIndexed { k, pack ->
                        PackEntry(
                            pack.name, pack.line, pack.game, pack.tint, page * 4 + k, scale,
                            pick = Words.sky(SkyWords.INSTALL),
                            onPick = { opened = "install:${pack.name}" },
                            modifier = Modifier.padding(bottom = (scale * 7).dpOf()),
                        )
                    }
                }
            }
        }
    }
}

/** [this] screen pixels as a size Compose lays out with, the bench being drawn at a density of one. */
@Composable
private fun Int.dpOf() = with(LocalDensity.current) { this@dpOf.toDp() }

