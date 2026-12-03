package hivens.background.page

import androidx.compose.runtime.Composable
import hivens.i18n.api.strings
import hivens.widget.model.Widget

@Widget(id = "bg.position.x", displayName = "widget.bg.position.x", needs = ["background.settings", "background.update"])
@Composable
fun BgPositionXWidget() {
    val s = strings(BackgroundPageModule.ID)
    BgSlider(
        label  = s.text("backgroundAlignX"),
        range  = 0f..1f,
        read   = { alignX },
        format = { "%.2f".format(it) },
        write  = { copy(alignX = it) },
    )
}
