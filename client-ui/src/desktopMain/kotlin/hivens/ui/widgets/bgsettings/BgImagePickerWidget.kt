package hivens.ui.widgets.bgsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import hivens.ui.background.BackgroundManager
import hivens.ui.background.BackgroundMediaKind
import hivens.ui.background.BackgroundOptimizer
import hivens.ui.background.backgroundMediaKind
import hivens.ui.background.physicalScreenHeight
import hivens.ui.i18n.nexiraStrings
import hivens.ui.icons.NxIcon
import hivens.ui.nx.NxButton
import hivens.ui.nx.NxButtonStyle
import hivens.ui.nx.NxIconButton
import hivens.widget.api.FileRequest
import hivens.widget.api.WindowKeys
import hivens.widget.api.pickFiles
import hivens.widget.api.rememberScopedCommand
import hivens.widget.model.Widget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.File
import java.nio.file.Path
import hivens.ui.theme.NxInk
import hivens.ui.theme.NxColor
import hivens.ui.theme.Status

@Widget(id = "bg.image.picker", displayName = "widget.bg.image.picker", needs = ["background.settings", "background.update", "window.pick.files"])
@Composable
fun BgImagePickerWidget() {
    val bg = rememberBgSettings() ?: return
    val s = nexiraStrings()
    val settings = bg.value
    val scope = rememberCoroutineScope()
    // Process singleton: a transcode runs in the app scope and outlives this screen,
    // so the handle to it has to outlive the screen as well.
    val optimizer = koinInject<BackgroundOptimizer>()
    // Where a picked wallpaper is finished: the app's scope and the shell's own copy
    // of the settings, because both outlive this screen and the transcode does too.
    val appScope = koinInject<CoroutineScope>()
    val backgrounds = koinInject<BackgroundManager>()
    // Downscale target: the monitor's physical pixel height, so a 4K source becomes a
    // display-res wallpaper once and stays crisp at any window size up to the screen.
    val targetHeight = remember { physicalScreenHeight() }
    // Read off the optimizer, not off local state: leaving the screen mid-transcode and
    // coming back used to show an idle picker over work that was still running.
    val optimizing by optimizer.optimizing.collectAsState()
    val pick = rememberScopedCommand(WindowKeys.PickFiles) ?: return

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(s.text("backgroundSectionImage"))
        Row(
            modifier              = Modifier.fillMaxWidth(),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NxButton(
                label    = s.text("backgroundPickButton"),
                icon     = NxIcon.Image,
                style    = NxButtonStyle.Secondary,
                enabled  = optimizing == null,
                modifier = Modifier.weight(1f),
                onClick  = {
                    scope.launch {
                        // What the dialog offers, not what the launcher accepts: the
                        // decoders decide that (see backgroundMediaKind), and between
                        // them they read far more than a native file dialog should
                        // list. A container missing from here plays if it is picked
                        // some other way.
                        val request = FileRequest(
                            title      = s.text("backgroundPickFile"),
                            extensions = listOf(
                                "png", "apng", "jpg", "jpeg", "webp", "bmp", "gif", "avif", "heic", "heif",
                                "ico", "tif", "tiff",
                                "mp4", "m4v", "mov", "webm", "mkv", "ogv", "avi", "mpg", "mpeg", "ts",
                                "m2ts", "mts", "wmv", "asf", "flv", "3gp", "vob", "y4m",
                            ),
                        )
                        val picked = pickFiles(pick, request).getOrNull()?.firstOrNull()?.path ?: return@launch
                        // Not on this scope: leaving the screen cancels it, and a wait
                        // for a transcode cancelled that way read as the user's own
                        // cancel. The transcode finished into the cache, the wallpaper
                        // was never set, and the next change swept the file away.
                        appScope.launch {
                            applyWallpaper(picked, targetHeight, optimizer, backgrounds)
                        }
                    }
                },
            )
            if (optimizing != null) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = NxColor.lead())
                NxIconButton(
                    NxIcon.Close, s.text("backgroundCancelOptimize"),
                    onClick = { optimizer.cancel() },
                    tint    = NxColor.status(Status.Error),
                )
            } else if (settings.imagePath != null) {
                NxIconButton(
                    NxIcon.Delete, null,
                    onClick = {
                        bg.update { copy(imagePath = null, enabled = false) }
                        optimizer.evictUnused(keep = null)
                    },
                    tint    = NxColor.status(Status.Error),
                )
            }
        }
        if (settings.imagePath != null) {
            Text(
                text  = settings.imagePath.substringAfterLast("/").substringAfterLast("\\"),
                style = MaterialTheme.typography.labelSmall,
                color = NxInk.quiet.copy(alpha = 0.5f),
            )
        }
    }
}

/**
 * Sets [picked] as the wallpaper, downscaled first when it is time-based media
 * taller than the screen.
 *
 * Video, GIF and animated PNG/WebP taller than the screen are transcoded down once
 * and cached; optimize() returns the source untouched in every other case. Stills
 * fall through to the load-time image cache instead.
 */
private suspend fun applyWallpaper(
    picked: String,
    targetHeight: Int,
    optimizer: BackgroundOptimizer,
    backgrounds: BackgroundManager,
) {
    val timeBased = withContext(Dispatchers.IO) {
        backgroundMediaKind(File(picked)) == BackgroundMediaKind.TimeBased
    }
    val resolved = if (timeBased && targetHeight > 0) {
        try {
            optimizer.optimize(Path.of(picked), targetHeight).toString()
        } catch (_: CancellationException) {
            // The user stopped the transcode, which is the one thing that cancels
            // it on this scope: leave the wallpaper as it was rather than setting
            // the oversized source they just declined to pay for.
            return
        } catch (_: Exception) {
            picked
        }
    } else {
        picked
    }
    backgrounds.update { it.copy(imagePath = resolved, enabled = true) }
    // The cache holds the wallpaper itself for video; everything else in it is a
    // transcode of a wallpaper that is no longer set.
    optimizer.evictUnused(keep = Path.of(resolved))
}
