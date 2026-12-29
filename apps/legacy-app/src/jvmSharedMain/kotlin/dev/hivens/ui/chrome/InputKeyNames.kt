package dev.hivens.ui.chrome

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import dev.hivens.window.input.api.InputEvent

/** [event] as the window's input tells it, or null for a key it has no name for or an event that is no press or release. */
fun inputEventOf(event: KeyEvent, modal: Boolean): InputEvent.Key? {
    val down = when (event.type) {
        KeyEventType.KeyDown -> true
        KeyEventType.KeyUp -> false
        else -> return null
    }
    val name = inputKeyName(event.key) ?: return null
    return InputEvent.Key(
        name = name,
        down = down,
        ctrl = event.isCtrlPressed,
        shift = event.isShiftPressed,
        alt = event.isAltPressed,
        meta = event.isMetaPressed,
        modal = modal,
    )
}

/** The name [InputEvent.Key] gives [key], or null for one it does not name. */
internal fun inputKeyName(key: Key): String? = KeyNames[key]

private val KeyNames: Map<Key, String> = buildMap {
    val letters = listOf(
        Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M,
        Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z,
    )
    letters.forEachIndexed { at, key -> put(key, ('a' + at).toString()) }
    val digits = listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
    digits.forEachIndexed { at, key -> put(key, at.toString()) }
    val functions = listOf(Key.F1, Key.F2, Key.F3, Key.F4, Key.F5, Key.F6, Key.F7, Key.F8, Key.F9, Key.F10, Key.F11, Key.F12)
    functions.forEachIndexed { at, key -> put(key, "f${at + 1}") }
    put(Key.Escape, "escape")
    put(Key.Enter, "enter")
    put(Key.Tab, "tab")
    put(Key.Spacebar, "space")
    put(Key.Backspace, "backspace")
    put(Key.Delete, "delete")
    put(Key.Insert, "insert")
    put(Key.MoveHome, "home")
    put(Key.MoveEnd, "end")
    put(Key.PageUp, "pageup")
    put(Key.PageDown, "pagedown")
    put(Key.DirectionUp, "up")
    put(Key.DirectionDown, "down")
    put(Key.DirectionLeft, "left")
    put(Key.DirectionRight, "right")
}
