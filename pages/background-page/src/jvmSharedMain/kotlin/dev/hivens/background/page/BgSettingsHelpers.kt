package dev.hivens.background.page

import dev.hivens.background.api.BackgroundKeys
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.background.api.WallpaperTrouble
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxSectionHeader
import dev.hivens.ui.nx.NxSlider
import dev.hivens.ui.nx.NxText
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.Status

/**
 * The library's section header, so a heading on this surface is set like a heading
 * anywhere else.
 *
 * This was a private copy at labelSmall with a letter-spacing of its own, which put
 * the headings of the appearance studio at a different size from every other block
 * of settings in the launcher. The copy predates [NxSectionHeader] having fifteen
 * readers, and there is nothing here it was expressing that the shared one does not.
 */
@Composable
fun SectionTitle(text: String) {
    NxSectionHeader(text)
}

// Enum picker: an accent section title over a wrapping row of NxChoiceChips.
// Mirrors the settings screens' PickerBlock so scale/loop-mode read the same.
// Public, as the title above is, for the host's background widgets.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BgPicker(title: String, chips: @Composable FlowRowScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement   = Arrangement.spacedBy(8.dp),
            content               = chips,
        )
    }
}

/**
 * The wallpaper settings as they are now, and the change that writes them. The
 * value is the background manager's own rather than a copy taken by the screen:
 * the player's volume and a transcode finishing after the screen closed change it
 * too, and a copy put back what they had changed the next time a control moved.
 */
class BgSettings(
    val value: BackgroundSettings,
    val update: (BackgroundSettings.() -> BackgroundSettings) -> Unit,
)

/** What a background widget reads and writes, or null where either has no answer. */
@Composable
fun rememberBgSettings(): BgSettings? {
    val value = rememberScopedSource(BackgroundKeys.Settings).valueOrNull() ?: return null
    val update = rememberScopedCommand(BackgroundKeys.Update) ?: return null
    return BgSettings(value) { change -> update { it.change() } }
}

/** Why the chosen file is not behind the interface, while it is not. For under its name. */
@Composable
internal fun WallpaperTroubleText() {
    val trouble = rememberScopedSource(BackgroundKeys.Trouble).valueOrNull() ?: return
    NxText(strings(BackgroundPageModule.ID).text(wordsOf(trouble)), style = NxType.labelSmall, color = NxColor.status(Status.Error))
}

internal fun wordsOf(trouble: WallpaperTrouble): String = when (trouble) {
    WallpaperTrouble.Unreadable -> "backgroundTroubleUnreadable"
    WallpaperTrouble.Unknown -> "backgroundTroubleUnknown"
    WallpaperTrouble.Failed -> "backgroundTroubleFailed"
}

// Every background slider was the same five lines: read one float off the live
// settings, hand the change back through update. Nine widgets carried a private
// copy of that wiring, so the way a slider reaches the settings was written nine
// times and could drift eight ways.
//
// What actually distinguishes one slider from another stays at the call site: the
// label, the range it moves through, how its number reads, and the field it is.
@Composable
internal fun BgSlider(
    label: String,
    range: ClosedFloatingPointRange<Float>,
    read: BackgroundSettings.() -> Float,
    format: (Float) -> String,
    write: BackgroundSettings.(Float) -> BackgroundSettings,
) {
    val bg = rememberBgSettings() ?: return
    val value = bg.value.read()
    NxSlider(
        label         = label,
        value         = value,
        range         = range,
        valueText     = format(value),
        onValueChange = { next -> bg.update { write(next) } },
    )
}
