package dev.hivens.look.colour.nx.controls

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.themes.api.ThemesKeys
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxChoiceChip
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxSection
import dev.hivens.ui.nx.NxToggle
import dev.hivens.ui.surface.NxCard
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget
import androidx.compose.ui.graphics.Color

// The selected theme, drawing a piece of the launcher by itself: a section with a
// switch, a field, chips and buttons, a card inside it. Real primitives in the real
// theme, through the same function the launcher draws with, so the preview and the
// result cannot differ. Under it, what the theme is made of: its steps and its
// colours, as data rather than as names of places they were supposed to go.
//
// It changes nothing outside itself. Safe to remove from the surface: the grid still picks
// and the header button still applies. Drawn only while nx draws the colour.
@Widget(
    id = "theme.picker.preview",
    displayName = "widget.theme.picker.preview",
    minWidth = 240, minHeight = 300,
    prefWidth = 320, prefHeight = 432,
    maxWidth = 720, maxHeight = 760,
    needs = [ThemesKeys.ACTIVE_ID, ThemesKeys.DARK_ID, "theme.picker.selection"],
    shownWhen = NX_DRAWING_ID,
)
@Composable
fun ThemePickerPreviewWidget() {
    val active = rememberScopedSource(ThemesKeys.Active).valueOrNull() ?: return
    val dark = rememberScopedSource(ThemesKeys.Dark).valueOrNull() ?: return
    val selection = rememberScopedSource(ThemeSelectionSource).valueOrNull() ?: return
    val s = strings(ColourNxControls.ID)
    val theme = selection.or(active)
    val scheme = theme.scheme(dark)
    // The sample answers a press, so the other state of each control can be seen as well.
    var on by remember { mutableStateOf(true) }
    var typed by remember { mutableStateOf("") }

    Box(Modifier.fillMaxSize().clip(NxShapes.sheet)) {
        InTheme(theme, dark) {
            Column(
                modifier            = Modifier.fillMaxSize().background(NxColor.page).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                NxText(
                    text       = s.text("themePickerPreview"),
                    style      = NxType.bodySmall,
                    color      = NxColor.lead(),
                    fontWeight = FontWeight.Bold,
                )
                NxSection(title = theme.label()) {
                    NxToggle(
                        label           = s.text("themePickerSwitchSample"),
                        description     = s.text(if (on) "themePickerSwitchOn" else "themePickerSwitchOff"),
                        checked         = on,
                        onCheckedChange = { on = it },
                    )
                    NxField(value = typed, onValueChange = { typed = it }, placeholder = s.text("browseSearchPlaceholder"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NxChoiceChip(label = s.text("themePickerSelected"), selected = true, onToggle = {})
                        NxChoiceChip(label = s.text("themePickerBtnOutlined"), selected = false, onToggle = {})
                    }
                    NxCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            NxText(theme.label(), color = NxInk.main, fontWeight = FontWeight.Medium)
                            NxText(s.text("settingsDarkThemeDesc"), style = NxType.bodySmall, color = NxInk.quiet)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NxButton(label = s.text("themePickerBtnSample"), onClick = {}, style = NxButtonStyle.Primary, compact = true)
                        NxButton(label = s.text("themePickerBtnOutlined"), onClick = {}, style = NxButtonStyle.Secondary, compact = true)
                    }
                }
                Strip(scheme.steps)
                Strip(scheme.colors)
            }
        }
    }
}

/** A run of swatches in the order the theme gives them. */
@Composable
private fun Strip(colours: List<Color>) {
    Row(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(4.dp))) {
        colours.forEach { colour -> Box(Modifier.weight(1f).fillMaxSize().background(colour)) }
    }
}
