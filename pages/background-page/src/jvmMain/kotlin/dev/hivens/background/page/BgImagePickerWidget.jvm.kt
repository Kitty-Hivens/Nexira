package dev.hivens.background.page

import dev.hivens.background.api.BackgroundKeys
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.filepicker.api.FileRequest
import dev.hivens.filepicker.api.FilePickerKeys
import dev.hivens.filepicker.api.pickFiles
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget
import kotlinx.coroutines.launch
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

@Widget(id = "bg.image.picker", displayName = "widget.bg.image.picker", needs = ["background.settings", "background.update", "background.wallpaper", "window.pick.files"])
@Composable
fun BgImagePickerWidget() {
    val bg = rememberBgSettings() ?: return
    val s = strings(BackgroundPageModule.ID)
    val settings = bg.value
    val scope = rememberCoroutineScope()
    // Where a picked wallpaper is finished, which outlives this screen, and so does a transcode it started.
    val intake = rememberScopedSource(BackgroundKeys.Wallpaper).valueOrNull() ?: return
    // Read off the intake, not off local state: leaving the screen mid-transcode and
    // coming back used to show an idle picker over work that was still running.
    val busy by intake.busy.collectAsState()
    val pick = rememberScopedCommand(FilePickerKeys.Pick) ?: return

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
                enabled  = !busy,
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
                        val picked = pickFiles(pick, request).getOrNull()?.firstOrNull() ?: return@launch
                        intake.take(picked)
                    }
                },
            )
            if (busy) {
                NxSpinner(Modifier.size(18.dp), strokeWidth = 2.dp, color = NxColor.lead())
                NxIconButton(
                    NxIcon.Close, s.text("backgroundCancelOptimize"),
                    onClick = { intake.cancel() },
                    tint    = NxColor.status(Status.Error),
                )
            } else if (settings.imagePath != null) {
                NxIconButton(
                    NxIcon.Delete, null,
                    onClick = { intake.take(null) },
                    tint    = NxColor.status(Status.Error),
                )
            }
        }
        val imagePath = settings.imagePath
        if (imagePath != null) {
            NxText(
                text  = imagePath.substringAfterLast("/").substringAfterLast("\\"),
                style = NxType.labelSmall,
                color = NxInk.quiet.copy(alpha = 0.5f),
            )
            WallpaperTroubleText()
        }
    }
}
