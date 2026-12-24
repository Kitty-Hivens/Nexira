package dev.hivens.ui.nx

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import dev.hivens.look.sound.api.SoundRole
import dev.hivens.look.sound.api.rememberSounds

/** Sounds what is being drawn as something that opened, and as it goes, closed. */
@Composable
internal fun OpeningSound() {
    val sounds = rememberSounds()
    DisposableEffect(Unit) {
        sounds.play(SoundRole.Open)
        onDispose { sounds.play(SoundRole.Close) }
    }
}
