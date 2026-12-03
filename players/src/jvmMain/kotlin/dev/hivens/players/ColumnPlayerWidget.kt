package dev.hivens.players

import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.ui.widgets.services.PlaybackKeys
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.ui.audio.PlaybackState
import dev.hivens.ui.audio.RepeatMode
import dev.hivens.ui.audio.TrackInfo
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxCycleToggle
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxPanelGroup
import dev.hivens.ui.nx.NxPopoverPanel
import dev.hivens.ui.nx.NxSlider
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.familyForText
import dev.hivens.ui.widgets.services.MusicPlayerService
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.PropRange
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable

/**
 * The column.
 *
 * Portrait, for the right rail, where every player the launcher had was landscape
 * and none of them fitted. A rail is tall and narrow, so a card built for a home
 * screen either squeezes its row of controls into nothing or spills out of the
 * rail entirely.
 *
 * The envelope runs down the side rather than across, which is the whole reason
 * this shape works in that space: the long axis is the one there is plenty of, so
 * the time goes on it and the width is left for the words. A track's outline read
 * top to bottom is no harder than left to right once nothing else competes for
 * the same direction.
 *
 * The strip takes a press and a drag, like every other measure here. The worry was
 * that a vertical gesture inside a rail is one the rail wants for scrolling, but a
 * rail scrolls on the wheel and a drag beginning on a child belongs to the child:
 * what the caution would have bought is a measure people can see and cannot move.
 * The transport under it is full sized either way, because a rail has the room.
 */
@Serializable
data class ColumnPlayerProps(
    /**
     * Whether the artwork sits above the strip. Off for a short rail, where the
     * cover is the first thing worth trading for the words and the envelope, both
     * of which every file has and a cover does not.
     */
    @PropLabel("widget.home.new.player.column.showCover") val showCover: Boolean = true,
    /**
     * How wide the column may be, in points. A rail is narrow by nature and
     * this kind is drawn for one, so a wide slot gets a column rather than a
     * card stretched into the shape of one.
     */
    @PropRange(min = 88.0, max = 320.0)
    @PropLabel("widget.home.new.player.column.size") val size: Int = 148,
)

