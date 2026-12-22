package dev.hivens.ui.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.Previewed

/** What a [NxGhost] stands for, which gives it its shape. */
enum class GhostShape(internal val height: Dp, internal val gap: Dp) {
    /** An entry with its picture to the edge. */
    Tile(96.dp, 12.dp),

    /** A search result: a picture, its text, and what is done with it at the end. */
    Card(132.dp, 10.dp),

    /** A row of a table or of a list of files. */
    Row(56.dp, 4.dp),

    /** A build's notes under its name. */
    Note(112.dp, 8.dp),

    /** A heading with a paragraph. */
    Text(136.dp, 12.dp),
}

/** What a [NxStandIn] says over its ghosts, and what can be done about it where [action] names it. */
class StandInWords(val icon: IconKey, val title: String, val text: String? = null, val action: String? = null, val onAction: () -> Unit = {})

/**
 * Stands where content would, in the shape of that content: [NxGhost]s down the pane, still, with [words] written on a
 * plate over the first of them. Without words it is content on its way, with them it is content that is not there.
 *
 * One drawing for the wait, the emptiness and the failure, so the pane keeps its shape between them. None of them takes
 * the lead or the error colour: the words say what happened, and a colour there would only outshout them.
 */
@Composable
fun NxStandIn(shape: GhostShape, modifier: Modifier = Modifier, words: StandInWords? = null, padding: PaddingValues = PaddingValues(16.dp)) {
    BoxWithConstraints(modifier) {
        val narrow = maxWidth < NARROW
        val room = maxHeight - padding.calculateTopPadding() - padding.calculateBottomPadding() - if (words != null) GhostShape.Tile.height else 0.dp
        // Whole ones only: a ghost cut by the edge of the pane reads as a list that goes on. A pane of no height of its own takes a few.
        val ghosts = if (maxHeight == Dp.Infinity) FEW else ((room + shape.gap) / (shape.height + shape.gap)).toInt().coerceIn(0, if (words != null) UNDER_WORDS else MOST)
        Column(Modifier.fillMaxWidth().padding(padding), verticalArrangement = Arrangement.spacedBy(shape.gap)) {
            if (words != null) NxCover(words, narrow = narrow)
            repeat(ghosts) { NxGhost(shape, strength = 1f - 0.85f * it / ghosts) }
        }
    }
}

/** The place of one thing that is not there. [strength] fades it, for a row or a column of them that runs out. */
@Composable
fun NxGhost(shape: GhostShape, modifier: Modifier = Modifier, strength: Float = 1f) {
    val plate = shape != GhostShape.Text && shape != GhostShape.Note
    Row(
        modifier
            .fillMaxWidth()
            .height(shape.height)
            .graphicsLayer { alpha = strength }
            .clip(if (shape == GhostShape.Row) NxShapes.control else NxShapes.card)
            .then(if (plate) Modifier.background(NxColor.wash(NxInk.main, 0.03f)) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (shape) {
            GhostShape.Tile -> {
                Box(Modifier.size(shape.height).background(NxColor.wash(NxInk.main, 0.06f)))
                Bars(0.62f to 12.dp, 0.44f to 8.dp, 0.3f to 8.dp)
            }
            GhostShape.Card -> {
                Box(Modifier.padding(start = 16.dp).size(shape.height - 32.dp).clip(NxShapes.mark).background(NxColor.wash(NxInk.main, 0.06f)))
                Bars(0.34f to 14.dp, 0.72f to 9.dp, 0.5f to 9.dp)
                Box(Modifier.padding(end = 16.dp).size(width = 96.dp, height = 28.dp).clip(NxShapes.control).background(NxColor.wash(NxInk.main, 0.05f)))
            }
            GhostShape.Row -> {
                Box(Modifier.padding(start = 12.dp).size(32.dp).clip(NxShapes.mark).background(NxColor.wash(NxInk.main, 0.06f)))
                Bars(0.36f to 10.dp, 0.2f to 7.dp)
                Box(Modifier.padding(end = 16.dp).size(width = 72.dp, height = 8.dp).clip(CircleShape).background(bar()))
            }
            GhostShape.Note -> {
                Box(Modifier.width(3.dp).fillMaxHeight().clip(CircleShape).background(bar()))
                Bars(0.24f to 12.dp, 0.7f to 8.dp, 0.62f to 8.dp, 0.4f to 8.dp)
            }
            GhostShape.Text -> Bars(0.3f to 16.dp, 0.96f to 9.dp, 0.9f to 9.dp, 0.94f to 9.dp, 0.55f to 9.dp, inset = 0.dp)
        }
    }
}

@Composable
private fun RowScope.Bars(vararg lines: Pair<Float, Dp>, inset: Dp = 14.dp) {
    Column(Modifier.weight(1f).padding(horizontal = inset), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        lines.forEach { (width, height) -> Box(Modifier.fillMaxWidth(width).height(height).clip(CircleShape).background(bar())) }
    }
}

@Composable
private fun bar() = NxColor.wash(NxInk.main, 0.1f)

/** The plate [words] are written on, in the shape of a [GhostShape.Tile]. The action stands under the words where the plate is [narrow]. */
@Composable
fun NxCover(words: StandInWords, modifier: Modifier = Modifier, narrow: Boolean = false) {
    val action: @Composable (Modifier) -> Unit = { place ->
        words.action?.let { NxButton(it, words.onAction, place, style = NxButtonStyle.Secondary, compact = true) }
    }
    val lines: @Composable ColumnScope.() -> Unit = {
        NxText(words.title, style = NxType.bodyLarge, color = NxInk.main, fontWeight = FontWeight.SemiBold)
        words.text?.let { NxText(it, style = NxType.labelMedium, color = NxInk.quiet) }
        if (narrow) action(Modifier.padding(top = 6.dp))
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = GhostShape.Tile.height)
            .height(IntrinsicSize.Min)
            .clip(NxShapes.card)
            .background(NxColor.wash(NxInk.main, 0.04f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(if (narrow) 64.dp else GhostShape.Tile.height).fillMaxHeight().background(NxColor.wash(NxInk.main, 0.06f)), contentAlignment = Alignment.Center) {
            Symbol(words.icon, contentDescription = null, tint = NxInk.quiet, size = 28.dp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp), content = lines)
        if (!narrow) action(Modifier.padding(end = 14.dp))
    }
}

/** Below this the action has no room beside the words. */
private val NARROW = 480.dp
private const val FEW = 3
private const val MOST = 14

/** A few under words, which run out soon: a pane full of them reads as one that is still loading. */
private const val UNDER_WORDS = 4

@Preview
@Composable
private fun NxStandInDarkPreview() = StandIns(dark = true)

@Preview
@Composable
private fun NxStandInLightPreview() = StandIns(dark = false)

@Composable
private fun StandIns(dark: Boolean) {
    Previewed(dark = dark) {
        Row(Modifier.width(1800.dp).height(420.dp).background(NxColor.page)) {
            GhostShape.entries.forEachIndexed { at, shape ->
                val words = StandInWords(NxIcon.Warning, "Could not load", "The server answered with an error.", "Try again").takeIf { at % 2 == 1 }
                NxStandIn(shape, Modifier.weight(1f).fillMaxHeight(), words)
            }
        }
    }
}
