package dev.hivens.background.page

import androidx.compose.runtime.Composable
import dev.hivens.i18n.api.strings
import dev.hivens.widget.model.Widget

@Widget(id = "bg.fx.vignette", displayName = "widget.bg.fx.vignette", needs = ["background.settings", "background.update"])
@Composable
fun BgFxVignetteWidget() {
    val s = strings(BackgroundPageModule.ID)
    BgSlider(
        label  = s.text("backgroundVignette"),
        range  = 0f..1f,
        read   = { vignetteIntensity },
        format = { "%.0f%%".format(it * 100) },
        write  = { copy(vignetteIntensity = it) },
    )
}
