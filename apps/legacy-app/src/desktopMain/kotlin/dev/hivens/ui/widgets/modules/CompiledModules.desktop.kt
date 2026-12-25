package dev.hivens.ui.widgets.modules

import dev.hivens.app.files.AppFilesModule
import dev.hivens.audio.libsound.AudioLibsoundModule
import dev.hivens.backgrounds.skinema.BackgroundsSkinemaModule
import dev.hivens.filepicker.FilePickerModule
import dev.hivens.media.session.MediaSessionModule
import dev.hivens.module.api.CompiledModule
import dev.hivens.playback.skinema.PlaybackSkinemaModule
import dev.hivens.video.fetch.ytdlp.VideoFetchYtDlpModule
import dev.hivens.video.skinema.VideoSkinemaModule

/**
 * The desktop's own: libsound has no Android backend, so its provider of the audio contract is carried here with what
 * plays through it and what shows it to the desktop, and
 * where the files are and which of them the person picks is asked of the system by each kind of system in its own way.
 */
internal actual val PlatformModules: List<CompiledModule> = listOf(
    AudioLibsoundModule, PlaybackSkinemaModule, VideoSkinemaModule, VideoFetchYtDlpModule, BackgroundsSkinemaModule, MediaSessionModule, AppFilesModule, FilePickerModule,
)
