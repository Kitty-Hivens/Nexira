package dev.hivens.toolkit.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerButton as ComposeButton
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
