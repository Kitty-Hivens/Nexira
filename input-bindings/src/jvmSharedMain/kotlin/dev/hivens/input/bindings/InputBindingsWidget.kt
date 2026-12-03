package dev.hivens.input.bindings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import dev.hivens.widget.api.InputEvent
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.WindowKeys
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One thing a person can do and the command it fires. [input] is a key with the modifiers held, `ctrl+shift+z` or
 * `f9`, a pointer's thumb button, `mouse.back` or `mouse.forward`, a press nothing under the pointer took,
 * `mouse.primary`, `mouse.secondary` or `mouse.middle`, or the system's back, `back`. [command] is the id of a
 * command that carries nothing, fired at the level it lives at. Left alone while a modal holds the window, where what
 * the command acts on is behind it, unless [overModal].
 */
@Serializable
data class InputBinding(
    val input: String = "",
    val command: String = "",
    @SerialName("over_modal") val overModal: Boolean = false,
)

@Serializable
data class InputBindingsProps(
    val bindings: List<InputBinding> = emptyList(),
)

/**
 * The document's own say over what the person's keys, buttons and the system's back do in the window: each binding fires
 * its command. It takes what nothing focused took and the window did not close anything with, the newest of the
 * window's takers first. Draws nothing.
 *
 * A key fires as it is let go, so a held key does not fire again with every repeat, and both its press and its release
 * are taken, so the half of it that does not fire never reaches anything else. What has no command answering it now is
 * left to whoever else takes input: an editor's undo, say, answered only while the editor is open.
 */
@Widget(
    id          = "input.bindings",
    displayName = "widget.input.bindings",
    enter       = "none",
    propsClass  = InputBindingsProps::class,
    needs       = ["window.input"],
)
@Composable
fun InputBindingsWidget(instance: WidgetInstance) {
    val props = instance.rememberProps<InputBindingsProps>()
    val input = rememberScopedSource(WindowKeys.Input).valueOrNull() ?: return
    val scope = LocalScope.current ?: return
    val parsed = remember(props.bindings) { props.bindings.mapNotNull(Bound::of) }
    val bindings by rememberUpdatedState(parsed)
    DisposableEffect(input, scope) {
        val handle = input.take { event -> fire(event, bindings, scope) }
        onDispose { handle.close() }
    }
}

/** Fires the command of the first of [bindings] that [event] matches and [scope] answers, and says whether one did. */
internal fun fire(event: InputEvent, bindings: List<Bound>, scope: WidgetScope): Boolean {
    val bound = bindings.firstOrNull { it.matches(event) } ?: return false
    if (event.modal && !bound.overModal) return false
    val command = scope.commandOf(bound.command) ?: return false
    // A key fires on release, and its press is taken too, so the other half goes nowhere else.
    if (event !is InputEvent.Key || !event.down) command.run(Unit)
    return true
}

/** The command [id] that carries nothing, at the level its declaration names, or where none does at the nearest one that answers it. */
private fun WidgetScope.commandOf(id: String) =
    (declarationOf(id)?.level?.let(::listOf) ?: SEARCHED).firstNotNullOfOrNull { level -> findCommand(CommandKey<Unit>(id, level)) }

private val SEARCHED = listOf(ScopeLevel.Page, ScopeLevel.Composition, ScopeLevel.Window, ScopeLevel.App)

/** A binding read: what it matches and what it fires. */
internal class Bound private constructor(
    private val key: String?,
    private val ctrl: Boolean,
    private val shift: Boolean,
    private val alt: Boolean,
    private val meta: Boolean,
    private val button: String?,
    private val back: Boolean,
    val command: String,
    val overModal: Boolean,
) {
    fun matches(event: InputEvent): Boolean = when (event) {
        is InputEvent.Key -> key == event.name && ctrl == event.ctrl && shift == event.shift && alt == event.alt && meta == event.meta
        is InputEvent.Button -> button == event.name
        is InputEvent.Back -> back
    }

    companion object {
        /** [binding] read, or null where its input names nothing or it names no command. */
        fun of(binding: InputBinding): Bound? {
            val text = binding.input.trim().lowercase()
            if (text.isEmpty() || binding.command.isBlank()) return null
            fun bound(key: String? = null, mods: Set<String> = emptySet(), button: String? = null, back: Boolean = false) =
                Bound(key, "ctrl" in mods, "shift" in mods, "alt" in mods, "meta" in mods, button, back, binding.command, binding.overModal)
            if (text == "back") return bound(back = true)
            if (text.startsWith("mouse.")) return bound(button = text.removePrefix("mouse.").takeIf { it.isNotEmpty() } ?: return null)
            val parts = text.split('+').map { it.trim() }
            val key = parts.last().takeIf { it.isNotEmpty() } ?: return null
            val mods = parts.dropLast(1).toSet()
            if (!MODIFIERS.containsAll(mods)) return null
            return bound(key = key, mods = mods)
        }

        private val MODIFIERS = setOf("ctrl", "shift", "alt", "meta")
    }
}
