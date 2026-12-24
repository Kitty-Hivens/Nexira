package dev.hivens.accounts.nx

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.profile.page.api.ProfilePage
import dev.hivens.rails.api.RailSelection
import dev.hivens.rails.api.RailsKeys
import dev.hivens.rails.api.rememberRailSection
import dev.hivens.scope.PublishCommand
import dev.hivens.ui.nx.NxRailGlyph
import dev.hivens.ui.nx.NxRailItem
import dev.hivens.ui.nx.NxRailMark
import dev.hivens.ui.theme.toWidgetColorOrNull
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.layers.AnchoredLayer
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

/** Under this width of the window the card would cover it, and the profile page is shown instead. */
private val ROOM_FOR_THE_CARD = 640.dp

/** Between the card and the rail, and between the card and the edges of the window. */
private val CARD_GAP = 8.dp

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
    val show = rememberScopedCommand(PagesKeys.Show)
    val start = rememberScopedSource(PagesKeys.Start).valueOrNull()
    val hasPage = rememberScopedSource(PagesKeys.Screens).valueOrNull().orEmpty().any { it.id == ProfilePage.Screen }
    val onPage = rememberRailSection(instance.instanceId, page = ProfilePage.Screen.value, shown = rememberScopedSource(PagesKeys.Shown).valueOrNull()?.page)
    val selection = rememberScopedSource(RailsKeys.Selection).valueOrNull() ?: RailSelection()
    val accent = selection.accent.toWidgetColorOrNull() ?: NxColor.lead()
    val room = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }
    var open by remember { mutableStateOf(false) }
    val page = show.takeIf { hasPage && room.width < ROOM_FOR_THE_CARD }
    PublishCommand(AccountKeys.ShowAccounts) { if (page != null) page(Show(ProfilePage.Screen, over = start)) else open = true }

    val kept = rememberScopedSource(AccountKeys.Accounts).valueOrNull()
    AskForSkins(listOfNotNull(session?.player))
    val signIn = remember { SignInHere() }
    val flows = rememberScopedSource(AccountKeys.SignIns).valueOrNull().orEmpty()
    LaunchedEffect(flows, open) { if (signIn.follow(flows, open)) open = true }
    Box(Modifier.fillMaxWidth()) {
        NxRailItem(
            active    = open || onPage,
            onClick   = { if (page != null) page(Show(ProfilePage.Screen, over = start)) else open = !open },
            modifier  = Modifier.semantics { contentDescription = listOfNotNull(s.text("accountsOpen"), session?.name).joinToString(": ") },
            mark      = NxRailMark.valueOf(selection.mark.name),
            accent    = accent,
            highlight = selection.hoverHighlight,
            role      = Role.Button,
        ) {
            // With nobody to show it is one of the rail's glyphs, drawn as the others are.
            if (session == null) NxRailGlyph(NxIcon.Person, open || onPage, accent = accent, outlined = selection.outlineIcons)
            else PlayerHead(session.player, 28.dp)
        }
        BesideTheRail(open, onDismiss = { open = false }) { AccountCard(instance, state, kept, signIn, Modifier.width(420.dp).heightIn(max = room.height - CARD_GAP * 2)) }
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

/** To the right of the anchor and level with its top, or as far up as it takes to fit, and to the left where the right has no room. */
internal class BesideAnchor(private val gap: Int, private val origin: MutableState<TransformOrigin>) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val right = anchorBounds.right + gap
        val fits = right + popupContentSize.width + gap <= windowSize.width
        val x = if (fits) right else (anchorBounds.left - gap - popupContentSize.width).coerceAtLeast(gap)
        val y = anchorBounds.top.coerceAtMost(windowSize.height - gap - popupContentSize.height).coerceAtLeast(gap)
        val middle = (anchorBounds.top + anchorBounds.height / 2 - y).toFloat() / popupContentSize.height.coerceAtLeast(1)
        origin.value = TransformOrigin(if (fits) 0f else 1f, middle.coerceIn(0f, 1f))
        return IntOffset(x, y)
    }
}
