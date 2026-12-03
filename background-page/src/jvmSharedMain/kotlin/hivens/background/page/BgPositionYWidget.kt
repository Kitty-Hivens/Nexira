package hivens.background.page

import androidx.compose.runtime.Composable
import hivens.i18n.api.strings
import hivens.widget.model.Widget

@Widget(id = "bg.position.y", displayName = "widget.bg.position.y", needs = ["background.settings", "background.update"])
@Composable
fun BgPositionYWidget() {
    val s = strings(BackgroundPageModule.ID)
    BgSlider(
        label  = s.text("backgroundAlignY"),
        range  = 0f..1f,
        read   = { alignY },
        format = { "%.2f".format(it) },
        write  = { copy(alignY = it) },
    )
}
