package dev.hivens.accounts.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.ProviderView
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes

/** The providers there is a form for here. A form is its provider's own, so another one that takes a password too has none. */
internal fun ways(providers: List<ProviderView>): List<ProviderView> =
    providers.filter { (it.key == AccountKeys.SMARTYCRAFT && it.kind == ProviderView.PASSWORD) || (it.key == AccountKeys.MICROSOFT && it.kind == ProviderView.DEVICE_CODE) }

/** Signing in: the providers as tiles that say what each asks for, and the form of the [open] one. [onSecret] tells whether a password is being typed. */
@Composable
internal fun SignInStep(offered: List<ProviderView>, open: ProviderView, login: MutableState<String>, onPick: (String) -> Unit, onGiveUp: () -> Unit, onSecret: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(CARD_EDGE), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (offered.size > 1) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            offered.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { Way(it, chosen = it.key == open.key, Modifier.weight(1f)) { onPick(it.key) } }
                }
            }
        }
        if (open.kind == ProviderView.PASSWORD) LoginPanel(inCard = true, login = login, onGiveUp = onGiveUp, onSecret = onSecret)
        else MicrosoftSignInButton(onGiveUp = onGiveUp)
    }
}

@Composable
private fun Way(provider: ProviderView, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val s = strings(AccountsNxModule.ID)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val byPassword = provider.kind == ProviderView.PASSWORD
    val plate = if (chosen) NxColor.wash(NxColor.lead(), 0.26f) else NxColor.wash(NxInk.main, if (hovered) 0.15f else 0.09f)
    Row(
        modifier.height(76.dp).clip(NxShapes.card).background(plate).hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, enabled = !chosen, role = Role.Tab, onClick = onClick)
            .semantics { selected = chosen }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Symbol(if (byPassword) NxIcon.Lock else IconKey.named("devices"), contentDescription = null, tint = if (chosen) NxColor.lead() else NxInk.quiet, size = 26.dp, fill = if (chosen) 1f else 0f)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            NxText(provider.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = NxInk.main, maxLines = 1, overflow = TextOverflow.Ellipsis)
            NxText(s.text(if (byPassword) "accountsByPassword" else "accountsByCode"), fontSize = 13.sp, color = NxInk.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
