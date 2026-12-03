package dev.hivens.background.page

import androidx.compose.runtime.Composable
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxToggle
import dev.hivens.widget.model.Widget

@Widget(id = "bg.enable.toggle", displayName = "widget.bg.enable.toggle", needs = ["background.settings", "background.update"])
@Composable
fun BgEnableToggleWidget() {
    val bg = rememberBgSettings() ?: return
    val s = strings(BackgroundPageModule.ID)
    val settings = bg.value

    NxToggle(
        label           = s.text("backgroundEnable"),
        checked         = settings.enabled,
        icon            = NxIcon.Wallpaper,
        onCheckedChange = { bg.update { copy(enabled = it) } },
    )
}
