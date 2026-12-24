package dev.hivens.decor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import dev.hivens.decor.api.ScreenEffect
import dev.hivens.decor.api.ScreenEffectState
import dev.hivens.module.api.ModuleValues
import dev.hivens.module.api.TakenContribution
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.theme.Motion
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

/**
 * Draws its slot through every effect the person switched on. A document that wants the whole interface looked through
 * puts everything in it, and one that leaves it out has no effect drawn.
 */
@Widget(id = "effects.screen", displayName = "widget.effects.screen", enter = "none", slots = ["content"])
@Composable
fun ScreenEffectsWidget(instance: WidgetInstance) {
    val effects = rememberScopedSource(DecorKeys.Effects).valueOrNull().orEmpty()
    val settings = rememberScopedSource(DecorKeys.Settings).valueOrNull() ?: DecorSettings()
    ThroughEffects(effects, settings) { SlotRenderer(instance, SlotId("content"), Modifier.fillMaxSize()) }
}

/**
 * Draws [content] through those of [effects] that are on by [settings], one inside the next, the first outermost, so it
 * bends what the others drew.
 *
 * The content is one movable composition, so switching an effect does not compose it from nothing: the page the person is
 * on and what they typed stay. An effect that moves is told to hold still where the look holds ambient movement still.
 */
@Composable
internal fun ThroughEffects(effects: List<TakenContribution<ScreenEffect>>, settings: DecorSettings, content: @Composable () -> Unit) {
    val still = Motion.drift == null
    val latest by rememberUpdatedState(content)
    val shown = remember { movableContentOf { latest() } }
    Layer(effects.filter { settings.isOn(it.effectId) }, 0, settings, still, shown)
}

@Composable
private fun Layer(on: List<TakenContribution<ScreenEffect>>, index: Int, settings: DecorSettings, still: Boolean, inner: @Composable () -> Unit) {
    val taken = on.getOrNull(index)
    if (taken == null) {
        inner()
        return
    }
    // Keyed by what the effect is, so one switched in the middle leaves the others' state alone.
    key(taken.effectId) {
        val state = ScreenEffectState(ModuleValues(taken.item.settings, settings.of(taken.effectId)), still)
        taken.item.Apply(state) { Layer(on, index + 1, settings, still, inner) }
    }
}
