package dev.hivens.accounts.nx

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountRef
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import dev.hivens.i18n.api.strings
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxContextMenu
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxMenuItem
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import dev.hivens.wardrobe.api.PlayerRef
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.system.api.SystemKeys
import dev.hivens.widget.api.childGap
import dev.hivens.widget.api.withoutLeadingGap
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.WidgetInstance

internal val SessionView.player: PlayerRef get() = PlayerRef(name, providerKey, uuid)
internal val AccountView.player: PlayerRef get() = PlayerRef(name, providerKey, uuid)

/** One provider's accounts as the card lists them: [chosen] is the one a launch of its packs runs as. */
internal data class ProviderAccounts(val providerKey: String, val accounts: List<AccountView>, val chosen: AccountView)

/**
 * [kept] by provider, in the order [providers] has them. The store has the chosen account of a provider first of its own,
 * and here they stand by name, so choosing one moves nothing under the pointer.
 */
internal fun byProvider(kept: List<AccountView>, providers: List<ProviderView>): List<ProviderAccounts> {
    val order = providers.map { it.key }
    return kept.groupBy { it.providerKey }
        .map { (key, own) -> ProviderAccounts(key, own.sortedBy { it.name.lowercase() }, own.first()) }
        .sortedBy { group -> order.indexOf(group.providerKey).let { if (it < 0) order.size else it } }
}

/**
 * Who is playing as a figure on a stage, whom else they could play as under it, and at the foot a way to add an account and
 * a way out of this one. Signing in takes the place of the lists, and all of the card where nobody is signed in. A [wide]
 * card is as tall as it may be, with the stage at the side and all else beside it.
 */
@Composable
internal fun AccountCard(instance: WidgetInstance, state: SessionState?, read: List<AccountView>?, signIn: SignInHere, modifier: Modifier = Modifier, wide: Boolean = false) {
    val providers = rememberScopedSource(AccountKeys.Providers).valueOrNull().orEmpty()
    val session = (state as? SessionState.SignedIn)?.session
    // Each time the card opens, so a skin that could not be had without a network is had once there is one.
    AskForSkins(listOfNotNull(session?.player) + read.orEmpty().map { it.player })
    val offered = ways(providers)
    // An empty list and a list not read yet are not the same: only the first is a launcher with no accounts.
    val nobody = state == SessionState.SignedOut && read?.isEmpty() == true
    val open = offered.firstOrNull { it.key == signIn.picked } ?: offered.firstOrNull().takeIf { nobody }
    NxSurface(SurfaceKind.Popup, modifier) {
        if (open != null) SigningIn(session, offered, open, signIn, back = !nobody, wide)
        else Playing(instance, state, session, read.orEmpty(), providers, wide, onAdd = { signIn.picked = offered.first().key }.takeIf { offered.isNotEmpty() })
    }
}

/** The stage over what the card says, [height] tall, or beside it in a [wide] card, where [foot] stays in sight. What does not fit scrolls. */
@Composable
private fun Staged(wide: Boolean, height: Dp, stage: @Composable (Modifier) -> Unit, foot: @Composable () -> Unit = {}, said: @Composable ColumnScope.() -> Unit) {
    if (wide) Row(Modifier.fillMaxSize()) {
        stage(Modifier.width(STAGE_BESIDE).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), content = said)
            foot()
        }
    } else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).animateContentSize(Motion.reveal.of())) {
        stage(Modifier.fillMaxWidth().height(height))
        said()
        foot()
    }
}

private val STAGE_BESIDE = 230.dp

@Composable
private fun SigningIn(session: SessionView?, offered: List<ProviderView>, open: ProviderView, signIn: SignInHere, back: Boolean, wide: Boolean) {
    val s = strings(AccountsNxModule.ID)
    val cancel = rememberScopedCommand(AccountKeys.CancelSignIn)
    var secret by remember(open.key) { mutableStateOf(false) }
    // Going to another provider, or back, gives up the sign-in under way, and what went wrong with it.
    fun leaveFor(key: String?) {
        signIn.giveUp()
        cancel?.invoke(open.key)
        signIn.picked = key
    }
    Staged(wide, height = 168.dp, stage = { place ->
        PlayerStage(session?.player, label = null, title = s.text(if (back) "accountsAdd" else "accountsWelcome"), posing = if (secret) Posing.LookAway else Posing.Greet, modifier = place) {
            if (back) NxIconButton(NxIcon.ArrowBack, s.text("accountsBack"), onClick = { leaveFor(null) }, modifier = Modifier.padding(12.dp).size(40.dp), tint = NxMedia.ink, iconSize = 24.dp)
        }
    }) { SignInStep(offered, open, signIn.login, onPick = ::leaveFor, onGiveUp = signIn::giveUp, onSecret = { secret = it }) }
}

