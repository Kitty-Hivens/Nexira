package dev.hivens.ui.background

import dev.hivens.background.api.BackgroundSettings
import dev.hivens.background.api.WallpaperIntake
import dev.hivens.services.SettingsChange
import dev.hivens.ui.diag.Screens
import dev.hivens.filepicker.api.PickedFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Path

/**
 * The desktop's intake: a picked file is set where it lies, copied into [copies] only where the system hands over no
 * path, and time-based media taller than the screen is transcoded down once by [optimizer], whose work [busy] and
 * [cancel] are, since a transcode outlives the screen that started it.
 */
class DesktopWallpaperIntake(
    private val optimizer: BackgroundOptimizer,
    private val change: (SettingsChange<BackgroundSettings>) -> Unit,
    private val copies: Path,
    private val scope: CoroutineScope,
) : WallpaperIntake {
    private val copying = MutableStateFlow(false)

    override val busy: StateFlow<Boolean> =
        combine(optimizer.optimizing, copying) { optimizing, copy -> optimizing != null || copy }
            .stateIn(scope, SharingStarted.Eagerly, optimizer.optimizing.value != null)

    override fun take(picked: PickedFile?) {
        if (picked == null) {
            change { it.copy(imagePath = null, enabled = false) }
            optimizer.evictUnused(keep = null)
            scope.launch(Dispatchers.IO) { dropOlderCopies(copies, keep = null) }
            return
        }
        scope.launch {
            val source = picked.path?.let(Path::of) ?: run {
                copying.value = true
                try {
                    withContext(Dispatchers.IO) { storeCopy(picked, copies) }
                } finally {
                    copying.value = false
                }
            }
            apply(source)
        }
    }

    override fun cancel() = optimizer.cancel()

    /**
     * Sets [picked] as the wallpaper, downscaled first when it is time-based media taller than the screen.
     *
     * Video, GIF and animated PNG/WebP taller than the screen are transcoded down once and cached, and optimize()
     * returns the source untouched in every other case. Stills fall through to the load-time image cache instead.
     */
    private suspend fun apply(picked: Path) {
        // The tallest screen in its own pixels, so a 4K source becomes a screen-sized wallpaper once and stays crisp at
        // any window size up to the screen. 0 before the host has read the screens, which skips the transcode.
        val targetHeight = Screens.tallestPixelHeight
        val timeBased = withContext(Dispatchers.IO) { backgroundMediaKind(File(picked.toString())) == BackgroundMediaKind.TimeBased }
        val resolved = if (timeBased && targetHeight > 0) {
            try {
                optimizer.optimize(picked, targetHeight)
            } catch (_: CancellationException) {
                // The person stopped the transcode, which is the one thing that cancels it: the wallpaper stays as it
                // was rather than set to the oversized source they declined to pay for.
                return
            } catch (_: Exception) {
                picked
            }
        } else {
            picked
        }
        change { it.copy(imagePath = resolved.toString(), enabled = true) }
        // The cache holds the wallpaper itself for video, and everything else in it is a transcode of a wallpaper that
        // is no longer set.
        optimizer.evictUnused(keep = resolved)
        withContext(Dispatchers.IO) { dropOlderCopies(copies, keep = resolved) }
    }
}
