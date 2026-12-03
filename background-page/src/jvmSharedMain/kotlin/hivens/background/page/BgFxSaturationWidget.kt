package hivens.background.page

import androidx.compose.runtime.Composable
import hivens.i18n.api.strings
import hivens.widget.model.Widget

@Widget(id = "bg.fx.saturation", displayName = "widget.bg.fx.saturation", needs = ["background.settings", "background.update"])
@Composable
fun BgFxSaturationWidget() {
    val s = strings(BackgroundPageModule.ID)
    BgSlider(
        label  = s.text("backgroundSaturation"),
        range  = -1f..1f,
        read   = { saturation },
        format = { "%+.0f%%".format(it * 100) },
        write  = { copy(saturation = it) },
    )
}
