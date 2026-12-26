package dev.hivens.profile.page

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountRef
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import dev.hivens.i18n.api.strings
import dev.hivens.ui.press.clickable
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor

/** The session the composition is signed in as, null when nobody is or nothing says. */
@Composable
internal fun rememberSession(): SessionView? =
    (rememberScopedSource(AccountKeys.Session).valueOrNull() as? SessionState.SignedIn)?.session

/** The accounts of one provider to choose from, by name, and [chosen], the one that plays. */
internal class AccountChoice(val accounts: List<AccountView>, val chosen: AccountView)

/**
 * Which of the accounts of [provider] can play, or null where it has fewer than two and there is nothing to choose. The key
 * has the active account of a provider first of its own, and here they stand by name, so a choice moves no row.
 */
internal fun choiceOf(kept: List<AccountView>, provider: String): AccountChoice? {
    val own = kept.filter { it.providerKey == provider }
    if (own.size < 2) return null
    return AccountChoice(own.sortedBy { it.name.lowercase() }, own.first())
}

/** Which account of [provider] its packs are played as. */
@Composable
internal fun AccountPicker(provider: ProviderView, modifier: Modifier = Modifier) {
    val kept = rememberScopedSource(AccountKeys.Accounts).valueOrNull() ?: return
    val playAs = rememberScopedCommand(AccountKeys.PlayAs) ?: return
    val choice = choiceOf(kept, provider.key) ?: return
    val s = strings(ProfilePageModule.ID)

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        NxText(
            text     = s.text("accountPlayAs"),
            style    = NxType.labelSmall,
            color    = NxInk.quiet,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        choice.accounts.forEach { account ->
            AccountOption(account.name, chosen = account == choice.chosen) { playAs(AccountRef(account.providerKey, account.accountId)) }
        }
    }
}

@Composable
private fun AccountOption(label: String, chosen: Boolean, onClick: () -> Unit) {
    NxText(
        text       = label,
        style      = NxType.bodySmall,
        color      = if (chosen) NxColor.lead() else NxInk.quiet,
        fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
        maxLines   = 1,
        overflow   = TextOverflow.Ellipsis,
        modifier   = Modifier
            .fillMaxWidth()
            .clip(NxShapes.card)
            .background(
                if (chosen) NxColor.lead().copy(alpha = 0.12f)
                else NxColor.page.copy(alpha = 0f),
            )
            .clickable(onClick = onClick)
            .semantics { selected = chosen }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}
