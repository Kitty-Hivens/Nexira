package dev.hivens.activity.nx

import dev.hivens.activity.api.Selection
import dev.hivens.activity.api.SelectionItem
import dev.hivens.activity.api.SelectionActionKind
import dev.hivens.activity.api.SelectionRequest
import dev.hivens.ui.nx.NxVerticalDivider
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.activity.api.Activity
import dev.hivens.i18n.api.Strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxFit
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxTooltip
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxInk

/**
 * The same object, narrating what the user has picked instead of what the
 * launcher is doing.
 *
 * It is a separate composable rather than a branch inside the activity body
 * because the two share a shell and nothing else: one counts things and offers
 * verbs, the other names one thing and measures it. Threading both through one
 * row would mean a column of conditionals where every zone means two things.
 *
 * [ambient] is whatever the launcher is doing underneath, if anything. Its face
 * stays at the leading edge so the work is not hidden by the selection, and it
 * is the way back: dropping the selection hands the body to it again.
 */
@Composable
internal fun SelectionPill(
    selection: Selection,
    act: (SelectionRequest) -> Unit,
    ambient: Activity?,
    props: PillProps,
    s: Strings,
    maxWidth: Dp,
    open: Boolean = true,
) {
    val height = props.heightDp.dp
    val corner by animateDpAsState(
        targetValue = if (open) 14.dp else height / 2,
        animationSpec = Motion.reveal.of(),
        label = "selectionCorner",
    )
    val shape = RoundedCornerShape(corner)

    NxSurface(
        kind = SurfaceKind.Notice,
        modifier = Modifier
            .heightIn(min = height)
            .widthIn(max = maxWidth)
            .animateContentSize(Motion.reveal.of())
            .clip(shape),
        shape = shape,
        shadowDp = 18f,
    ) {
        Row(
            // No fillMaxWidth: it stretched the object to the ceiling and, once
            // the weighted spacer was gone, left everything packed against the
            // left edge of a mostly empty bar. The object is as wide as its row.
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SelectionStack(selection.items, ambient)
            if (!open) return@Row
            // A later sibling deliberately: a row hands a non-weighted child the
            // width left after the ones before it, so the fallback is judged
            // against what the subject stack actually left rather than against the
            // whole allowance.
            NxFit(compact = { Body(selection, act, s, props, labelled = false) }) {
                Body(selection, act, s, props, labelled = true)
            }
        }
    }
}

/** Count, the way to undo it, and the verbs, all at one level of detail. */
@Composable
private fun Body(selection: Selection, act: (SelectionRequest) -> Unit, s: Strings, props: PillProps, labelled: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (labelled) 12.dp else 8.dp),
    ) {
        NxText(
            text = s.text("selectionCount", selection.items.size),
            style = NxType.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = NxInk.main,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        NxVerticalDivider(Modifier.height(20.dp), color = NxInk.line)
        if (labelled) {
            NxButton(
                label = s.text("selectionClear"),
                onClick = { act(SelectionRequest.Clear) },
                style = NxButtonStyle.Tertiary,
                icon = NxIcon.Close,
                compact = true,
            )
        } else {
            // No wrapper: the button raises its own name now.
            NxIconButton(NxIcon.Close, s.text("selectionClear"), { act(SelectionRequest.Clear) })
        }
        if (props.showActions && selection.actions.isNotEmpty()) {
            if (labelled) Spacer(Modifier.width(CLUSTER_GAP))
            NxVerticalDivider(Modifier.height(26.dp), color = NxInk.line)
            Verbs(selection, act, s, labelled)
        }
    }
}

/**
 * The verbs, with or without their labels. Without, the name moves into the
 * tooltip, so a control that has shrunk still says what it is, and a blocked
 * one still says why.
 */
@Composable
private fun Verbs(selection: Selection, act: (SelectionRequest) -> Unit, s: Strings, labelled: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (labelled) 12.dp else 0.dp),
    ) {
        selection.actions.forEach { action ->
            val name = action.kind.label(s)
            val hint = action.blockedReason ?: name
            NxTooltip(text = hint, enabled = action.blockedReason != null || !labelled) {
                if (labelled) {
                    NxButton(
                        label = name,
                        onClick = { act(SelectionRequest.Run(action.kind)) },
                        style = if (action.kind == SelectionActionKind.Delete) {
                            NxButtonStyle.Destructive
                        } else {
                            NxButtonStyle.Tertiary
                        },
                        icon = action.kind.icon(),
                        enabled = action.blockedReason == null,
                        compact = true,
                    )
                } else {
                    // The outer tooltip carries WHY the verb is blocked, which the
                    // button cannot know, so it must not also raise the bare name.
                    NxIconButton(
                        icon = action.kind.icon(),
                        contentDescription = name,
                        onClick = { act(SelectionRequest.Run(action.kind)) },
                        enabled = action.blockedReason == null,
                        tooltip = false,
                    )
                }
            }
        }
    }
}

/**
 * The picked things as one overlapping group, and the launcher's own work apart from them at the leading edge: in the
 * group it read as one more thing picked.
 */
@Composable
private fun SelectionStack(items: List<SelectionItem>, ambient: Activity?) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        ambient?.let {
            StackFace(it.key, it.title, it.iconUrl)
            NxVerticalDivider(Modifier.height(26.dp), color = NxInk.line)
        }
        // Negative spacing: the faces overlap by design, so the stack reads as one
        // group. Parenthesised because `-8.dp` at a glance is a subtraction.
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            items.take(3).reversed().forEach { StackFace(it.key, it.title, it.icon) }
            val hidden = items.size - minOf(items.size, 3)
            if (hidden > 0) StackOverflow(hidden)
        }
    }
}

private fun SelectionActionKind.label(s: Strings): String = when (this) {
    SelectionActionKind.Enable -> s.text("selectionEnable")
    SelectionActionKind.Disable -> s.text("selectionDisable")
    SelectionActionKind.Delete -> s.text("selectionDelete")
}

private fun SelectionActionKind.icon() = when (this) {
    SelectionActionKind.Enable -> NxIcon.Check
    SelectionActionKind.Disable -> NxIcon.VisibilityOff
    SelectionActionKind.Delete -> NxIcon.Delete
}

/** Space between what is picked and what can be done to it. */
private val CLUSTER_GAP = 20.dp
