package dev.hivens.profile.page

import dev.hivens.accounts.nx.DeviceCodePanel
import dev.hivens.accounts.nx.LoginPanel
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.ProviderView
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.press.IconButton
import dev.hivens.system.api.SystemKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.widget.model.Widget
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor

// Signing in to the page's provider (slot "signin"), by the way it signs a person in:
// a name and a password, or a code. A sign-in that works signs the launcher in, as the
// face the accounts give, and the page goes on to the account.
@Widget(
    id = "profile.signin",
    displayName = "widget.profile.signin",
    removable = false,
    needs = [
        "app.state", "accounts.providers", "accounts.signIns", "accounts.remember", "accounts.remember.set",
        "auth.signIn.password", "auth.signIn.deviceCode", "auth.signIn.code", "auth.signIn.cancel",
    ],
)
@Composable
fun ProfileSignInSectionWidget() {
    val provider = shownProvider() ?: return
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.widthIn(max = 520.dp).padding(top = 4.dp)) {
            // What was typed for one provider is not another's.
            key(provider.key) {
                when (provider.kind) {
                    ProviderView.PASSWORD -> LoginPanel(provider)
                    ProviderView.DEVICE_CODE -> DeviceCodePanel(provider)
                }
            }
        }
    }
}

@Composable
internal fun UuidCard(uuid: String) {
    val copyText = rememberScopedCommand(SystemKeys.CopyText)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(NxShapes.card)
            .background(NxColor.page.copy(alpha = 0.4f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            NxText("UUID", style = NxType.labelSmall, color = NxInk.quiet)
            Spacer(Modifier.height(2.dp))
            NxText(
                text = dashedUuid(uuid),
                style = NxType.bodyMedium,
                fontFamily = NxType.mono,
                color = NxInk.main,
            )
        }
        IconButton(onClick = { copyText?.invoke(uuid) }, enabled = copyText != null) {
            Symbol(NxIcon.ContentCopy, "UUID", tint = NxInk.quiet)
        }
    }
}

// Dashes a 32-char hex UUID into 8-4-4-4-12; passes anything else through.
private fun dashedUuid(uuid: String): String =
    if (uuid.length == 32 && uuid.all { it.isLetterOrDigit() }) {
        "${uuid.substring(0, 8)}-${uuid.substring(8, 12)}-${uuid.substring(12, 16)}-" +
            "${uuid.substring(16, 20)}-${uuid.substring(20)}"
    } else {
        uuid
    }
