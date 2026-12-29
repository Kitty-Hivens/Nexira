package dev.hivens.sound.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import dev.hivens.scope.LocalScope

/** The output the composition plays its sounds through, [SoundOut.found] where none is provided. */
val LocalSoundOut: ProvidableCompositionLocal<SoundOut> = staticCompositionLocalOf { SoundOut.found }

/**
 * The output to play through, asked each time something is about to be played: [SoundOut.Silent] while [SoundKeys.Heard] says
 * that nothing is, so nothing is made for it either. Reads no state in composition.
 */
@Composable
fun rememberSoundOut(): () -> SoundOut {
    val out = LocalSoundOut.current
    val scope = LocalScope.current
    return remember(out, scope) {
        { if (scope?.find(SoundKeys.Heard)?.state?.value == false) SoundOut.Silent else out }
    }
}
