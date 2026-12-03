package dev.hivens.players

import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.ui.widgets.services.PlaybackKeys
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxCycleToggle
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxPanelGroup
import dev.hivens.ui.nx.NxPopoverPanel
import dev.hivens.ui.nx.NxSlider
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.familyForText
import dev.hivens.ui.widgets.services.MusicPlayerService
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.PropRange
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable

/**
 * The cover is the whole object.
 *
 * At rest there is nothing but the picture and the name across the foot of it,
 * the way a video thumbnail shows nothing but the frame. The transport is not
 * drawn until the pointer is over the tile, so a wall of these is a wall of
 * artwork rather than a wall of chrome, and the one being pointed at is the one
 * that turns into a player.
 *
 * The dim under the chrome is flat rather than a gradient, which is the opposite
 * of what the foot gets, and deliberately: the controls sit in the MIDDLE of the
 * square, where a bottom gradient leaves them on whatever the cover happens to be.
 * The foot carries the name and the measure, so a gradient is exactly right there,
 * and it is drawn whether the chrome is up and whether a caption is asked for,
 * because the measure sits on the picture in every one of those cases.
 *
 * The measure at the foot takes a press and a drag like every other one here. The
 * box around it reaches well above the three points it draws, since a line that
 * thin is a target nobody can hit.
 *
 * With no artwork the ground is generated from the palette rather than filled
 * with a note glyph on grey. The empty case of a shape whose whole subject is a
 * picture should be a colour, not a picture apologising for not being one.
 */
@Serializable
data class TilePlayerProps(
    /**
     * Whether the name is written across the foot at rest. Off leaves nothing but
     * the artwork until the pointer arrives, which is the tile at its purest and
     * a poor deal for a corpus where half the files have no cover to recognise.
     */
    @PropLabel("widget.home.new.player.tile.showCaption") val showCaption: Boolean = true,
    /** How wide the tile may be, in points. A ceiling, not a size. */
    @PropRange(min = 72.0, max = 480.0)
    @PropLabel("widget.home.new.player.tile.size") val size: Int = 196,
)

@Widget(
    id = "home.new.player.tile",
    minWidth = 72, minHeight = 72,
    prefWidth = 196, prefHeight = 196,
    maxWidth = 480, maxHeight = 480,
    displayName = "widget.home.new.player.tile",
    propsClass = TilePlayerProps::class,
    drawsOwnSurface = true,
)
@Composable
fun TilePlayerWidget(instance: WidgetInstance) {
    val p = instance.rememberProps<TilePlayerProps>()
    val player = rememberScopedSource(PlaybackKeys.Player).valueOrNull() ?: return
    val state by player.state.collectAsState()
    val volume by player.volume.collectAsState()
    val repeat by player.repeat.collectAsState()
    val queue by player.queue.collectAsState()
    val track by player.track.collectAsState()
    val scope = rememberCoroutineScope()

    val openTracks = rememberAudioFilesPicker(scope) { player.open(it) }

    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()

    TilePlayerCard(
        state       = state,
        track       = track,
        volume      = volume,
        repeat      = repeat,
        queueSize   = queue.size,
        showCaption = p.showCaption,
        maxSide     = p.size.coerceIn(72, 480).dp,
        chrome      = hovered,
        onPick      = openTracks,
        onPlayPause = { if (state is PlaybackState.Playing) player.pause() else player.play() },
        onStop      = { player.stop() },
        onVolume    = { player.setVolume(it) },
        onRepeat    = { player.setRepeat(it) },
        onSkipNext  = { player.skipToNext() },
        onSkipPrev  = { player.skipToPrevious() },
        onSeek      = { player.seek(it) },
        modifier    = Modifier.hoverable(hover),
    )
}

/**
 * The card over plain data, so it renders off-screen across palettes.
 *
 * [chrome] is a parameter rather than hover state read in here, for the reason
 * the concept sheet drew both: the difference between the two is the whole design
 * of this shape, and a state only a pointer can produce is a state no probe can
 * photograph.
 */