@Widget(
    id = "home.new.player.column",
    // The height follows the width: the cover is square and the strip, the words
    // and the transport are fixed, so it comes to the width plus 156. The floor is
    // therefore the height at the NARROWEST width, which is the one number that is
    // never too high whatever the column is set to. Without it the handle stopped
    // at the editor's own 48 and a column pulled to 272 lost its transport, which
    // is the exact bug this declaration was added for.
    minWidth = 88, prefWidth = 148, maxWidth = 320,
    minHeight = 244, prefHeight = 304,
    displayName = "widget.home.new.player.column",
    propsClass = ColumnPlayerProps::class,
    drawsOwnSurface = true,
)
@Composable
fun ColumnPlayerWidget(instance: WidgetInstance) {
    val p = instance.rememberProps<ColumnPlayerProps>()
    val player = rememberScopedSource(PlaybackKeys.Player).valueOrNull() ?: return
    val state by player.state.collectAsState()
    val volume by player.volume.collectAsState()
    val repeat by player.repeat.collectAsState()
    val queue by player.queue.collectAsState()
    val track by player.track.collectAsState()
    val scope = rememberCoroutineScope()

    val openTracks = rememberAudioFilesPicker(scope) { player.open(it) }
    val waveform = rememberWaveform(state.file)

    ColumnPlayerCard(
        state       = state,
        track       = track,
        waveform    = waveform,
        volume      = volume,
        repeat      = repeat,
        queueSize   = queue.size,
        showCover   = p.showCover,
        maxSide     = p.size.coerceIn(88, 320).dp,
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

/** The card over plain data, so it renders off-screen across palettes. */
@Composable
internal fun ColumnPlayerCard(
    state: PlaybackState,
    track: TrackInfo?,
    waveform: Waveform?,
    volume: Float,
    repeat: RepeatMode,
    queueSize: Int,
    showCover: Boolean,
    maxSide: Dp = 148.dp,
    onPick: () -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onVolume: (Float) -> Unit,
    onRepeat: (RepeatMode) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onSeek: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val s = strings(PlayersModule.ID)
    val idle = state is PlaybackState.Idle
    val loaded = !idle && state !is PlaybackState.Error
    val duration = durationMsOf(state)
    var menuOpen by remember { mutableStateOf(false) }

    // Built from the duration rather than read out of the state inside the
    // gesture. The state is a new value on every poll, so a lambda closing over it
    // is a new lambda five times a second, and the pointer handler keyed on that
    // lambda was torn down and rebuilt just as often: a press landing in the gap
    // was lost outright and a drag never survived one. Every sibling kind already
    // did it this way.
    val seekFraction: ((Float) -> Unit)? =
        if (loaded && duration > 0L) {
            { at -> onSeek((at * duration).toLong()) }
        } else {
            null
        }

    NxSurface(
        kind     = SurfaceKind.Card,
        modifier = modifier.playerObject(maxSide),
        shape    = NxShapes.card,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // One threshold per element, none of them consulting another, which is
            // the rule the readout card paid for. Order of sacrifice, widest first:
            // the total, then the skips, then the strip narrows. The strip itself
            // never goes, because it is the measure, and neither does the title.
            val showTotal = maxWidth >= 140.dp
            val showSkips = queueSize > 1 && maxWidth >= 124.dp
            val stripWidth = if (maxWidth >= 120.dp) 22.dp else 14.dp
            Column(
                Modifier
                    .fillMaxWidth()
                    .openWhenEmpty(idle, s.text("audioPickTrack"), onPick)
                    .padding(12.dp),
            ) {
                if (showCover) {
                    Cover(track?.artwork)
                    Spacer(Modifier.height(10.dp))
                }
                Row(Modifier.fillMaxWidth().height(BODY_HEIGHT)) {
                    WaveformColumn(
                        waveform  = waveform,
                        fraction  = progressFraction(state),
                        played    = NxColor.lead(),
                        remaining = NxColor.wash(NxInk.quiet, 0.26f),
                        onSeekFraction = seekFraction,
                        modifier  = Modifier.width(stripWidth).fillMaxHeight(),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        val name = playerTitle(state, track, s)
                        NxText(
                            text       = name,
                            style      = NxType.bodyMedium,
                            color      = NxInk.main,
                            fontWeight = FontWeight.SemiBold,
                            maxLines   = 2,
                            overflow   = TextOverflow.Ellipsis,
                            fontFamily = familyForText(name),
                            // Room for the overflow, which floats over this corner.
                            modifier   = Modifier.padding(end = 22.dp),
                        )
                        val under = track?.artist ?: playerStatus(state, s)
                        NxText(
                            text       = under,
                            style      = NxType.labelSmall,
                            color      = NxInk.quiet,
                            maxLines   = 2,
                            overflow   = TextOverflow.Ellipsis,
                            fontFamily = familyForText(under),
                        )
                        Spacer(Modifier.weight(1f))
                        NxText(
                            text       = if (showTotal) {
                                "${elapsedLabel(state).ifEmpty { EMPTY_CLOCK }} / " +
                                    totalLabel(state).ifEmpty { EMPTY_CLOCK }
                            } else {
                                elapsedLabel(state).ifEmpty { EMPTY_CLOCK }
                            },
                            style      = NxType.labelSmall,
                            color      = NxInk.quiet,
                            fontFamily = NxType.mono,
                            maxLines   = 1,
                            softWrap   = false,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = if (showSkips) Arrangement.SpaceBetween else Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showSkips) {
                        NxIconButton(
                            icon               = NxIcon.SkipPrevious,
                            contentDescription = s.text("audioSkipPrevious"),
                            onClick            = onSkipPrev,
                            tint               = NxInk.quiet,
                            enabled            = loaded,
                            iconSize           = 18.dp,
                            fill               = 1f,
                            weight             = 500,
                        )
                    }
                    val disc = NxColor.wash(NxColor.lead(), PLAY_DISC_TINT)
                    OnFill(disc) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(disc),
                            contentAlignment = Alignment.Center,
                        ) {
                            NxIconButton(
                                icon               = if (state is PlaybackState.Playing) NxIcon.Pause else NxIcon.PlayArrow,
                                contentDescription = if (state is PlaybackState.Playing) s.text("audioPause") else s.text("audioPlay"),
                                onClick            = onPlayPause,
                                tint               = NxInk.main,
                                enabled            = loaded,
                                iconSize           = 20.dp,
                                fill               = 1f,
                                weight             = 500,
                            )
                        }
                    }
                    if (showSkips) {
                        NxIconButton(
                            icon               = NxIcon.SkipNext,
                            contentDescription = s.text("audioSkipNext"),
                            onClick            = onSkipNext,
                            tint               = NxInk.quiet,
                            enabled            = loaded,
                            iconSize           = 18.dp,
                            fill               = 1f,
                            weight             = 500,
                        )
                    }
                }
            }

            // Far enough in that the disc behind it clears the card's own corner.
            // At two points the circle was cut by the curve and read as a shape
            // that had not fitted rather than as a button.
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                // Over the artwork the glyph needs a ground of its own. Drawn in the
                // palette's own ink it took whatever the cover's top corner happened
                // to be, and on the light theme a dark corner swallowed it outright.
                // The disc is only there when there is a picture under it: on the
                // bare plane the palette's ink is exactly right and a black wash
                // would be an ornament.
                Box(
                    Modifier
                        .then(
                            if (showCover) {
                                Modifier.clip(CircleShape).background(NxMedia.scrim.copy(alpha = OVERFLOW_SCRIM))
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    NxIconButton(
                        icon               = NxIcon.MoreVert,
                        contentDescription = s.text("packCardMore"),
                        onClick            = { menuOpen = true },
                        tint               = if (showCover) NxMedia.ink else NxInk.main,
                    )
                }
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

/**
 * The artwork above the strip, square to the rail's own width.
 *
 * Square rather than the concept's fixed height: a rail is not one width, and a
 * band of a fixed height turns into a letterbox in a wide one and swallows the
 * card in a narrow one.
 */
@Composable
private fun Cover(artwork: ImageBitmap?) {
    val shape = NxShapes.control
    if (artwork != null) {
        Image(
            bitmap             = artwork,
            contentDescription = null,
            contentScale       = ContentScale.Crop,
            modifier           = Modifier.fillMaxWidth().aspectRatio(1f).clip(shape),
        )
    } else {
        val well = NxColor.wash(NxColor.lead(), 0.16f)
        OnFill(well) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(well),
                contentAlignment = Alignment.Center,
            ) {
                Symbol(NxIcon.MusicNote, null, tint = NxColor.lead(), fill = 1f, weight = 500, modifier = Modifier.size(32.dp))
            }
        }
    }
}

/**
 * How tall the strip and the words beside it are.
 *
 * Fixed, because the strip is the measure and a measure whose length depends on
 * how long the title happens to be is a measure that changes scale per track.
 */
private val BODY_HEIGHT = 96.dp

/** How much of the lead colour the play disc carries over the card. */
private const val PLAY_DISC_TINT = 0.3f

/** How far the disc behind the overflow darkens the cover under it. */
private const val OVERFLOW_SCRIM = 0.38f

/** What a clock reads with nothing loaded. */
private const val EMPTY_CLOCK = "--:--"
