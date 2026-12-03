package hivens.background.page

import androidx.compose.runtime.Composable
import hivens.i18n.api.strings
import hivens.widget.model.Widget

@Widget(id = "bg.fx.parallax", displayName = "widget.bg.fx.parallax", needs = ["background.settings", "background.update"])
@Composable
fun BgFxParallaxWidget() {
    val s = strings(BackgroundPageModule.ID)
    BgSlider(
        label  = s.text("backgroundParallax"),
        range  = 0f..1f,
        read   = { parallaxIntensity },
        format = { "%.0f%%".format(it * 100) },
        write  = { copy(parallaxIntensity = it) },
    )
}
