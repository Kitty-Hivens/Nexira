package dev.hivens.packs.place

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import dev.hivens.background.api.BackgroundKeys
import dev.hivens.i18n.api.strings
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackLaunch
import dev.hivens.packs.api.PackView
import dev.hivens.pixel.ui.PackEntry
import dev.hivens.pixel.ui.PixelBook
import dev.hivens.pixel.ui.bodyFace
import dev.hivens.pixel.ui.px
import dev.hivens.places.api.PlacesKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.api.widgetLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetKind
import kotlin.math.roundToInt

/**
 * The packs place: the scene dims and a book opens over it with the packs of the library, four to a page, the most
 * recently played first. Each pack has its game and a link that plays it, or while its game runs, stops it, and says
 * what its launch is doing meanwhile. Escape or a press beside the book closes the place.
 */
@Widget(id = PacksPlaceModule.BOOK, displayName = "widget.packs.place.book", enter = "none", needs = ["packs.library", "places.open"])
@Composable
fun PacksBookWidget() {
    val packs = rememberScopedSource(PackKeys.Library).valueOrNull().orEmpty().sortedWith(RecentFirst)
    val launches = rememberScopedSource(PackKeys.Launches).valueOrNull().orEmpty()
    val launch = rememberScopedCommand(PackKeys.LaunchPack)
    val stop = rememberScopedCommand(PackKeys.StopPack)
    val open = rememberScopedCommand(PlacesKeys.Open)
    val board = rememberScopedSource(BackgroundKeys.Ledges).valueOrNull()
    val loaders = rememberScopedSource(LaunchKeys.Loaders).valueOrNull().orEmpty().associate { it.loader to strings(it.brought).text(it.label) }
    val words = WORDS.associateWith { widgetLabel(BOOK, it) }
    fun word(key: String) = words[key] ?: key
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = constraints.maxHeight
        // The scene dims behind the book, as a room does behind a lamp.
        Box(Modifier.fillMaxSize().background(DIM))
        PixelBook(
            title = word(PacksPlaceWords.LABEL),
            pageCount = ((packs.size + PER_PAGE - 1) / PER_PAGE).coerceAtLeast(1),
            sections = emptyList(),
            heightPx = height,
            onClose = { open?.invoke(null) },
            ledges = board,
        ) { page, scale ->
            val density = LocalDensity.current
            fun dp(art: Int): Dp = with(density) { (art * scale).toDp() }
            if (packs.isEmpty()) {
                if (page == 0) BasicText(
                    word(PacksPlaceWords.EMPTY),
                    style = TextStyle(fontFamily = bodyFace(), fontSize = density.px(3.5f * scale), color = INK_SOFT),
                    modifier = Modifier.padding(top = dp(6), start = dp(4)),
                )
                return@PixelBook
            }
            Column(Modifier.padding(top = dp(3), start = dp(2))) {
                packs.drop(page * PER_PAGE).take(PER_PAGE).forEachIndexed { k, pack ->
                    val state = launches[pack.id]
                    PackEntry(
                        pack.name, pack.packVersion.orEmpty(), gameOf(pack, loaders), tintOf(pack.id), page * PER_PAGE + k, scale,
                        pick = pickOf(state, ::word),
                        onPick = { if (state == PackLaunch.Running) stop?.invoke(pack.id) else if (state == null || state == PackLaunch.Failed) launch?.invoke(pack.id) },
                        modifier = Modifier.padding(bottom = dp(7)),
                    )
                }
            }
        }
    }
}

/** What a pack's link says for its launch [state]: play where nothing is in flight, stop while it runs, what is happening otherwise. */
internal fun pickOf(state: PackLaunch?, word: (String) -> String): String = when (state) {
    null -> word(PacksPlaceWords.PLAY)
    PackLaunch.Preparing -> word(PacksPlaceWords.PREPARING)
    is PackLaunch.Downloading -> word(PacksPlaceWords.DOWNLOADING) + (state.progress?.let { " ${(it * 100).roundToInt()}%" } ?: "")
    PackLaunch.Running -> word(PacksPlaceWords.STOP)
    PackLaunch.Stopping -> word(PacksPlaceWords.STOPPING)
    PackLaunch.Failed -> word(PacksPlaceWords.FAILED)
}

/**
 * The game a pack runs on: its Minecraft version and its loader by its name in [loaders], or by its id where nothing
 * brought it in. A pack with no loader has its version alone.
 */
internal fun gameOf(pack: PackView, loaders: Map<String, String>): String =
    listOfNotNull(pack.gameVersion, pack.loader?.lowercase()?.takeIf { it != VANILLA }?.let { loaders[it] ?: it }).joinToString(" ")

/** A colour of its own for a pack's little picture, the same for the same pack every time. */
internal fun tintOf(id: String): Color {
    val hue = (id.hashCode().toUInt() % 360u).toFloat()
    return Color.hsv(hue, 0.42f, 0.72f)
}

/** The most recently played first, then the newest. */
private val RecentFirst = compareByDescending<PackView> { it.lastPlayedEpochSecond }.thenByDescending { it.createdAtEpochSecond }

private const val VANILLA = "vanilla"
private const val PER_PAGE = 4
private val BOOK = WidgetKind(PacksPlaceModule.BOOK)
private val WORDS = listOf(
    PacksPlaceWords.LABEL, PacksPlaceWords.PLAY, PacksPlaceWords.STOP, PacksPlaceWords.PREPARING, PacksPlaceWords.DOWNLOADING,
    PacksPlaceWords.RUNNING, PacksPlaceWords.STOPPING, PacksPlaceWords.FAILED, PacksPlaceWords.EMPTY,
)
private val DIM = Color(0x99080614)
private val INK_SOFT = Color(0xFF684E40)
