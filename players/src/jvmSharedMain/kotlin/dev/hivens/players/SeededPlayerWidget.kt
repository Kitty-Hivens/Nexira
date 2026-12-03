package dev.hivens.players

import dev.hivens.themes.api.seedFromImage
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.ui.widgets.services.PlaybackKeys
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.ui.audio.PlaybackState
import dev.hivens.ui.audio.RepeatMode
import dev.hivens.ui.audio.TrackInfo
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxCycleToggle
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxPanelGroup
import dev.hivens.ui.nx.NxPopoverPanel
import dev.hivens.ui.nx.NxSlider
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.LocalPlane
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.familyForText
import dev.hivens.ui.widgets.services.MusicPlayerService
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.PropRange
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import dev.hivens.ui.theme.NxColor

/**
 * The cover rules the card, but never carries the text.
 *
 * An album's own lettering usually lives inside its artwork, so a caption laid
 * over the picture fights it. Here the picture keeps its own square and the CARD
 * borrows its colour instead, seeded through the same quantizer the wallpaper
 * palette uses: the widget takes on the record it is playing without any of the
 * record's own type being covered up.
 *
 * That borrowed colour is the whole of the shape, which is why the transport is
 * bare glyphs on it rather than a filled disc, and why there are no timecodes: the
 * bar under the words is the measure, and three numbers on a tinted plane are
 * three things competing with the tint. What the card leaves out lives behind the
 * overflow in the corner.
 *
 * A sibling of the cover player rather than a replacement for it. Both are led by
 * the artwork and they answer differently: that one plates its play control and
 * prints the time, this one dissolves into the record.
 */
@Serializable
data class SeededPlayerProps(
    @PropLabel("widget.home.new.player.seeded.showAlbum") val showAlbum: Boolean = true,
    /**
     * How much of the cover's colour the card takes. The concept's own value is
     * 0.24: enough that two records look like different widgets, little enough
     * that the text keeps its contrast on either palette.
     */
    @PropLabel("widget.home.new.player.seeded.tint") @PropRange(0.0, 0.6)
    val tint: Float = 0.24f,
)

@Widget(
    id = "home.new.player.seeded",
    displayName = "widget.home.new.player.seeded",
    propsClass = SeededPlayerProps::class,
    drawsOwnSurface = true,
)
@Composable
fun SeededPlayerWidget(instance: WidgetInstance) {
    val p = instance.rememberProps<SeededPlayerProps>()
    val player = rememberScopedSource(PlaybackKeys.Player).valueOrNull() ?: return
    val state by player.state.collectAsState()
    val volume by player.volume.collectAsState()
    val repeat by player.repeat.collectAsState()
    val queue by player.queue.collectAsState()
    val track by player.track.collectAsState()
    val scope = rememberCoroutineScope()

    val openTracks = rememberAudioFilesPicker(scope) { player.open(it) }

    SeededPlayerCard(
        state       = state,
        track       = track,
        volume      = volume,
        repeat      = repeat,
        queueSize   = queue.size,
        showAlbum   = p.showAlbum,
        tint        = p.tint,
        onPick      = openTracks,
        onPlayPause = { if (state is PlaybackState.Playing) player.pause() else player.play() },
        onStop      = { player.stop() },
        onVolume    = { player.setVolume(it) },
        onRepeat    = { player.setRepeat(it) },
        onSkipNext  = { player.skipToNext() },
        onSkipPrev  = { player.skipToPrevious() },
        onSeek      = { player.seek(it) },
    )
}

/**
 * The card over plain data, so it renders off-screen across palettes without a
 * graph of services or a decode thread behind it.
 */
