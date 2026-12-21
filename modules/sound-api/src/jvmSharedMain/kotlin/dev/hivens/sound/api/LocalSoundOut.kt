package dev.hivens.sound.api

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf

/** The output the composition plays its sounds through, [SoundOut.Silent] where none is provided. */
val LocalSoundOut: ProvidableCompositionLocal<SoundOut> = staticCompositionLocalOf { SoundOut.Silent }
