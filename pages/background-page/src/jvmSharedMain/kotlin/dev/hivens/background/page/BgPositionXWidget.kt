package dev.hivens.background.page

import androidx.compose.runtime.Composable
import dev.hivens.i18n.api.strings
import dev.hivens.widget.model.Widget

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
