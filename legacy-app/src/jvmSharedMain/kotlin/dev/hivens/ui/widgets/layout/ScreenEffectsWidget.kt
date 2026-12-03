package dev.hivens.ui.widgets.layout

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import dev.hivens.ui.widgets.modules.ScreenEffectHost
import dev.hivens.ui.widgets.Sources
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull

/**
 * Draws its slot through every screen effect the person switched on, the way an effect is drawn: handed what stands in
 * the slot and drawing it in its place, distorted or recoloured. A document that wants the whole interface looked through
 * puts everything in it, and one that does not leaves it out and has no effect drawn at all. Takes all the room it is
 * given and lays out its slot by the slot's own arrangement.
 */
@Widget(id = "effects.screen", displayName = "widget.effects.screen", enter = "none", slots = ["content"])
@Composable
fun ScreenEffectsWidget(instance: WidgetInstance) {
    val modules = rememberScopedSource(Sources.ScreenEffects).valueOrNull()
    val effects = modules?.state?.collectAsState()?.value?.effects.orEmpty()
    val settings = modules?.settings?.collectAsState()?.value.orEmpty()
    ScreenEffectHost(effects = effects, settings = settings) {
        SlotRenderer(instance, SlotId("content"), Modifier.fillMaxSize())
    }
}
