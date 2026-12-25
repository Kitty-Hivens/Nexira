package dev.hivens.ui.widgets.modules

import dev.hivens.backgrounds.skinema.BackgroundsSkinemaModule
import dev.hivens.backgrounds.tilt.BackgroundsTiltModule
import dev.hivens.filepicker.android.FilePickerAndroidModule
import dev.hivens.module.api.CompiledModule
import dev.hivens.playback.media3.PlaybackMedia3Module
import dev.hivens.video.skinema.VideoSkinemaModule

/**
 * The phone's own picker of files, its own engine of playback, and what moves the wallpaper there. Nothing answers the audio contract here, so it finds its empty output and every decoder plays on the line
 * it opens for itself, which is what a module that uses the contract is written to do.
 */
internal actual val PlatformModules: List<CompiledModule> = listOf(
    FilePickerAndroidModule, PlaybackMedia3Module, VideoSkinemaModule, BackgroundsSkinemaModule, BackgroundsTiltModule,
)
