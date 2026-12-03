package dev.hivens.pixel.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import dev.hivens.look.sound.api.SoundRole
import dev.hivens.look.sound.api.rememberSound

/** The look's sound of [role], kept current for a handler that was set going before the look changed. */
@Composable
fun soundOf(role: SoundRole): State<(pan: Float) -> Unit> = rememberUpdatedState(rememberSound(role))

/** The look's hover sound, each time [hovered] turns true. */
@Composable
fun HoverSound(hovered: Boolean) {
    val hover = rememberSound(SoundRole.Hover)
    LaunchedEffect(hovered) { if (hovered) hover(0f) }
}
