package dev.hivens.profile.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.i18n.api.strings
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.smartycraft.api.SmartyCraftApi
import dev.hivens.smartycraft.api.SmartyCraftKeys
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.widget.api.SystemKeys
import dev.hivens.widget.model.Widget

/** What the SmartyCraft account that is playing has to spend, with the way to top it up. Nothing for any other account. */
@Widget(id = "profile.balance", displayName = "widget.profile.balance", needs = ["app.state"])
@Composable
fun ProfileBalanceWidget() {
    val session = rememberSession()?.takeIf { it.providerKey == ProfileCategory.SmartyCraft.providerKey } ?: return
    val standing = rememberScopedSource(SmartyCraftKeys.Standings).valueOrNull()?.get(session.uuid) ?: return
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)
    val s = strings(ProfilePageModule.ID)
    Row(
        Modifier.fillMaxWidth().height(60.dp).clip(NxShapes.card).background(NxColor.wash(NxInk.main, 0.09f)).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Symbol(NxIcon.Star, contentDescription = null, tint = Color(0xFFFFD700), fill = 1f, size = 24.dp)
        NxText(s.text("profileBalance"), fontSize = 16.sp, color = NxInk.quiet)
        NxText(standing.balance.toString(), Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = NxInk.main)
        if (openUrl != null) NxButton(s.text("profileTopUp"), onClick = { openUrl(SmartyCraftApi.TOP_UP_URL) }, style = NxButtonStyle.Tertiary)
    }
}
