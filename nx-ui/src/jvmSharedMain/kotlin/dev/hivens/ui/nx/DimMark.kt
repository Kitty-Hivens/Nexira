package dev.hivens.ui.nx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType

/** The mark over a dimmed widget, saying in [text] why it is not drawn as it would be in use. */
@Composable
fun DimMark(text: String, modifier: Modifier) {
    NxSurface(SurfaceKind.Card, modifier, shape = NxShapes.control) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Symbol(NxIcon.VisibilityOff, contentDescription = null, tint = NxInk.quiet, size = 12.dp)
            NxText(text, style = NxType.labelSmall, color = NxInk.quiet)
        }
    }
}

/** How strongly a widget on samples is dimmed: present enough to recognise, faint enough not to pass for live. */
const val SAMPLE_ALPHA: Float = 0.45f
