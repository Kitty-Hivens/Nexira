package hivens.background.page

import androidx.compose.runtime.Composable
import hivens.i18n.api.strings
import hivens.ui.icons.NxIcon
import hivens.ui.nx.NxToggle
import hivens.widget.model.Widget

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