@Composable
private fun Playing(instance: WidgetInstance, state: SessionState?, session: SessionView?, kept: List<AccountView>, providers: List<ProviderView>, wide: Boolean, onAdd: (() -> Unit)?) {
    val s = strings(AccountsNxModule.ID)
    val copy = rememberScopedCommand(SystemKeys.CopyText)
    val playing = session?.let { now -> kept.firstOrNull { it.isOf(now) } }
    val stale = if (playing?.online == false) s.text("accountsStale") else null
    val groups = byProvider(kept, providers)
    val others = groups.flatMap { group -> group.accounts.filter { it != playing }.map { it to (it == group.chosen) } }
    // The API removes the chosen account of a provider. The one playing is another where the chosen one has no session, and
    // a session that is not kept is left only by leaving them all.
    val signOut = session?.let { rememberAccountSignOut(it.providerKey, othersLeft = kept.size > 1) }?.takeIf { groups.any { it.chosen == playing } || kept.isEmpty() }
    Staged(wide, height = 216.dp, stage = { place ->
        PlayerStage(
            session?.player, label = session?.let { listOfNotNull(providers.nameOf(it.providerKey), stale).joinToString(" · ") },
            title = session?.name ?: s.text(if (state == SessionState.SignedOut) "accountsNobody" else "accountsResolving"), posing = Posing.Stand, modifier = place,
        ) {
            val uuid = session?.uuid?.takeIf { it.isNotBlank() }
            if (copy != null && uuid != null) NxIconButton(
                NxIcon.ContentCopy, s.text("accountsCopyUuid"), onClick = { copy(uuid) }, modifier = Modifier.padding(12.dp).size(40.dp), tint = NxMedia.quiet, iconSize = 20.dp,
            )
        }
    }, foot = {
        Row(Modifier.padding(top = if (wide) 0.dp else 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (onAdd != null) SideAction(s.text("accountsAdd"), NxIcon.Add, onAdd, Modifier.weight(1f))
            if (signOut != null) SideAction(s.text("accountsSignOut"), NxIcon.ExitToApp, signOut, if (onAdd == null) Modifier.weight(1f) else Modifier, tint = NxInk.quiet)
        }
    }) {
        // The slot may draw nothing, for an account with nothing of its own, and takes no gap then.
        if (session != null) Column(Modifier.padding(horizontal = CARD_EDGE).withoutLeadingGap(0.dp, Orientation.Vertical)) {
            SlotRenderer(instance, SlotId("extras"), Modifier.childGap(12.dp, Orientation.Vertical).fillMaxWidth().heightIn(max = 200.dp))
        }
        if (others.isNotEmpty()) Column(Modifier.padding(horizontal = CARD_EDGE).padding(top = 20.dp, bottom = if (wide) 20.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NxText(s.text("accountsOthers"), Modifier.padding(bottom = 6.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = NxInk.main)
            others.forEach { (account, chosen) -> AccountRow(account, providers.firstOrNull { it.key == account.providerKey }, chosen, othersLeft = kept.size > 1) }
        }
    }
}

/**
 * An account that is not playing: a press plays as it. One whose [provider] this build does not carry, null then, can only
 * be signed out of.
 */
@Composable
private fun AccountRow(account: AccountView, provider: ProviderView?, chosen: Boolean, othersLeft: Boolean) {
    val s = strings(AccountsNxModule.ID)
    val playAs = rememberScopedCommand(AccountKeys.PlayAs).takeIf { provider != null }
    val copy = rememberScopedCommand(SystemKeys.CopyText).takeIf { account.uuid.isNotBlank() }
    // The API removes the chosen account of a provider, so only that one is offered to be signed out of.
    val signOut = rememberAccountSignOut(account.providerKey, othersLeft).takeIf { chosen }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(68.dp).clip(NxShapes.card).background(NxColor.wash(NxInk.main, if (hovered) 0.15f else 0.09f)).hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, enabled = playAs != null, role = Role.Button) { playAs?.invoke(AccountRef(account.providerKey, account.accountId)) }
            .semantics { selected = chosen }.padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PlayerHead(account.player, 44.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            NxText(account.name, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = NxInk.main, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val standing = if (provider == null) s.text("accountsNotHere") else s.text("accountsStale").takeIf { !account.online }
            NxText(listOfNotNull(provider?.name ?: account.providerKey, standing).joinToString(" · "), fontSize = 14.sp, color = NxInk.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (chosen && provider != null) Symbol(NxIcon.Star, s.text("accountsChosen"), tint = NxColor.lead(), fill = 1f, size = 22.dp)
        if (copy != null || signOut != null) Box {
            NxIconButton(IconKey.named("more_vert"), s.text("accountsMore"), onClick = { menu = true }, modifier = Modifier.size(40.dp), iconSize = 22.dp)
            NxContextMenu(menu, onDismissRequest = { menu = false }) {
                if (copy != null) NxMenuItem(s.text("accountsCopyUuid"), NxIcon.ContentCopy) { menu = false; copy(account.uuid) }
                if (signOut != null) NxMenuItem(s.text("accountsSignOut"), NxIcon.ExitToApp, destructive = true) { menu = false; signOut() }
            }
        }
    }
}

/** What the provider of [key] calls itself. */
private fun List<ProviderView>.nameOf(key: String): String = firstOrNull { it.key == key }?.name ?: key

/** Whether [session] is this account's. Its id is the player's uuid, or the name where there is none. */
internal fun AccountView.isOf(session: SessionView): Boolean = providerKey == session.providerKey && accountId == session.uuid.ifBlank { session.name }
