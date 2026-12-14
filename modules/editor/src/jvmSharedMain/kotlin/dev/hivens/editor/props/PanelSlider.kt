package dev.hivens.editor.props

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.press.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.ui.customization.sliderKeyboardAdjust
import dev.hivens.editor.editorStrings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxRow
import dev.hivens.ui.nx.NxSliderTrack
import dev.hivens.ui.theme.NxInk

/**
 * How much of a 320dp panel its labels are allowed to take.
 *
 * One number, because a column of unlike controls only reads as a column while
 * every row measures its label the same way. It used to be 150 on a slider and 140
 * on a field, with a switch on neither, so the panel had three left edges and the
 * eye had to find each control before it could compare any two.
 *
 * 120 rather than the 140 it replaces: the panel has 292dp between its gutters, and
 * half of that spent on a label left a slider 74dp of track, which is a control too
 * short to aim at.
 */
internal val panelLabelWidth: Dp = 120.dp

/**
 * A slider in a panel row: [label], the track over [range], and the value read out in [format].
 *
 * Where the value may also be left unset, [isSet] says whether it is set
 * and [onReset] unsets it, from a mark after the readout shown only while it is set. The room for the
 * mark is kept either way, so setting a value never moves the track under the pointer. Null [isSet]
 * is a value that is always set, with no mark and no room for one.
 */
@Composable
internal fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: String,
    displayMultiplier: Float = 1f,
    keyStep: Float = (range.endInclusive - range.start) / 100f,
    isSet: Boolean? = null,
    onReset: () -> Unit = {},
    onValueChange: (Float) -> Unit,
) {
    // The library's row, so a property row and a settings row are one shape. The
    // track and the readout are what this adds to it. The label column, the type and
    // the band are the row's to decide, and they are decided once.
    NxRow(title = label, compact = true, labelWidth = panelLabelWidth) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NxSliderTrack(
                value         = value,
                range         = range,
                onValueChange = onValueChange,
                compact       = true,
                modifier      = Modifier.weight(1f).sliderKeyboardAdjust(value, range, keyStep, onValueChange),
            )
            NxText(
                text      = format.format(value * displayMultiplier),
                style     = NxType.labelSmall,
                color     = NxInk.quiet,
                textAlign = TextAlign.End,
                maxLines  = 1,
                modifier  = Modifier.width(READOUT_WIDTH).padding(start = 6.dp),
            )
            if (isSet != null) {
                Box(Modifier.size(RESET_SIZE), contentAlignment = Alignment.Center) {
                    if (isSet) {
                        Box(
                            Modifier.size(RESET_SIZE).clip(CircleShape).clickable(onClick = onReset),
                            contentAlignment = Alignment.Center,
                        ) {
                            Symbol(
                                icon               = NxIcon.RestartAlt,
                                contentDescription = editorStrings().text("editorSurfaceFieldReset"),
                                tint               = NxInk.quiet,
                                modifier           = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Enough for "100%" and for a two-decimal fraction, which are the two widest readouts. */
private val READOUT_WIDTH = 42.dp

/** The mark that unsets a value, and the room kept for it. */
private val RESET_SIZE = 20.dp
