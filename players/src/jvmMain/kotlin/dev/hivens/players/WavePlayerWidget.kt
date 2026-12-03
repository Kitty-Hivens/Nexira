package dev.hivens.players

import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.ui.widgets.services.PlaybackKeys
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.ui.audio.PlaybackState
import dev.hivens.ui.audio.RepeatMode
import dev.hivens.ui.audio.TrackInfo
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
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
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.familyForText
import dev.hivens.ui.widgets.services.MusicPlayerService
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable

/**
 * The sound is the picture.
 *
 * Every other kind that leads with an image has to answer for the files that
 * carry none, and the readout answers by refusing pictures altogether. This one
 * answers differently: it draws the one image every audio file can produce, its
 * own envelope. A track that has no cover still has a shape, and that shape is
 * more this track than a note glyph in a grey square will ever be.
 *
 * The envelope is the measure at the same time, which is why there is no bar
 * under it. The played bars are inked and the rest are not, so position is read
 * off the picture instead of off a second element repeating what the picture
 * already says, and dragging across it seeks.
 *
 * Measuring a track means decoding it, about a second in the background, once
 * per file. Until that lands the strip rests flat at its floor height rather
 * than collapsing, so the card is the same height throughout and a file that
 * cannot be measured degrades to a plain row instead of a hole.
 *
 * The concept sheet drew one large transport and nothing else, and the left of
 * this card keeps that exactly. Skipping arrives on the right of the times row,
 * where the sheet had room to spare, rather than beside the play control, so a
 * queue is reachable without the hero becoming a row of three.
 */
@Serializable
data class WavePlayerProps(
    /**
     * Whether the elapsed and the total sit under the envelope. Off is the purest
     * reading of the concept: the picture is the position, in figures nowhere.
     */
    @PropLabel("widget.home.new.player.wave.showTimes") val showTimes: Boolean = true,
)

@Widget(
    id = "home.new.player.wave",
    displayName = "widget.home.new.player.wave",
    propsClass = WavePlayerProps::class,
    drawsOwnSurface = true,
)
@Composable
fun WavePlayerWidget(instance: WidgetInstance) {
    val p = instance.rememberProps<WavePlayerProps>()
    val player = rememberScopedSource(PlaybackKeys.Player).valueOrNull() ?: return
    val state by player.state.collectAsState()
    val volume by player.volume.collectAsState()
    val repeat by player.repeat.collectAsState()
    val queue by player.queue.collectAsState()
    val track by player.track.collectAsState()
    val scope = rememberCoroutineScope()

    val openTracks = rememberAudioFilesPicker(scope) { player.open(it) }
    val waveform = rememberWaveform(state.file)

    WavePlayerCard(
        state       = state,
        track       = track,
        waveform    = waveform,
        volume      = volume,
        repeat      = repeat,
        queueSize   = queue.size,
        showTimes   = p.showTimes,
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
internal fun WavePlayerCard(
    state: PlaybackState,
    track: TrackInfo?,
    waveform: Waveform?,
    volume: Float,
    repeat: RepeatMode,
    queueSize: Int,
    showTimes: Boolean,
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
    val idle = state is PlaybackState.Idle
    val loaded = !idle && state !is PlaybackState.Error
    val duration = durationMsOf(state)
    var menuOpen by remember { mutableStateOf(false) }

    NxSurface(
        kind     = SurfaceKind.Card,
        modifier = modifier.fillMaxWidth(),
        shape    = NxShapes.card,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // One threshold per element, and they do not consult each other, which
            // is the rule the readout card learned the hard way: a threshold that
            // depends on another element makes something vanish at one width and
            // come back at a narrower one.
            //
            // Order of sacrifice, widest first: the times, then the skips. The
            // envelope never goes, because it IS the card, and neither does the
            // transport.
            val times = showTimes && maxWidth >= 260.dp
            val skips = queueSize > 1 && maxWidth >= 300.dp
            Box(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // With nothing loaded the plane opens the picker: there is no
                        // artwork here to click, and an empty player that answers
                        // nowhere is a dead end.
                        .openWhenEmpty(idle, s.text("audioPickTrack"), onPick)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val disc = NxColor.wash(NxColor.lead(), 0.3f)
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).background(disc),
                        contentAlignment = Alignment.Center,
                    ) {
                        OnFill(disc) {
                            NxIconButton(
                                icon               = if (state is PlaybackState.Playing) NxIcon.Pause else NxIcon.PlayArrow,
                                contentDescription = if (state is PlaybackState.Playing) s.text("audioPause") else s.text("audioPlay"),
                                onClick            = onPlayPause,
                                tint               = NxInk.main,
                                enabled            = loaded,
                                iconSize           = 22.dp,
                                fill               = 1f,
                                weight             = 500,
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        val name = playerTitle(state, track, s)
                        NxText(
                            text       = name,
                            style      = NxType.bodyLarge,
                            color      = NxInk.main,
                            fontWeight = FontWeight.SemiBold,
                            maxLines   = 1,
                            overflow   = TextOverflow.Ellipsis,
                            fontFamily = familyForText(name),
                            // Room for the overflow, which floats over this corner.
                            modifier   = Modifier.padding(end = 28.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        WaveformStrip(
                            waveform       = waveform,
                            fraction       = progressFraction(state),
                            played         = NxColor.lead(),
                            remaining      = NxColor.wash(NxInk.quiet, 0.28f),
                            onSeekFraction = if (loaded && duration > 0L) {
                                { onSeek((it * duration).toLong()) }
                            } else {
                                null
                            },
                            modifier       = Modifier.fillMaxWidth().height(34.dp),
                        )
                        if (times || skips) {
                            Spacer(Modifier.height(4.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (times) {
                                    NxText(
                                        text       = elapsedLabel(state).ifEmpty { EMPTY_CLOCK },
                                        style      = NxType.labelSmall,
                                        color      = NxInk.quiet,
                                        fontFamily = NxType.mono,
                                        maxLines   = 1,
                                        softWrap   = false,
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                if (skips) {
                                    NxIconButton(
                                        icon               = NxIcon.SkipPrevious,
                                        contentDescription = s.text("audioSkipPrevious"),
                                        onClick            = onSkipPrev,
                                        tint               = NxColor.wash(NxInk.main, 0.7f),
                                        enabled            = loaded,
                                        iconSize           = 16.dp,
                                        fill               = 1f,
                                        weight             = 500,
                                    )
                                    NxIconButton(
                                        icon               = NxIcon.SkipNext,
                                        contentDescription = s.text("audioSkipNext"),
                                        onClick            = onSkipNext,
                                        tint               = NxColor.wash(NxInk.main, 0.7f),
                                        enabled            = loaded,
                                        iconSize           = 16.dp,
                                        fill               = 1f,
                                        weight             = 500,
                                    )
                                    if (times) Spacer(Modifier.weight(1f))
                                }
                                if (times) {
                                    NxText(
                                        text       = totalLabel(state).ifEmpty { EMPTY_CLOCK },
                                        style      = NxType.labelSmall,
                                        color      = NxInk.quiet,
                                        fontFamily = NxType.mono,
                                        maxLines   = 1,
                                        softWrap   = false,
                                    )
                                }
                            }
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

/** What a clock reads with nothing loaded. Dashes rather than a position in a track that is not there. */
private const val EMPTY_CLOCK = "--:--"
