package dev.hivens.sound.api

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf

/** The output the composition plays its sounds through: the host's, and [SoundOut.Silent] outside any host. */
val LocalSoundOut: ProvidableCompositionLocal<SoundOut> = staticCompositionLocalOf { SoundOut.Silent }
