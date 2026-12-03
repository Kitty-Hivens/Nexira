package hivens.background.page

import androidx.compose.runtime.Composable
import hivens.i18n.api.strings
import hivens.widget.model.Widget

@Widget(id = "bg.fx.darken", displayName = "widget.bg.fx.darken", needs = ["background.settings", "background.update"])
@Composable
fun BgFxDarkenWidget() {
    val s = strings(BackgroundPageModule.ID)
    BgSlider(
        label  = s.text("backgroundDarken"),
        range  = 0f..0.9f,
        read   = { darkenAmount },
        format = { "%.0f%%".format(it * 100) },
        write  = { copy(darkenAmount = it) },
    )
}
