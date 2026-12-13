package dev.hivens.ui.widgets.modules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import dev.hivens.module.api.ModuleValues
import dev.hivens.widget.api.ScreenEffectState
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.widgets.modules.WidgetModules.Contributed
import dev.hivens.widget.api.ScreenEffect

/**
 * Draws [content] through every screen effect the person has switched on, or plainly when none is,
 * or when the module that carried it is off or gone.
 *
 * [settings] is what the person set, by [Contributed.scope]. Effects that are on are drawn one
 * inside the next in the order the modules load: the first is outermost, so it bends what the
 * others drew.
 *
 * The content is one movable composition, so switching an effect on or off moves it between being
 * drawn bare and being drawn by the effects without recomposing it from nothing: the screen the
 * person is on, what they typed, the open panels all stay.
 *
 * An effect that moves is told to hold still where the look holds ambient movement still
 * ([Motion.drift]), the way the particles and the skin's spin are.
 */
@Composable
fun ScreenEffectHost(
    effects: List<Contributed<ScreenEffect>>,
    settings: Map<String, Map<String, String>>,
    content: @Composable () -> Unit,
) {
    val still = Motion.drift == null
    val latest by rememberUpdatedState(content)
    val shown = remember { movableContentOf { latest() } }
    val on = effects.filter { settings[it.scope]?.get(WidgetModules.EFFECT_ENABLED)?.toBooleanStrictOrNull() == true }
    Layer(on, 0, settings, still, shown)
}

@Composable
private fun Layer(
    on: List<Contributed<ScreenEffect>>,
    index: Int,
    settings: Map<String, Map<String, String>>,
    still: Boolean,
    inner: @Composable () -> Unit,
) {
    val entry = on.getOrNull(index)
    if (entry == null) {
        inner()
        return
    }
    // Keyed by what the effect is, so one switched on or off in the middle leaves the others' state alone.
    key(entry.scope) {
        val state = ScreenEffectState(ModuleValues(entry.item.settings, settings[entry.scope].orEmpty()), still)
        entry.item.Apply(state) { Layer(on, index + 1, settings, still, inner) }
    }
}
