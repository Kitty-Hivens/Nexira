package dev.hivens.accounts.nx

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.PopupPositionProvider
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SessionState
import dev.hivens.i18n.api.strings
import dev.hivens.rails.api.RailSelection
import dev.hivens.rails.api.RailsKeys
import dev.hivens.scope.PublishCommand
import dev.hivens.ui.nx.NxRailGlyph
import dev.hivens.ui.nx.NxRailItem
import dev.hivens.ui.nx.NxRailMark
import dev.hivens.ui.theme.toWidgetColorOrNull
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.layers.AnchoredLayer
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

/** Between the card and the rail, and between the card and the edges of the window. */
private val CARD_GAP = 8.dp

/** Under this height of the window the figure stands beside the lists rather than over them, where it is wide enough for both. */
private val LOW_WINDOW = 480.dp

private val CARD_WIDTH = 420.dp
private val WIDE_CARD = 640.dp

/**
 * Who is playing, as their face on the rail, and the card of accounts it opens beside itself. What only one provider has
 * of an account, a balance say, is a widget the document puts in the slot `extras`.
 */
@Widget(id = "accounts.menu", displayName = "widget.accounts.menu", slots = ["extras"], needs = ["app.state", "accounts.list", "accounts.providers"])
@Composable
fun AccountMenuWidget(instance: WidgetInstance) {
    val state = rememberScopedSource(AccountKeys.Session).valueOrNull()
    val session = (state as? SessionState.SignedIn)?.session
    val s = strings(AccountsNxModule.ID)
    val selection = rememberScopedSource(RailsKeys.Selection).valueOrNull() ?: RailSelection()
    val accent = selection.accent.toWidgetColorOrNull() ?: NxColor.lead()
    // Off the window and not off the room the layer has, or the card would be laid out anew under a hand that opens the keyboard.
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }
    val wide = window.height < LOW_WINDOW && window.width >= WIDE_CARD + CARD_GAP * 2
    var open by remember { mutableStateOf(false) }
    val signIn = remember { SignInHere() }
    PublishCommand(AccountKeys.ShowAccounts) { open = true }
    PublishCommand(AccountKeys.ShowSignIn) { provider ->
        signIn.picked = provider
        open = true
    }

    val kept = rememberScopedSource(AccountKeys.Accounts).valueOrNull()
    AskForSkins(listOfNotNull(session?.player))
    val flows = rememberScopedSource(AccountKeys.SignIns).valueOrNull().orEmpty()
    LaunchedEffect(flows, open) { if (signIn.follow(flows, open)) open = true }
    Box(Modifier.fillMaxWidth()) {
        NxRailItem(
            active    = open,
            onClick   = { open = !open },
            modifier  = Modifier.semantics { contentDescription = listOfNotNull(s.text("accountsOpen"), session?.name).joinToString(": ") },
            mark      = NxRailMark.valueOf(selection.mark.name),
            accent    = accent,
            highlight = selection.hoverHighlight,
            role      = Role.Button,
        ) {
            // With nobody to show it is one of the rail's glyphs, drawn as the others are.
            if (session == null) NxRailGlyph(NxIcon.Person, open, accent = accent, outlined = selection.outlineIcons)
            else PlayerHead(session.player, 28.dp)
        }
        BesideTheRail(open, onDismiss = { open = false }) { AccountCard(instance, state, kept, signIn, Modifier.within(CARD_GAP, if (wide) WIDE_CARD else CARD_WIDTH), wide) }
    }
}

/** [content] in a layer of the window beside the layout this is called in, unfolding from it. A press outside closes it. */
@Composable
private fun BesideTheRail(open: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val states = remember { MutableTransitionState(false) }
    states.targetState = open
    val origin = remember { mutableStateOf(TransformOrigin(0f, 0f)) }
    val gap = with(LocalDensity.current) { CARD_GAP.roundToPx() }
    val position = remember(gap) { BesideAnchor(gap, origin) }
    AnchoredLayer(
        visible = states.currentState || states.targetState,
        position = position,
        modal = open,
        focusable = true,
        onDismissRequest = onDismiss.takeIf { open },
    ) {
        AnimatedVisibility(states, enter = Motion.popup.enter(origin.value), exit = Motion.popup.exit(origin.value)) { content() }
    }
}

/** At most [width] wide, and [gap] away from every edge of the room it is given. */
private fun Modifier.within(gap: Dp, width: Dp): Modifier = layout { measurable, constraints ->
    val edges = gap.roundToPx() * 2
    val most = (constraints.maxWidth - edges).coerceIn(0, width.roundToPx())
    val placeable = measurable.measure(Constraints(minWidth = most, maxWidth = most, maxHeight = (constraints.maxHeight - edges).coerceAtLeast(0)))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/**
 * To the right of the anchor and level with its top, or as far up as it takes to fit, and to the left where the right has no
 * room. Where neither has, as on a phone held upright, it stands over the anchor against the far edge.
 */
internal class BesideAnchor(private val gap: Int, private val origin: MutableState<TransformOrigin>) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val right = anchorBounds.right + gap
        val left = anchorBounds.left - gap - popupContentSize.width
        val last = windowSize.width - gap - popupContentSize.width
        val x = if (right <= last) right else if (left >= gap) left else last.coerceAtLeast(gap)
        val y = anchorBounds.top.coerceAtMost(windowSize.height - gap - popupContentSize.height).coerceAtLeast(gap)
        val across = (anchorBounds.left + anchorBounds.width / 2 - x).toFloat() / popupContentSize.width.coerceAtLeast(1)
        val down = (anchorBounds.top + anchorBounds.height / 2 - y).toFloat() / popupContentSize.height.coerceAtLeast(1)
        origin.value = TransformOrigin(across.coerceIn(0f, 1f), down.coerceIn(0f, 1f))
        return IntOffset(x, y)
    }
}
