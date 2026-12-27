package dev.hivens.profile.page

import dev.hivens.accounts.nx.rememberAccountSignOut
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.ProviderView
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.FloatingRoom
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.press.IconButton
import dev.hivens.ui.skin3d.Cycles
import dev.hivens.ui.skin3d.rememberSkinViewState
import dev.hivens.system.api.SystemKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.smartycraft.api.SmartyCraftApi
import dev.hivens.smartycraft.api.SmartyCraftKeys
import dev.hivens.wardrobe.api.PlayerRef
import dev.hivens.wardrobe.page.SkinHero
import dev.hivens.widget.model.Widget
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

/** From this width the balance and its top-up button share a line. */
private val SIDE_BY_SIDE_FROM = 420.dp

// The account of the page's provider (slot "account"): name and status, what the
// service alone says of it, the 3D skin with its upload and refresh, and a sign-out.
// Resolves the account of the provider directly rather than the shell face, since the
// face may belong to a different one. Signed out of the provider the page shows its
// sign-in instead, see [ProfileSignInSectionWidget].
@Widget(
    id = "profile.account.section",
    displayName = "widget.profile.account.section",
    needs = ["app.state", "accounts.list", "accounts.providers", "accounts.remove", "accounts.removals", "auth.signOut", "accounts.skin.upload"],
)
@Composable
fun ProfileAccountSectionWidget() {
    val provider = shownProvider() ?: return
    // The list is the app's, so the nav's list of accounts hears about a sign-out that happens here.
    val accounts = rememberScopedSource(AccountKeys.Accounts).valueOrNull() ?: return
    val account = accounts.firstOrNull { it.providerKey == provider.key } ?: return

    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.widthIn(max = 520.dp)) { Account(provider, account, othersLeft = accounts.size > 1) }
    }
}

@Composable
private fun Account(provider: ProviderView, account: AccountView, othersLeft: Boolean) {
    // Signing out of a provider removes its account. If it was the only one, or no
    // face is left after it, that is a full logout, which asks first through the
    // window's sign-out question, so a dismissed dialog leaves the account intact.
    // The question stays open when this section leaves once its account is gone.
    val signOut = rememberAccountSignOut(provider.key, othersLeft) ?: return
    val s = strings(ProfilePageModule.ID)

    val uploader = rememberSkinUploader(provider.key, account.name, uuid = account.uuid)

    // Its own scroll: a phone has less height than the page needs, and nothing in it is lazy, so
    // unbounded height is safe here (see the note on the surface).
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = FloatingRoom),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AccountPanel(account)
        if (account.uuid.isNotBlank()) UuidCard(account.uuid)

        // Skin below the panel, with upload + refresh directly under it. The
        // hero idles (breath + head drift) instead of the turntable spin --
        // the character inhabits the page; drag still orbits for inspection.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkinHero(
                PlayerRef(account.name, account.providerKey, account.uuid),
                Modifier.width(190.dp).height(300.dp),
                interactive = true,
                autoSpin = false,
                state = rememberSkinViewState(initialAnimation = Cycles.idle()),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                NxButton(
                    label = s.text("profileUploadSkin"),
                    onClick = uploader.pick,
                    style = NxButtonStyle.Primary,
                )
                IconButton(onClick = uploader.refresh) {
                    Symbol(NxIcon.Refresh, s.text("profileRefresh"), tint = NxInk.quiet)
                }
            }
            SkinUploadStatusLine(uploader.status)
        }

        NxButton(
            label = s.text("profileSignOutOf", provider.name),
            onClick = signOut,
            modifier = Modifier.widthIn(min = 200.dp),
            style = NxButtonStyle.Secondary,
        )
    }
}

@Composable
private fun AccountPanel(account: AccountView) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Name with the status pill on its right.
        Row(verticalAlignment = Alignment.CenterVertically) {
            NxText(
                text = account.name,
                style = NxType.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = NxInk.main,
            )
            Spacer(Modifier.width(12.dp))
            StatusPill(online = account.online)
        }

        Balance(account)
    }
}

/** What the account has to spend, where its service is the one whose accounts have that. */
@Composable
private fun Balance(account: AccountView) {
    if (account.providerKey != SmartyCraftApi.PROVIDER) return
    val standings = rememberScopedSource(SmartyCraftKeys.Standings).valueOrNull() ?: return
    val standing = standings[account.uuid]
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)
    val s = strings(ProfilePageModule.ID)

    // Balance with the top-up button on its right. IntrinsicSize.Min lets
    // the button match the balance card's height (taller than a default
    // button), and a min width gives it a bit more length than its text.
    // Where the two would squeeze the label out of the card, the button goes under it.
    // The balance comes with a sign-in, so until one was made the button stands alone.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val topUp: @Composable (Modifier) -> Unit = { modifier ->
            NxButton(
                label = s.text("profileTopUp"),
                onClick = { openUrl?.invoke(SmartyCraftApi.TOP_UP_URL) },
                modifier = modifier,
                style = NxButtonStyle.Secondary,
                enabled = openUrl != null,
            )
        }
        if (standing == null) {
            topUp(Modifier.widthIn(min = 150.dp))
        } else if (maxWidth < SIDE_BY_SIDE_FROM) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BalanceCard(standing.balance, Modifier.fillMaxWidth())
                topUp(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BalanceCard(standing.balance, Modifier.weight(1f))
                topUp(Modifier.fillMaxHeight().widthIn(min = 150.dp))
            }
        }
    }
}

@Composable
private fun StatusPill(online: Boolean) {
    val s = strings(ProfilePageModule.ID)
    val accent = if (online) NxColor.status(Status.Success) else NxColor.status(Status.Error)
    Row(
        modifier = Modifier
            .clip(NxShapes.card)
            .background(accent.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(accent))
        Spacer(Modifier.width(7.dp))
        NxText(
            text = if (online) s.text("profileStatusOnline") else s.text("profileStatusOffline"),
            style = NxType.bodySmall,
            color = accent,
        )
    }
}

@Composable
private fun BalanceCard(balance: Int, modifier: Modifier = Modifier) {
    val s = strings(ProfilePageModule.ID)
    Row(
        modifier = modifier
            .clip(NxShapes.card)
            .background(NxColor.page.copy(alpha = 0.4f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically) {
            Symbol(NxIcon.Star, s.text("profileBalance"), tint = Color(0xFFFFD700), fill = 1f, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            NxText(s.text("profileBalance"), color = NxInk.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        // One line, never wrapped: the figure and its coin broke apart when the card was narrow.
        NxText(
            text = "$balance ⛃",
            style = NxType.titleMedium,
            fontWeight = FontWeight.Bold,
            color = NxInk.main,
            maxLines = 1,
            softWrap = false,
        )
    }
}
