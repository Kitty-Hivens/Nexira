package hivens.background.page

import androidx.compose.runtime.Composable
import hivens.i18n.api.strings
import hivens.widget.model.Widget

@Widget(id = "bg.fx.opacity", displayName = "widget.bg.fx.opacity", needs = ["background.settings", "background.update"])
@Composable
fun BgFxOpacityWidget() {
    val s = strings(BackgroundPageModule.ID)
    BgSlider(
        label  = s.text("backgroundOpacity"),
        range  = 0.1f..1f,
        read   = { opacity },
        format = { "%.0f%%".format(it * 100) },
        write  = { copy(opacity = it) },
    )
}
