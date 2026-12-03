package hivens.background.page

import hivens.background.api.BackgroundKeys
import hivens.ui.nx.NxText
import hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import hivens.i18n.api.strings
import hivens.ui.icons.NxIcon
import hivens.ui.nx.NxButton
import hivens.ui.nx.NxButtonStyle
import hivens.ui.nx.NxIconButton
import hivens.ui.theme.NxColor
import hivens.ui.theme.NxInk
import hivens.ui.theme.Status
import hivens.widget.api.FileRequest
import hivens.widget.api.WindowKeys
import hivens.widget.api.pickFiles
import hivens.widget.api.rememberScopedCommand
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.Widget
import kotlinx.coroutines.launch

/**
 * Picks the wallpaper through the system picker and hands it to the wallpaper's intake, which keeps
 * a copy of it in the app's own storage: the picker hands over a handle that is only good for the
 * moment, and the background is read again on every launch.
 */
@Widget(id = "bg.image.picker", displayName = "widget.bg.image.picker", needs = ["background.settings", "background.update", "background.wallpaper", "window.pick.files"])
@Composable
fun BgImagePickerWidget() {
    val bg = rememberBgSettings() ?: return
    val s = strings(BackgroundPageModule.ID)
    val settings = bg.value
    val scope = rememberCoroutineScope()
    val intake = rememberScopedSource(BackgroundKeys.Wallpaper).valueOrNull() ?: return
    val busy by intake.busy.collectAsState()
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
                enabled  = !busy,
                modifier = Modifier.weight(1f),
                onClick  = {
                    scope.launch {
                        val picked = pickFiles(pick, FileRequest(title = s.text("backgroundPickFile"), media = true)).getOrNull()?.firstOrNull() ?: return@launch
                        intake.take(picked)
                    }
                },
            )
            if (settings.imagePath != null) {
                NxIconButton(
                    NxIcon.Delete, null,
                    onClick = { intake.take(null) },
                    tint    = NxColor.status(Status.Error),
                )
            }
        }
        settings.imagePath?.let {
            NxText(
                text  = it.substringAfterLast("/"),
                style = NxType.labelSmall,
                color = NxInk.quiet.copy(alpha = 0.5f),
            )
        }
    }
}
