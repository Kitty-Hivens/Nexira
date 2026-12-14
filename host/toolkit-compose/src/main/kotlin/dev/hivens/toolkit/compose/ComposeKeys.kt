package dev.hivens.toolkit.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerButton as ComposeButton
import androidx.compose.ui.input.pointer.PointerIcon
import dev.hivens.cursor.api.CursorShape
import dev.hivens.cursor.compose.shapeOf
import dev.hivens.platform.api.PlatformKey
import dev.hivens.platform.api.PointerButton

/**
 * The platform's vocabulary in Compose's words. Pure and total, so it is read in a test rather than against a window.
 *
 * Apart from the file that holds Compose's internals, this is all `toolkit-compose` is: two tables. Keeping them here
 * is what lets the internals live in one small file that a Compose bump breaks loudly and alone.
 */
internal fun composeKey(key: PlatformKey): Key = when (key) {
    PlatformKey.Enter -> Key.Enter
    PlatformKey.Escape -> Key.Escape
    PlatformKey.Backspace -> Key.Backspace
    PlatformKey.Delete -> Key.Delete
    PlatformKey.Tab -> Key.Tab
    PlatformKey.Space -> Key.Spacebar
    PlatformKey.Left -> Key.DirectionLeft
    PlatformKey.Right -> Key.DirectionRight
    PlatformKey.Up -> Key.DirectionUp
    PlatformKey.Down -> Key.DirectionDown
    PlatformKey.Home -> Key.MoveHome
    PlatformKey.End -> Key.MoveEnd
    PlatformKey.PageUp -> Key.PageUp
    PlatformKey.PageDown -> Key.PageDown
    PlatformKey.Insert -> Key.Insert
    PlatformKey.F1 -> Key.F1
    PlatformKey.F2 -> Key.F2
    PlatformKey.F3 -> Key.F3
    PlatformKey.F4 -> Key.F4
    PlatformKey.F5 -> Key.F5
    PlatformKey.F6 -> Key.F6
    PlatformKey.F7 -> Key.F7
    PlatformKey.F8 -> Key.F8
    PlatformKey.F9 -> Key.F9
    PlatformKey.F10 -> Key.F10
    PlatformKey.F11 -> Key.F11
    PlatformKey.F12 -> Key.F12
    PlatformKey.A -> Key.A
    PlatformKey.B -> Key.B
    PlatformKey.C -> Key.C
    PlatformKey.D -> Key.D
    PlatformKey.E -> Key.E
    PlatformKey.F -> Key.F
    PlatformKey.G -> Key.G
    PlatformKey.H -> Key.H
    PlatformKey.I -> Key.I
    PlatformKey.J -> Key.J
    PlatformKey.K -> Key.K
    PlatformKey.L -> Key.L
    PlatformKey.M -> Key.M
    PlatformKey.N -> Key.N
    PlatformKey.O -> Key.O
    PlatformKey.P -> Key.P
    PlatformKey.Q -> Key.Q
    PlatformKey.R -> Key.R
    PlatformKey.S -> Key.S
    PlatformKey.T -> Key.T
    PlatformKey.U -> Key.U
    PlatformKey.V -> Key.V
    PlatformKey.W -> Key.W
    PlatformKey.X -> Key.X
    PlatformKey.Y -> Key.Y
    PlatformKey.Z -> Key.Z
    PlatformKey.Digit0 -> Key.Zero
    PlatformKey.Digit1 -> Key.One
    PlatformKey.Digit2 -> Key.Two
    PlatformKey.Digit3 -> Key.Three
    PlatformKey.Digit4 -> Key.Four
    PlatformKey.Digit5 -> Key.Five
    PlatformKey.Digit6 -> Key.Six
    PlatformKey.Digit7 -> Key.Seven
    PlatformKey.Digit8 -> Key.Eight
    PlatformKey.Digit9 -> Key.Nine
    PlatformKey.Minus -> Key.Minus
    PlatformKey.Equals -> Key.Equals
    PlatformKey.LeftBracket -> Key.LeftBracket
    PlatformKey.RightBracket -> Key.RightBracket
    PlatformKey.Backslash -> Key.Backslash
    PlatformKey.Semicolon -> Key.Semicolon
    PlatformKey.Quote -> Key.Apostrophe
    PlatformKey.Comma -> Key.Comma
    PlatformKey.Period -> Key.Period
    PlatformKey.Slash -> Key.Slash
    PlatformKey.Grave -> Key.Grave
    // The modifier keys arrive as the left one, because the platform says which key was pressed and not which side
    // of the keyboard it sits on. Compose reads the side only to draw a keymap, and nothing here draws one.
    PlatformKey.Shift -> Key.ShiftLeft
    PlatformKey.Control -> Key.CtrlLeft
    PlatformKey.Alt -> Key.AltLeft
    PlatformKey.Meta -> Key.MetaLeft
    PlatformKey.CapsLock -> Key.CapsLock
    PlatformKey.Unknown -> Key.Unknown
}

internal fun composeButton(button: PointerButton): ComposeButton = when (button) {
    PointerButton.Primary -> ComposeButton.Primary
    PointerButton.Secondary -> ComposeButton.Secondary
    PointerButton.Middle -> ComposeButton.Tertiary
    PointerButton.Back -> ComposeButton.Back
    PointerButton.Forward -> ComposeButton.Forward
}

/**
 * What Compose asks the pointer to look like, in the words the cursor contract uses.
 *
 * Two kinds of pointer arrive here and they are read differently. One carries the shape it means, which is what the
 * look's cursor axis and everything that asks the contract hand over, and it is read straight off. The other is one of
 * Compose's own four, which a widget takes without asking anybody, and those are matched as the values they are.
 *
 * Anything else is a pointer somebody built out of a picture, and it falls through to the default deliberately: there
 * is no meaning in a picture to ask the system for, and a launcher that handed the picture to the system would be a
 * launcher overriding the cursor theme the person chose.
 *
 * It used to read the KIND of the AWT cursor inside the pointer, because that is what Compose's own wrapper is on this
 * platform. That vocabulary cannot carry the question: AWT has no kind for a refusal and none for progress, which are
 * two of the twelve shapes the contract has, so the two pointers a drag most needs could not be asked for at all.
 */
internal fun cursorShape(icon: PointerIcon): CursorShape = shapeOf(icon) ?: COMPOSE_OWN[icon] ?: CursorShape.Default

/**
 * Compose's own four, by the values they are rather than by what is inside them.
 *
 * They are AWT cursors in a wrapper here, and comparing against the value itself says nothing about that and keeps
 * no AWT type in this file. A text field reaches for [PointerIcon.Text] on its own, so this table is what makes the
 * bar appear over one without every field in the launcher being told to ask the look.
 */
private val COMPOSE_OWN: Map<PointerIcon, CursorShape> = mapOf(
    PointerIcon.Default to CursorShape.Default,
    PointerIcon.Hand to CursorShape.Pointer,
    PointerIcon.Text to CursorShape.Text,
    PointerIcon.Crosshair to CursorShape.Crosshair,
)
