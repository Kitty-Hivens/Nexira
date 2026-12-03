package dev.hivens.players

import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.ui.widgets.services.PlaybackKeys
import dev.hivens.ui.nx.NxText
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import dev.hivens.ui.theme.familyForText
import dev.hivens.ui.widgets.services.MusicPlayerService
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.OnFill

/**
 * The cover-led player: the album art carries the card, the words sit beside it,
 * and the transport is one row along the bottom.
 *
 * One of several player kinds rather than a replacement for the others. They all
 * read and drive one [MusicPlayerService], so two of them on one surface are two
 * views of one playback and not two players fighting over the audio device. The
 * contract rather than the engine behind it, so a widget follows whatever is
 * playing without knowing what it is.
 *
 * Everything but play and seek lives behind the overflow in the top-right
 * corner, which is the one part of this shape that is always free. A transport
 * row that also carried open-file, stop and a volume track left no room for the
 * thing the widget is for, which is the picture.
 */
@Serializable
data class CoverPlayerProps(
    @PropLabel("widget.home.new.player.cover.showAlbum") val showAlbum: Boolean = true,
)

@Widget(
    id = "home.new.player.cover",
    displayName = "widget.home.new.player.cover",
    propsClass = CoverPlayerProps::class,
    drawsOwnSurface = true,
)
@Composable
fun CoverPlayerWidget(instance: WidgetInstance) {
    val p = instance.rememberProps<CoverPlayerProps>()
    val player = rememberScopedSource(PlaybackKeys.Player).valueOrNull() ?: return
    val state by player.state.collectAsState()
    val volume by player.volume.collectAsState()
    val repeat by player.repeat.collectAsState()
    val queue by player.queue.collectAsState()
    val track by player.track.collectAsState()
    val scope = rememberCoroutineScope()

    val openTrack = rememberAudioFilesPicker(scope) { player.open(it) }

    CoverPlayerCard(
        state       = state,
        track       = track,
        volume      = volume,
        repeat      = repeat,
        queueSize   = queue.size,
        showAlbum   = p.showAlbum,
        onPick      = openTrack,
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
 * graph of services or a decode thread behind it -- the same split the older player card
 * and the activity pill use.
 */
@Composable
internal fun CoverPlayerCard(
    state: PlaybackState,
    track: TrackInfo?,
    volume: Float,
    repeat: RepeatMode,
    /** How many entries are queued, which is what decides whether skips are drawn. */
    queueSize: Int,
    showAlbum: Boolean,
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

    NxSurface(SurfaceKind.Card, modifier.fillMaxWidth()) {
      // The card is measured before it is composed, because a widget's width is
      // not the designer's choice: a free-canvas placement goes down to 48dp and
      // a cube-grid cell is the slot less its gutters over the column count. A
      // row of fixed measurements plus one weighted gap holds at the width it was
      // drawn at and breaks below it, which is issue #662 on the older card. So
      // the parts drop in order of how much they carry: the second timecode
      // first, then the first, then the art.
      // With nothing loaded the whole plane opens the picker. The cover square
      // was the only way in, and it is the first thing the ladder drops, so below
      // 240dp an empty player had no answer but the overflow.
      BoxWithConstraints(
          Modifier
              .fillMaxWidth()
              .openWhenEmpty(state is PlaybackState.Idle, s.text("audioPickTrack"), onPick),
      ) {
        // The ladder, with the skips IN it rather than beside it. Adding two more
        // controls to the row without moving these numbers is what clipped the
        // total timecode at 320dp: the parts still dropped in order, but each
        // threshold had been measured against a row that was two buttons narrower.
        //
        // The order of sacrifice, widest first: the second timecode, then the
        // first, then the art. The skips outrank both timecodes when a queue
        // exists, because the bar already carries the measure and nothing else
        // carries "go to the next track"; so their room is added to what the
        // timecodes ask for instead of taken out of it.
        val medium = maxWidth >= 240.dp
        val skips = queueSize > 1 && maxWidth >= 260.dp
        val skipRoom = if (skips) SKIP_ROOM else 0.dp
        // The elapsed outlives the total, which is the way round every other kind
        // has it and the way round the sentence above describes. It was inverted:
        // the LENGTH of the track survived and the position in it went first, so a
        // narrow card answered how long the track is and not where it had got to.
        val showElapsed = maxWidth >= 260.dp + skipRoom
        val showTotal = maxWidth >= 340.dp + skipRoom
        val coverSide = if (maxWidth >= 300.dp) 104.dp else 72.dp
        Box(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(if (medium) 14.dp else 10.dp)) {
                if (medium) {
                    CoverArt(track, onPick, coverSide)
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
                        style      = NxType.bodyMedium,
                        color      = NxInk.quiet,
                        maxLines   = 1,
                        overflow   = TextOverflow.Ellipsis,
                        fontFamily = familyForText(artist),
                    )
                    val album = track?.album
                    if (showAlbum && album != null) {
                        NxText(
                            text       = album,
                            style      = NxType.bodySmall,
                            color      = NxInk.quiet,
                            maxLines   = 1,
                            overflow   = TextOverflow.Ellipsis,
                            fontFamily = familyForText(album),
                        )
                    }

                    // A fixed gap, not a weighted one: weight inside a Column
                    // needs a bounded height, and nothing above pins this card's,
                    // so the spacer took the whole window on the first render.
                    // The card's height is the taller of the art and the words.
                    Spacer(Modifier.height(12.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier          = Modifier.fillMaxWidth(),
                    ) {
                        // Nothing to skip to means neither is drawn: a control that
                        // is permanently inert teaches the reader to stop trusting
                        // the row it sits in.
                        if (skips) {
                            SkipKey(NxIcon.SkipPrevious, s.text("audioSkipPrevious"), loaded, onSkipPrev)
                            Spacer(Modifier.width(2.dp))
                        }
                        TransportKey(
                            playing = state is PlaybackState.Playing,
                            enabled = loaded,
                            onClick = onPlayPause,
                        )
                        if (skips) {
                            Spacer(Modifier.width(2.dp))
                            SkipKey(NxIcon.SkipNext, s.text("audioSkipNext"), loaded, onSkipNext)
                        }
                        // The label decides as well as the ladder: Timecode draws
                        // nothing for an empty string, so gating on the width alone
                        // left a gap of pure spacer on an idle card wide enough to
                        // have asked for a clock.
                        val elapsed = elapsedLabel(state)
                        if (showElapsed && elapsed.isNotEmpty()) {
                            Spacer(Modifier.width(12.dp))
                            Timecode(elapsed)
                        }
                        Spacer(Modifier.width(8.dp))
                        PlaybackScrubber(
                            fraction       = progressFraction(state),
                            enabled        = loaded && duration > 0L,
                            onSeekFraction = { onSeek((it * duration).toLong()) },
                            modifier       = Modifier.weight(1f),
                        )
                        val total = totalLabel(state)
                        if (showTotal && total.isNotEmpty()) {
                            Spacer(Modifier.width(8.dp))
                            Timecode(total)
                        }
                    }
                }
            }

        Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                NxIconButton(
                    icon               = NxIcon.MoreVert,
                    contentDescription = s.text("packCardMore"),
                    onClick            = { menuOpen = true },
                )
                // A panel and not a menu. What lives behind this button is a set of
                // settings read together -- how loud, what happens at the end of the
                // track -- and a menu is a list of verbs that closes on the first
                // click: the volume slider inside one had no width to be aimed at and
                // shut the menu the moment it was touched.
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
                            // The answer in words beside the glyph rather than under
                            // it: the panel has the width, and a ring the reader has
                            // to hover to identify is a ring they stop trusting.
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
 * A timecode never wraps. The older card left maxLines and softWrap unset, and
 * below 345dp the label broke into a column of one digit per line and doubled the
 * card's height, which is the visible half of #662.
 */
@Composable
private fun Timecode(text: String) {
    if (text.isEmpty()) return
    NxText(
        text     = text,
        style    = NxType.labelSmall,
        color    = NxInk.quiet,
        maxLines = 1,
        softWrap = false,
    )
}

/**
 * The art, and a click target when there is none: an empty player has to say how
 * to fill it, and the square is the largest thing on the card.
 */
@Composable
private fun CoverArt(track: TrackInfo?, onPick: () -> Unit, side: Dp) {
    val s = strings(PlayersModule.ID)
    val well = NxColor.wash(NxColor.lead(), 0.16f)
    OnFill(well) {
        Box(
            modifier = Modifier
                // A fixed square, not a proportional one: fillMaxHeight plus
                // aspectRatio in a Row whose height nothing pins takes every pixel
                // it can and turns the whole card into a square, which is how the
                // first render of this came out.
                .size(side)
                .clip(RoundedCornerShape(12.dp))
                .background(well)
                .clickable(onClick = onPick),
            contentAlignment = Alignment.Center,
        ) {
            val artwork = track?.artwork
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
                    modifier           = Modifier.size(side * 0.33f),
                )
            }
        }
    }
}

/**
 * What the pair of skips costs the row: two 30dp buttons and the gaps around them.
 * A measured constant rather than a guess, because the ladder above is arithmetic
 * over it and a wrong number here clips a timecode instead of dropping it.
 */
private val SKIP_ROOM = 68.dp

/**
 * A skip, drawn bare beside the filled play key.
 *
 * Unfilled and unplated on purpose: the play control is the card's single anchor,
 * and three filled discs in a row make the reader look for the difference between
 * them instead of at the one that matters.
 */
@Composable
private fun SkipKey(icon: IconKey, name: String, enabled: Boolean, onClick: () -> Unit) {
    NxIconButton(
        icon               = icon,
        contentDescription = name,
        onClick            = onClick,
        enabled            = enabled,
        iconSize           = 18.dp,
    )
}

/** The one filled control on the card, so the eye has a single anchor. */
@Composable
private fun TransportKey(playing: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val s = strings(PlayersModule.ID)
    val lead = NxColor.lead()
    val fill = if (enabled) lead else NxColor.wash(NxInk.quiet, 0.12f)
    OnFill(fill) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(fill)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Symbol(
                icon               = if (playing) NxIcon.Pause else NxIcon.PlayArrow,
                contentDescription = if (playing) s.text("audioPause") else s.text("audioPlay"),
                // The scheme's own answer for what reads on the lead colour, not white.
                // The dark theme's lead is a light purple, and white on it measures
                // 2.65 to 1, under even the large-graphic floor. A dark lead still
                // gets a light ink from the same request.
                tint               = if (enabled) NxColor.on(lead) else NxInk.off,
                fill               = 1f,
                weight             = 500,
                modifier           = Modifier.size(20.dp),
            )
        }
    }
}
