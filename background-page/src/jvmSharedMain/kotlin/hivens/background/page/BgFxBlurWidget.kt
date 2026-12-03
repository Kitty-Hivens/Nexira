package hivens.background.page

import androidx.compose.runtime.Composable
import hivens.i18n.api.strings
import hivens.widget.model.Widget

@Widget(id = "bg.fx.blur", displayName = "widget.bg.fx.blur", needs = ["background.settings", "background.update"])
@Composable
fun BgFxBlurWidget() {
    val s = strings(BackgroundPageModule.ID)
    BgSlider(
        label  = s.text("backgroundBlur"),
        range  = 0f..25f,
        read   = { blurRadius },
        format = { "%.0f px".format(it) },
        write  = { copy(blurRadius = it) },
    )
}
