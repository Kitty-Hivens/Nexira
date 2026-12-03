package dev.hivens.ui.nx

import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.Previewed

/**
 * A pane with nothing in it, saying why.
 *
 * The shared body under every such state: an optional mark, a headline in the
 * tone the state deserves, a sentence set to a reading measure, and at most one
 * thing to do about it. What differs between states is the colour of the headline
 * and whether there is anything to press, so those are arguments and the rest is
 * not repeated per screen.
 *
 * Callers use the named states below rather than this directly, because "an
 * error" and "not built yet" are different things to a reader and naming them the
 * same would be the first step to drawing them the same.
 */
@Composable
fun NxStateBlock(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: IconKey? = null,
    titleColor: Color = NxInk.main,
    titleStyle: TextStyle = NxType.titleLarge,
    spacing: Dp = 12.dp,
    action: (@Composable () -> Unit)? = null,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            if (icon != null) {
                Symbol(icon, contentDescription = null, tint = titleColor, size = 32.dp)
            }
            NxText(
                text = title,
                style = titleStyle,
                color = titleColor,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            NxText(
                text = message,
                style = NxType.bodySmall,
                color = NxInk.quiet,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 480.dp),
            )
            action?.invoke()
        }
    }
}

@Preview
@Composable
private fun NxStateBlockDarkPreview() = StateBlocks(dark = true)

@Preview
@Composable
private fun NxStateBlockLightPreview() = StateBlocks(dark = false)

@Composable
private fun StateBlocks(dark: Boolean) {
    Previewed(dark = dark) {
        Column(
            modifier            = Modifier.width(420.dp).background(NxColor.page).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            val fill = Modifier.fillMaxWidth()
            NxStateBlock("Nothing here", "Packs you install show up in this list.", fill, icon = NxIcon.Inventory2)
            NxStateBlock("No results", "Try a shorter search.", fill)
            NxStateBlock("Offline", "The catalogue needs a connection.", fill, icon = NxIcon.WifiOff, spacing = 8.dp) {
                NxButton("Try again", onClick = {}, style = NxButtonStyle.Secondary)
            }
        }
    }
}
