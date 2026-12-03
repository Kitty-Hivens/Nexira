package hivens.background.page

import hivens.background.api.BackgroundKeys
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import hivens.background.api.BackgroundSettings
import hivens.ui.nx.DestructiveConfirmDialog
import hivens.i18n.api.strings
import hivens.ui.icons.NxIcon
import hivens.ui.nx.NxButton
import hivens.ui.nx.NxButtonStyle
import hivens.widget.api.rememberScopedCommand
import hivens.widget.model.Widget

@Widget(id = "bg.reset", displayName = "widget.bg.reset", needs = ["background.update"])
@Composable
fun BgResetWidget() {
    val update = rememberScopedCommand(BackgroundKeys.Update) ?: return
    val s = strings(BackgroundPageModule.ID)
    var confirming by remember { mutableStateOf(false) }

    NxButton(
        label    = s.text("backgroundReset"),
        icon     = NxIcon.RestartAlt,
        style    = NxButtonStyle.Secondary,
        onClick  = { confirming = true },
        modifier = Modifier.fillMaxWidth(),
    )

    if (confirming) {
        DestructiveConfirmDialog(
            title        = s.text("backgroundResetConfirmTitle"),
            body         = s.text("backgroundResetConfirmBody"),
            confirmLabel = s.text("backgroundReset"),
            dismissLabel = s.text("editorCancel"),
            onConfirm    = { update { BackgroundSettings() } },
            onDismiss    = { confirming = false },
        )
    }
}