@Composable
internal fun TilePlayerCard(
    state: PlaybackState,
    track: TrackInfo?,
    volume: Float,
    repeat: RepeatMode,
    queueSize: Int,
    showCaption: Boolean,
    maxSide: Dp = 196.dp,
    chrome: Boolean,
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

    // Null while there is nothing to seek in, which is what leaves the line inert
    // rather than reporting a position in a track of unknown length. Built from
    // the duration rather than from the state, so it is remembered across a poll
    // instead of tearing down the gesture twice a second.
    val seekFraction: ((Float) -> Unit)? =
        if (loaded && duration > 0L) {
            { at -> onSeek((at * duration).toLong()) }
        } else {
            null
        }

    // Faded rather than switched. The chrome appearing on a frame boundary reads
    // as a flicker when the pointer crosses a wall of these, and the menu holds it
    // up so a click into the panel does not take it away on the way there.
    val reveal by animateFloatAsState(
        targetValue = if (chrome || menuOpen || idle) 1f else 0f,
        label = "tile-chrome",
    )

    BoxWithConstraints(
        modifier
            .playerObject(maxSide)
            .aspectRatio(1f)
            .clip(NxShapes.card)
            .openWhenEmpty(idle, s.text("audioPickTrack"), onPick),
    ) {
        val side = minOf(maxWidth, maxHeight)
        // One threshold, and it is about the words rather than the controls: a
        // tile small enough that a caption is two truncated characters is better
        // off as artwork alone, and the name is still a hover away.
        val caption = showCaption && side >= 132.dp
        val transport = side >= 96.dp

        Ground(track?.artwork)

        if (reveal > 0f && transport) {
            Box(
                Modifier.fillMaxSize().alpha(reveal).background(NxMedia.scrim.copy(alpha = 0.42f)),
            )
            Row(
                Modifier.align(Alignment.Center).alpha(reveal),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (queueSize > 1 && side >= 132.dp) {
                    NxIconButton(
                        icon               = NxIcon.SkipPrevious,
                        contentDescription = s.text("audioSkipPrevious"),
                        onClick            = onSkipPrev,
                        tint               = NxMedia.ink.copy(alpha = 0.85f),
                        enabled            = loaded,
                        iconSize           = 20.dp,
                        fill               = 1f,
                        weight             = 500,
                    )
                }
                NxIconButton(
                    icon               = if (state is PlaybackState.Playing) NxIcon.Pause else NxIcon.PlayArrow,
                    contentDescription = if (state is PlaybackState.Playing) s.text("audioPause") else s.text("audioPlay"),
                    onClick            = onPlayPause,
                    tint               = NxMedia.ink,
                    enabled            = loaded,
                    iconSize           = 30.dp,
                    fill               = 1f,
                    weight             = 500,
                )
                if (queueSize > 1 && side >= 132.dp) {
                    NxIconButton(
                        icon               = NxIcon.SkipNext,
                        contentDescription = s.text("audioSkipNext"),
                        onClick            = onSkipNext,
                        tint               = NxMedia.ink.copy(alpha = 0.85f),
                        enabled            = loaded,
                        iconSize           = 20.dp,
                        fill               = 1f,
                        weight             = 500,
                    )
                }
            }
        }

        // For the foot of the tile, and present whether the chrome is up or not,
        // because the title and the measure both sit on the picture either way. It
        // used to be drawn inside the caption's own branch, so a tile too small for
        // a caption, or one told not to draw one, put its measure straight onto the
        // artwork and lost it against half the covers there are.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.55f to Color.Transparent, 1f to NxMedia.scrim.copy(alpha = 0.72f)),
            ),
        )

        if (caption) {
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp).padding(bottom = 4.dp)) {
                val name = playerTitle(state, track, s)
                NxText(
                    text       = name,
                    style      = NxType.bodyMedium,
                    color      = NxMedia.ink,
                    fontWeight = FontWeight.SemiBold,
                    maxLines   = 2,
                    overflow   = TextOverflow.Ellipsis,
                    fontFamily = familyForText(name),
                )
                val under = track?.artist
                if (!under.isNullOrBlank()) {
                    NxText(
                        text       = under,
                        style      = NxType.labelSmall,
                        color      = NxMedia.quiet,
                        maxLines   = 1,
                        overflow   = TextOverflow.Ellipsis,
                        fontFamily = familyForText(under),
                    )
                }
            }
        }

        // Inset by the shape's own corner so neither end of the line is eaten by
        // the curve, which is what a full-bleed rule at the foot of a rounded tile
        // looks like it is.
        //
        // Taller than it draws, and that is the point: three points of line is a
        // target nobody can hit. The gutters go on the OUTSIDE of the gesture so
        // the span a press is measured against is exactly the span the line
        // occupies, and the line keeps its old distance from the foot by sitting
        // at the bottom of a box that reaches up to meet the pointer.
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .height((side * SEEK_REACH_SHARE).coerceIn(SEEK_REACH_MIN, SEEK_REACH_MAX))
                .seekAlong(vertical = false, onSeekFraction = seekFraction),
            contentAlignment = Alignment.BottomStart,
        ) {
            Box(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(3.dp).clip(CircleShape)
                        .background(NxMedia.ink.copy(alpha = 0.26f)),
                )
                Box(
                    Modifier
                        .fillMaxWidth(progressFraction(state).coerceIn(0f, 1f))
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(NxColor.lead()),
                )
            }
        }

        Box(Modifier.align(Alignment.TopEnd).alpha(reveal)) {
            NxIconButton(
                icon               = NxIcon.MoreVert,
                contentDescription = s.text("packCardMore"),
                onClick            = { menuOpen = true },
                tint               = NxMedia.ink.copy(alpha = 0.85f),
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

/**
 * How far up from the foot a press still counts as the measure, as a share of the
 * tile between a floor and a ceiling.
 *
 * The line itself is three points and stays where it is whatever this says. This
 * is the box around it, which is what a pointer actually has to land in, and it is
 * taken from the tile's own size like every other threshold here: a fixed reach
 * was a fifth of a large tile and nearly half of one placed at the smallest size
 * the props allow.
 */
private const val SEEK_REACH_SHARE = 0.16f

/** Enough to hold the line and the eleven points of clearance under it. */
private val SEEK_REACH_MIN = 13.dp

private val SEEK_REACH_MAX = 22.dp

/** The artwork, or a field generated from the palette where there is none. */
@Composable
private fun Ground(artwork: ImageBitmap?) {
    if (artwork != null) {
        Image(
            bitmap             = artwork,
            contentDescription = null,
            contentScale       = ContentScale.Crop,
            modifier           = Modifier.fillMaxSize(),
        )
    } else {
        val third = NxColor.category(2, 3)
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(
                    listOf(NxColor.wash(NxColor.lead(), 0.30f), NxColor.wash(third, 0.16f)),
                ),
            ),
        )
    }
}
