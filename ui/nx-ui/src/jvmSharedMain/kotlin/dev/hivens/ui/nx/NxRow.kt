package dev.hivens.ui.nx

import dev.hivens.ui.theme.NxType
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.look.shape.api.Shape
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.Previewed

/**
 * A generic in-plane settings row: optional [icon] + [title] (+ [subtitle]) on the
 * left, a [trailing] slot on the right, optionally clickable. It draws no surface
 * of its own and is meant to sit INSIDE an [NxSection] plane next to [NxToggle] rows
 * (for a standalone shortcut on its own plane use [NxNavRow] instead).
 *
 * When [onClick] is set the whole row is the hit target. Its hover/press highlight is
 * the shared soft NEUTRAL overlay ([softHoverAlpha]) and bleeds out to the section
 * plane's edges ([edgeBleed] matches the NxSection inset) so it reads as a full-width
 * list row.
 *
 * Two parameters make the same row serve a narrow panel as well as a settings page,
 * which is what a second copy of it was being written for.
 *
 * [compact] is the panel form, for the same reason [NxSlider] has one: a 320dp panel
 * carries its own heading, and a row set in the page's body size reads as the loudest
 * thing on it. It drops the label a step, tightens the band and shrinks the icon.
 *
 * [labelWidth] pins the label column so a column of unlike controls lines up. A form
 * wants that and a list does not, which is why null (the default) keeps the label
 * taking what it needs and the trailing slot sitting against the far edge. Without
 * it, the panel this was written for had a switch aligned one way, four fields
 * another and two sliders a third, because each row had picked its own answer.
 */
@Composable
fun NxRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: IconKey? = null,
    iconTint: Color = NxInk.quiet,
    /** A picture in place of [icon], for a row about somebody: their avatar, sized by whoever draws it. */
    leading: (@Composable () -> Unit)? = null,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    edgeBleed: Dp = 16.dp,
    compact: Boolean = false,
    labelWidth: Dp? = null,
    /**
     * Reads as hovered whatever the pointer says. For a row whose menu is open: the
     * menu takes the pointer while it is up, and the row went dark under it and lit
     * again once the menu had gone.
     */
    highlighted: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    val rowModifier = if (onClick != null) {
        val shape = Shape.card
        val interaction = remember { MutableInteractionSource() }
        val alpha = softHoverAlpha(interaction, highlighted)
        val tint = NxInk.main
        Modifier
            .bleedHorizontally(edgeBleed)
            .fillMaxWidth()
            .clip(shape)
            .drawBehind { drawSoftHover(tint, alpha.value) }
            .layerTrigger()
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = edgeBleed, vertical = 8.dp)
    } else {
        Modifier.fillMaxWidth().padding(vertical = if (compact) 4.dp else 8.dp)
    }
    Row(
        modifier              = modifier.then(rowModifier),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // A pinned column is a fixed width. An unpinned one takes what is left after
        // the trailing slot has measured, which is what makes a list row's control sit
        // against the far edge whatever the label says.
        val label = if (labelWidth != null) Modifier.width(labelWidth) else Modifier.weight(1f)
        Row(label, verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(if (compact) 8.dp else 12.dp))
            } else if (icon != null) {
                Symbol(icon, null, tint = iconTint, size = if (compact) 16.dp else 22.dp)
                Spacer(Modifier.width(if (compact) 8.dp else 12.dp))
            }
            Column {
                NxText(
                    title,
                    // LocalTextStyle rather than a named role on the wide form: that is
                    // what this row has always drawn, and naming a role here would move
                    // every existing call site to prove a point about the narrow one.
                    style      = if (compact) NxType.bodySmall else currentTextStyle,
                    color      = if (compact) NxInk.quiet else NxInk.main,
                    fontWeight = FontWeight.Medium,
                    // Two for the wide form: a phone held upright cut "Custom background" short.
                    maxLines   = if (compact) 1 else 2,
                    overflow   = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    NxText(subtitle, style = NxType.bodySmall, color = NxInk.quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.width(if (compact) 8.dp else 12.dp))
        // The trailing slot takes the rest of the row when the label is pinned, so a
        // field or a slider fills the column it was given rather than wrapping to its
        // own content and leaving a gap the eye reads as a missing control.
        if (labelWidth != null) Box(Modifier.weight(1f)) { trailing() } else trailing()
    }
}

