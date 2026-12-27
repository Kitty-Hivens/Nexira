package dev.hivens.ui.nx

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.Previewed

/** What a press on something that carries a [NxPlayMark] comes to. */
enum class PlayMark {
    /** It starts. */
    Ready,

    /** What it starts is on its way, up or down. */
    Waiting,

    /** What it starts is up. */
    Running,

    /** Nothing now, since something else is in the way. */
    Off,
}

/**
 * The sign that a press anywhere on a tile starts it, in a corner of the tile. It takes no press itself, so the tile is one
 * thing to reach with the keyboard.
 *
 * It is there with no pointer over the tile too, since a finger has none, and quiet until [lit]: a page of them in the lead
 * colour would be all there is to see. [label] names what a press comes to, as a tooltip where that is
 * nothing and for a screen reader.
 */
@Composable
fun NxPlayMark(mark: PlayMark, lit: Boolean, label: String, modifier: Modifier = Modifier, size: Dp = 34.dp) {
    val ready = mark == PlayMark.Ready
    val fill by animateColorAsState(
        if (lit && ready) NxColor.lead() else NxMedia.scrim.copy(alpha = if (mark == PlayMark.Off) 0.4f else 0.62f),
        Motion.tap.of(),
        label = "playMarkFill",
    )
    val ink = if (lit && ready) NxColor.on(NxColor.lead()) else NxMedia.ink.copy(alpha = if (mark == PlayMark.Off) 0.5f else 1f)
    NxTooltip(label, modifier, enabled = !ready, behaviour = NxTooltipBehaviour.LabelCentred) {
        Box(Modifier.size(size).clip(NxShapes.control).background(fill), contentAlignment = Alignment.Center) {
            when (mark) {
                PlayMark.Ready, PlayMark.Off -> Symbol(NxIcon.PlayArrow, contentDescription = label, tint = ink, size = size * 0.7f, fill = 1f)
                PlayMark.Waiting -> NxSpinner(Modifier.size(size * 0.52f).described(label), color = ink, strokeWidth = 2.5.dp)
                PlayMark.Running -> Box(Modifier.size(size * 0.33f).clip(NxShapes.capsule).background(UP).described(label))
            }
        }
    }
}

/** The dark palette's success, whatever the theme: the plate under it is dark in either, and the light palette's sinks into it. */
private val UP = Color(0xFF6FCF7C)

private fun Modifier.described(label: String): Modifier = semantics { contentDescription = label }

@Preview
@Composable
private fun NxPlayMarkDarkPreview() = PlayMarks(dark = true)

@Preview
@Composable
private fun NxPlayMarkLightPreview() = PlayMarks(dark = false)

/** Each state as it stands, and the first one lit. */
@Composable
private fun PlayMarks(dark: Boolean) {
    Previewed(dark = dark) {
        Row(Modifier.background(NxColor.wash(NxInk.main, 0.08f)).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NxPlayMark(PlayMark.Ready, lit = true, label = "Play")
            PlayMark.entries.forEach { NxPlayMark(it, lit = false, label = it.name) }
        }
    }
}
