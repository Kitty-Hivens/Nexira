package dev.hivens.ui.press

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type

/**
 * Hands [press] each key that goes down and that nothing inside took. True takes it.
 *
 * For a module that is one jar for the desktop and a phone, which cannot read a key event itself: what an event is made of
 * differs between the two.
 */
fun Modifier.onKeyDown(press: (Key) -> Boolean): Modifier = onKeyEvent { it.type == KeyEventType.KeyDown && press(it.key) }
