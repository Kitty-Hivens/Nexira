package dev.hivens.ui.press

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.IconButtonColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.hivens.look.colour.api.Colour
import dev.hivens.look.colour.api.currentInk

/**
 * The colours of the kit's buttons, from the colour axis where the button is drawn: the lead for a button's fill and a
 * text button's label, the ink on it, and the main ink faded for what is off. Any value given replaces the axis's.
 */
object NxButtonDefaults {
    @Composable
    @ReadOnlyComposable
    fun buttonColors(
        containerColor: Color = Color.Unspecified,
        contentColor: Color = Color.Unspecified,
        disabledContainerColor: Color = Color.Unspecified,
        disabledContentColor: Color = Color.Unspecified,
    ): ButtonColors {
        val c = Colour.local.current
        val lead = c.paintLead
        return ButtonColors(
            containerColor = containerColor.or(lead),
            contentColor = contentColor.or(c.inkOn(lead)),
            disabledContainerColor = disabledContainerColor.or(c.inkMain.copy(alpha = DISABLED_FILL)),
            disabledContentColor = disabledContentColor.or(c.inkMain.copy(alpha = DISABLED_INK)),
        )
    }

    @Composable
    @ReadOnlyComposable
    fun outlinedButtonColors(
        containerColor: Color = Color.Transparent,
        contentColor: Color = Color.Unspecified,
        disabledContainerColor: Color = Color.Transparent,
        disabledContentColor: Color = Color.Unspecified,
    ): ButtonColors {
        val c = Colour.local.current
        return ButtonColors(
            containerColor = containerColor,
            contentColor = contentColor.or(c.paintLead),
            disabledContainerColor = disabledContainerColor,
            disabledContentColor = disabledContentColor.or(c.inkMain.copy(alpha = DISABLED_INK)),
        )
    }

    @Composable
    @ReadOnlyComposable
    fun textButtonColors(
        containerColor: Color = Color.Transparent,
        contentColor: Color = Color.Unspecified,
        disabledContainerColor: Color = Color.Transparent,
        disabledContentColor: Color = Color.Unspecified,
    ): ButtonColors = outlinedButtonColors(containerColor, contentColor, disabledContainerColor, disabledContentColor)

    /** The edge of an outlined button: the axis's divider over a raised plane, faded where the button is off. */
    @Composable
    @ReadOnlyComposable
    fun outlinedButtonBorder(enabled: Boolean = true): BorderStroke {
        val c = Colour.local.current
        val color = if (enabled) c.lineDivider(c.groundDepth(1)) else c.inkMain.copy(alpha = DISABLED_FILL)
        return BorderStroke(1.dp, color)
    }

    /** An icon button's colours: no fill, the ink of the plane it stands on, faded where it is off. */
    @Composable
    @ReadOnlyComposable
    fun iconButtonColors(
        containerColor: Color = Color.Transparent,
        contentColor: Color = Color.Unspecified,
        disabledContainerColor: Color = Color.Transparent,
        disabledContentColor: Color = Color.Unspecified,
    ): IconButtonColors {
        val content = contentColor.or(currentInk())
        return IconButtonColors(containerColor, content, disabledContainerColor, disabledContentColor.or(content.copy(alpha = DISABLED_INK)))
    }

    private fun Color.or(fallback: Color): Color = if (this == Color.Unspecified) fallback else this

    // Material's own measures for what is off, kept so nothing changes on screen.
    private const val DISABLED_FILL = 0.12f
    private const val DISABLED_INK = 0.38f
}