/**
 * The soft NEUTRAL row-highlight alpha for a clickable [interaction]: a low-opacity
 * onSurface overlay that fades in on hover-enter / out on hover-exit -- steady while
 * hovered, never pulsing, and instant when motion is off. Shared by [NxRow] (in-plane)
 * and [NxNavRow] (own plane) so a navigable row reads the same wherever it sits.
 *
 * Handed back as state for the draw phase to read, as [dev.hivens.ui.surface.NxSurface]
 * does: read in composition, the fade recomposed the row and everything in it once
 * per animation frame, to change one rectangle.
 */
@Composable
internal fun softHoverAlpha(interaction: MutableInteractionSource, held: Boolean = false): State<Float> {
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val target = when {
        pressed -> 0.11f
        hovered || held -> 0.06f
        else    -> 0f
    }
    return animateFloatAsState(
        targetValue   = target,
        animationSpec = Motion.decoration(Motion.tap) ?: snap(),
        label         = "softHoverAlpha",
    )
}

/** The [softHoverAlpha] overlay, nothing at all while it is zero. */
internal fun DrawScope.drawSoftHover(tint: Color, alpha: Float) {
    if (alpha > 0f) drawRect(tint.copy(alpha = alpha))
}

/**
 * Widens the laid-out content by [amount] on each side and shifts it left by the same,
 * while reporting the original width to the parent -- so a row's highlight bleeds to
 * the plane edges without disturbing the column layout. Content re-insets via its own
 * horizontal padding.
 *
 * An unbounded width stays unbounded. Adding to it overflowed the Int, and the
 * negative maximum it left threw in the middle of the layout pass, so a clickable
 * row in a horizontal scroller took the whole window down.
 */
private fun Modifier.bleedHorizontally(amount: Dp): Modifier = layout { measurable, constraints ->
    val extra = amount.roundToPx() * 2
    val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + extra else constraints.maxWidth
    val placeable = measurable.measure(constraints.copy(maxWidth = maxWidth))
    layout((placeable.width - extra).coerceAtLeast(0), placeable.height) {
        placeable.place(-amount.roundToPx(), 0)
    }
}

@Preview
@Composable
private fun NxRowDarkPreview() = RowForms(dark = true)

@Preview
@Composable
private fun NxRowLightPreview() = RowForms(dark = false)

@Composable
private fun RowForms(dark: Boolean) {
    Previewed(dark = dark) {
        Column(Modifier.width(440.dp).background(NxColor.page).padding(16.dp)) {
            NxSurface(SurfaceKind.Panel, Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    NxRow("Plain row")
                    NxRow("With icon", icon = NxIcon.Memory, subtitle = "A line of detail under the title") {
                        NxSwitch(checked = true, onCheckedChange = {})
                    }
                    NxRow("Clickable", icon = NxIcon.Folder, onClick = {}) {
                        Symbol(NxIcon.ChevronRight, null, tint = NxInk.quiet)
                    }
                    NxRow("Highlighted", icon = NxIcon.Folder, onClick = {}, highlighted = true)
                    NxRow("Compact", icon = NxIcon.Tune, compact = true) {
                        NxSwitch(checked = false, onCheckedChange = {})
                    }
                    NxRow("Pinned label", compact = true, labelWidth = 120.dp) {
                        NxField(value = "1920", onValueChange = {}, placeholder = "Width")
                    }
                }
            }
        }
    }
}
