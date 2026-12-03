package dev.hivens.background.page

import androidx.compose.runtime.Composable
import dev.hivens.i18n.api.strings
import dev.hivens.widget.model.Widget

@Widget(id = "bg.fx.animspeed", displayName = "widget.bg.fx.animspeed", needs = ["background.settings", "background.update"])
@Composable
fun BgFxAnimSpeedWidget() {
    val s = strings(BackgroundPageModule.ID)
    BgSlider(
        label  = s.text("backgroundAnimationSpeed"),
        range  = 0.25f..4f,
        read   = { animationSpeedMultiplier },
        format = { "%.2fx".format(it) },
        write  = { copy(animationSpeedMultiplier = it) },
    )
}
