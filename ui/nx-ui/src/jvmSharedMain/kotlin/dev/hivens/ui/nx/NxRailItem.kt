package dev.hivens.ui.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.press.pressIndication
import dev.hivens.ui.press.selectable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes

/** What is drawn behind or beside the active item of a rail. [Square] follows the button corner, [None] draws nothing. */
enum class NxRailMark { Pill, Square, Circle, LeftBar, Dot, None }

/**
 * One item of a rail: the whole width of it, with [content] in the middle and [mark] in [accent] while it is [active].
 * Taller than what it holds, so items stand flush and the room between them stays part of the hit area. With
 * [highlight] off nothing answers the pointer, and the mark alone tells the active one.
 */
@Composable
fun NxRailItem(
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    mark: NxRailMark = NxRailMark.Pill,
    accent: Color = NxColor.lead(),
    highlight: Boolean = true,
    role: Role = Role.Tab,
    content: @Composable () -> Unit,
) {
    // A rail stands over the wallpaper, so the backing needs more presence than Material's 13% to read as selected.
    val fill = accent.copy(alpha = 0.22f)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            // An item may open a dialog, which gives the keyboard back here.
            .layerTrigger()
            .selectable(
                selected          = active,
                enabled           = enabled,
                role              = role,
                interactionSource = interaction,
                indication        = if (highlight) pressIndication() else null,
                onClick           = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (active) {
            when (mark) {
                NxRailMark.Pill -> Box(Modifier.size(width = 44.dp, height = 32.dp).clip(RoundedCornerShape(50)).background(fill))
                NxRailMark.Square -> Box(Modifier.size(width = 40.dp, height = 36.dp).clip(NxShapes.control).background(fill))
                NxRailMark.Circle -> Box(Modifier.size(40.dp).clip(CircleShape).background(fill))
                NxRailMark.LeftBar -> Box(
                    Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(width = 3.dp, height = 26.dp)
                        .clip(RoundedCornerShape(2.dp)).background(accent),
                )
                NxRailMark.Dot -> Box(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp).size(5.dp).clip(CircleShape).background(accent),
                )
                NxRailMark.None -> Unit
            }
        }
        content()
    }
}

/**
 * The glyph of an [NxRailItem]: in [accent] while [active], in the rail's ink otherwise, or in [tint] whatever it is.
 * An idle one is the outline of the glyph where [outlined].
 */
@Composable
fun NxRailGlyph(icon: IconKey, active: Boolean, enabled: Boolean = true, accent: Color = NxColor.lead(), outlined: Boolean = false, tint: Color? = null) {
    val colour = tint ?: if (active) accent else NxInk.main.copy(alpha = if (enabled) 0.72f else 0.20f)
    Symbol(icon = icon, contentDescription = null, tint = colour, fill = if (outlined && !active) 0f else 1f, size = 24.dp)
}
