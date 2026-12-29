package dev.hivens.backgrounds.skinema

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import dev.hivens.background.api.BackgroundKeys
import dev.hivens.i18n.api.strings
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxSlider
import dev.hivens.ui.nx.NxToggle
import dev.hivens.ui.theme.NxColor
import dev.hivens.widget.model.Widget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Paths

/**
 * The wallpaper's own sound, its volume, and whether the players drive it. One widget, since a volume means nothing until
 * there is sound and the link means nothing until there is something to hear. A wallpaper that stands has neither sound nor a
 * place to be at, so the switch is off and says why.
 */
@Widget(id = "bg.audio", displayName = "widget.bg.audio", needs = ["background.settings", "background.update"])
@Composable
fun BgAudioWidget() {
    val settings = rememberScopedSource(BackgroundKeys.Settings).valueOrNull() ?: return
    val update = rememberScopedCommand(BackgroundKeys.Update) ?: return
    val s = strings(BackgroundsSkinemaModule.ID)

    val path = settings.imagePath
    // Null until the file is asked, and then the switch is off with no reason said.
    var moves by remember(path) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(path) { moves = path?.let { withContext(Dispatchers.IO) { motionOf(Paths.get(it)) == Motion.Moves } } }
    val available = moves == true

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NxToggle(
            label           = s.text("backgroundAudio"),
            checked         = settings.audio && available,
            description     = if (moves == false) s.text("backgroundAudioStill") else s.text("backgroundAudioDesc"),
            icon            = if (settings.audio && available) NxIcon.VolumeUp else NxIcon.VolumeOff,
            enabled         = available,
            accent          = NxColor.lead(),
            onCheckedChange = { on -> update { it.copy(audio = on, linkToPlayers = it.linkToPlayers && on) } },
        )

        if (settings.audio && available) {
            val level = settings.audioVolume
            NxSlider(
                label         = s.text("backgroundAudioVolume"),
                value         = level,
                range         = 0f..1f,
                valueText     = "%.0f%%".format(level * 100),
                onValueChange = { volume -> update { it.copy(audioVolume = volume) } },
            )

            NxToggle(
                label           = s.text("backgroundLink"),
                checked         = settings.linkToPlayers,
                description     = s.text("backgroundLinkDesc"),
                icon            = NxIcon.MusicNote,
                accent          = NxColor.lead(),
                onCheckedChange = { on -> update { it.copy(linkToPlayers = on) } },
            )
        }
    }
}
