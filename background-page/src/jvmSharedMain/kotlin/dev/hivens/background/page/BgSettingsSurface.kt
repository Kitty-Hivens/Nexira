package dev.hivens.background.page

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.background.api.BackgroundKeys
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.history.api.HistoryKeys
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.ui.puppet.PuppetScreen
import dev.hivens.ui.puppet.PuppetToggle
import dev.hivens.ui.surface.NxSurface
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.rememberScopedAction
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.ui.surface.SurfaceKind

// Island widths -- bounded so sliders never run to the monitor edge (Rule 6 / D08)
// and the live wallpaper breathes in the channel between them (Rule 3 gap).
private val PANEL_WIDTH = 380.dp
private val THEME_PANEL_WIDTH = 320.dp

// The page as the pages draw it, over the wallpaper's own keys. Not removable, which keeps it out of the palette, and
// with no arrival of its own, since the page that holds it arrives.
@Widget(id = "screen.background", enter = "none", removable = false, slots = ["controls", "theme", "theme.link", "motion", "effects"])
@Composable
fun BackgroundScreenWidget(instance: WidgetInstance) {
    val update = rememberScopedCommand(BackgroundKeys.Update)
    BgSettingsSurface(
        instance          = instance,
        currentSettings   = rememberScopedSource(BackgroundKeys.Settings).valueOrNull() ?: BackgroundSettings(),
        onSettingsChanged = { change -> update?.invoke(change) },
        onBack            = rememberScopedAction(HistoryKeys.Back) ?: {},
    )
}

/**
 * Appearance studio. What the background config holds. Two islands over
 * the live wallpaper: the wallpaper controls (the `controls` slot -- enable + image +
 * scale + position + effects + loop + tint + reset widgets) at the start, and the theme
 * island ([AppearanceThemeIsland]: the look providers' controls) at the end.
 *
 * No in-screen title or back button: the top-bar breadcrumb names the screen and drives
 * navigation, as on the other surfaces. There is also no preview -- the app's
 * [dev.hivens.ui.background.CustomBackground] renders behind the whole shell, so the screen
 * stays transparent apart from the islands and the LIVE UI is the preview: editing a
 * wallpaper knob or the theme updates the real background and interface at full size,
 * with no second video pipeline.
 */
@Composable
fun BgSettingsSurface(
    instance: WidgetInstance,
    currentSettings: BackgroundSettings,
    onSettingsChanged: (BackgroundSettings.() -> BackgroundSettings) -> Unit,
    onBack: () -> Unit,
) {
    // The shell's value, not a copy taken on the way in. The screen is not the
    // only writer: the player's volume and a transcode that finishes after the
    // screen closed change it too, and a copy put back what they had changed the
    // next time a toggle here moved. The widgets read the same value as a source.
    val settings = rememberUpdatedState(currentSettings)

    PuppetScreen("BackgroundSettings")
    PuppetClick("background.back") { onBack() }
    PuppetToggle("background.enabled", settings.value.enabled) { onSettingsChanged { copy(enabled = it) } }
    PuppetClick("background.clearImage", enabled = settings.value.imagePath != null) {
        onSettingsChanged { copy(imagePath = null, enabled = false) }
    }
    PuppetClick("background.reset") { onSettingsChanged { BackgroundSettings() } }

    Row(Modifier.fillMaxSize().padding(16.dp)) {
        NxSurface(SurfaceKind.Panel, Modifier.width(PANEL_WIDTH).fillMaxHeight()) {
            // Scrolls because the slot says so (the bundled layout sets it), not
            // because this screen wraps it: the kernel is what knows how each
            // widget is measured once the column has no end.
            SlotRenderer(
                instance,
                SlotId("controls"),
                modifier       = Modifier.fillMaxSize(),
                spacing        = 16.dp,
                contentPadding = PaddingValues(20.dp),
            )
        }

        Spacer(Modifier.weight(1f))

        AppearanceThemeIsland(instance, Modifier.width(THEME_PANEL_WIDTH).fillMaxHeight())
    }
}