@Composable
internal fun SeededPlayerCard(
    state: PlaybackState,
    track: TrackInfo?,
    volume: Float,
    repeat: RepeatMode,
    queueSize: Int,
    showAlbum: Boolean,
    tint: Float,
    onPick: () -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onVolume: (Float) -> Unit,
    onRepeat: (RepeatMode) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = strings(PlayersModule.ID)
    val loaded = state !is PlaybackState.Idle && state !is PlaybackState.Error
    val duration = durationMsOf(state)
    var menuOpen by remember { mutableStateOf(false) }

    val fill = rememberSeededFill(track?.artwork, tint)

    NxSurface(
        kind      = SurfaceKind.Card,
        modifier  = modifier.fillMaxWidth(),
        shape     = NxShapes.card,
        fillColor = fill,
    ) {
        // Measured before it is composed, for the same reason the cover player is:
        // a widget's width is the slot's call and not the designer's, and a row of
        // fixed measurements holds at the width it was drawn at and breaks below it.
        // With nothing loaded the whole plane opens the picker. The cover square
        // was the only way in, and the ladder drops it first, so a narrow empty
        // player answered nowhere but the overflow.
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .openWhenEmpty(state is PlaybackState.Idle, s.text("audioPickTrack"), onPick),
        ) {
            val art = maxWidth >= 240.dp
            val album = showAlbum && maxWidth >= 300.dp
            val skips = queueSize > 1 && maxWidth >= 260.dp
            Box(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // The concept's own height, and only while the art is in the
                        // row: without it there is nothing 88dp tall to make room
                        // for, and a fixed height would be an empty band.
                        .then(if (art) Modifier.height(112.dp) else Modifier)
                        .padding(if (art) 12.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (art) {
                        CoverSquare(track?.artwork, onPick)
                        Spacer(Modifier.width(14.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        val title = playerTitle(state, track, s)
                        NxText(
                            text       = title,
                            style      = NxType.titleMedium,
                            color      = NxInk.main,
                            fontWeight = FontWeight.SemiBold,
                            maxLines   = 1,
                            overflow   = TextOverflow.Ellipsis,
                            fontFamily = familyForText(title),
                            // Room for the overflow, which floats over this corner.
                            modifier   = Modifier.padding(end = 28.dp),
                        )
                        val artist = track?.artist ?: playerStatus(state, s)
                        NxText(
                            text       = artist,
                            style      = NxType.bodySmall,
                            color      = NxInk.quiet,
                            maxLines   = 1,
                            overflow   = TextOverflow.Ellipsis,
                            fontFamily = familyForText(artist),
                        )
                        track?.album?.takeIf { album }?.let { name ->
                            NxText(
                                text       = name,
                                style      = NxType.labelSmall,
                                color      = NxInk.quiet,
                                maxLines   = 1,
                                overflow   = TextOverflow.Ellipsis,
                                fontFamily = familyForText(name),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (skips) {
                                Glyph(NxIcon.SkipPrevious, s.text("audioSkipPrevious"), 18.dp, NxInk.quiet, loaded, onSkipPrev)
                            }
                            Glyph(
                                icon    = if (state is PlaybackState.Playing) NxIcon.Pause else NxIcon.PlayArrow,
                                name    = if (state is PlaybackState.Playing) s.text("audioPause") else s.text("audioPlay"),
                                size    = 22.dp,
                                tint    = NxInk.main,
                                enabled = loaded,
                                onClick = onPlayPause,
                            )
                            if (skips) {
                                Glyph(NxIcon.SkipNext, s.text("audioSkipNext"), 18.dp, NxInk.quiet, loaded, onSkipNext)
                            }
                            Spacer(Modifier.width(10.dp))
                            // At rest this is the concept's 3dp bar and nothing else.
                            // It thickens and grows a handle under the pointer, so the
                            // measure is seekable without the card being covered in
                            // controls while it is only being looked at.
                            PlaybackScrubber(
                                fraction       = progressFraction(state),
                                enabled        = loaded && duration > 0L,
                                onSeekFraction = { onSeek((it * duration).toLong()) },
                                modifier       = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                    NxIconButton(
                        icon               = NxIcon.MoreVert,
                        contentDescription = s.text("packCardMore"),
                        onClick            = { menuOpen = true },
                    )
                    NxPopoverPanel(
                        expanded         = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        title            = s.text("audioPlaybackOptions"),
                        footer           = {
                            NxButton(
                                label   = s.text("audioOpenFile"),
                                onClick = { menuOpen = false; onPick() },
                                style   = NxButtonStyle.Tertiary,
                                icon    = NxIcon.FolderOpen,
                                compact = true,
                            )
                            NxButton(
                                label   = s.text("audioStop"),
                                onClick = { menuOpen = false; onStop() },
                                style   = NxButtonStyle.Tertiary,
                                icon    = NxIcon.Stop,
                                enabled = loaded,
                                compact = true,
                            )
                        },
                    ) {
                        NxSlider(
                            label         = s.text("audioVolume"),
                            value         = volume,
                            range         = 0f..1f,
                            valueText     = "${(volume * 100).toInt()}%",
                            onValueChange = onVolume,
                            compact       = true,
                        )
                        NxPanelGroup(label = s.text("audioRepeat")) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NxCycleToggle(
                                    states  = repeatStates(s),
                                    index   = repeatIndex(repeat),
                                    onCycle = { onRepeat(REPEAT_ORDER[it]) },
                                )
                                Spacer(Modifier.width(10.dp))
                                NxText(
                                    text  = repeatAnswer(repeat, s),
                                    style = NxType.bodySmall,
                                    color = NxInk.main,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The card's body colour, borrowed from the cover.
 *
 * Off the composition thread, and only when the picture changes. The quantizer
 * reads EVERY pixel of the artwork into an int array before it starts scoring, so
 * an 800 square cover is a couple of megabytes and a Celebi pass: called from the
 * composable it is a dropped frame on every track change, which is precisely the
 * moment the widget is being looked at.
 *
 * Null artwork returns null, which leaves the card's own body to the library, so the
 * card is the library's surface until there is a record to take after.
 */
@Composable
private fun rememberSeededFill(artwork: ImageBitmap?, tint: Float): Color? {
    // The step a card takes over its holder, so the borrowed colour is mixed into the
    // body the card would have had rather than into the plane under it.
    val base = NxColor.depth((LocalPlane.current?.step ?: 0) + 1)
    val seed by produceState<Int?>(initialValue = null, artwork) {
        value = artwork?.let { withContext(Dispatchers.Default) { seedFromImage(it) } }
    }
    return seed?.let { lerp(base, Color(it), tint.coerceIn(0f, 1f)) }
}

/** The picture, and a way in when there is none: the square is the biggest target on the card. */
@Composable
private fun CoverSquare(artwork: ImageBitmap?, onPick: () -> Unit, side: Dp = 88.dp) {
    val s = strings(PlayersModule.ID)
    val well = NxColor.wash(NxColor.lead(), 0.18f)
    OnFill(well) {
        Box(
            modifier = Modifier
                .size(side)
                .clip(NxShapes.control)
                .background(well)
                .clickable(onClick = onPick),
            contentAlignment = Alignment.Center,
        ) {
            if (artwork != null) {
                Image(
                    bitmap             = artwork,
                    contentDescription = null,
                    contentScale       = ContentScale.Crop,
                    modifier           = Modifier.fillMaxSize(),
                )
            } else {
                Symbol(
                    icon               = NxIcon.MusicNote,
                    contentDescription = s.text("audioPickTrack"),
                    tint               = NxColor.lead(),
                    modifier           = Modifier.size(side * 0.34f),
                )
            }
        }
    }
}

/**
 * One transport glyph, unplated.
 *
 * [NxIconButton] draws nothing behind the glyph at rest and raises its round state
 * layer only under the pointer, which is exactly what this shape wants: bare on
 * the tinted body, and answering when touched. It also names itself on hover,
 * which a glyph with no label has to.
 */
@Composable
private fun Glyph(
    icon: IconKey,
    name: String,
    size: Dp,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    NxIconButton(
        icon               = icon,
        contentDescription = name,
        onClick            = onClick,
        tint               = tint,
        enabled            = enabled,
        iconSize           = size,
        fill               = 1f,
        weight             = 500,
    )
}
