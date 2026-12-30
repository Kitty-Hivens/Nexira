package dev.hivens.settings.page

import androidx.compose.runtime.collectAsState
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.i18n.api.LanguageInfo
import dev.hivens.look.manager.api.LookChoice
import dev.hivens.look.manager.api.LookKeys
import dev.hivens.look.sound.api.SoundRole
import dev.hivens.look.sound.api.rememberSounds
import dev.hivens.pack.page.api.PackPageKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.services.SettingsChange
import dev.hivens.sound.api.SoundKeys
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxChoiceItem
import dev.hivens.ui.nx.NxChoiceMenu
import dev.hivens.ui.nx.NxMenuAlign
import dev.hivens.ui.nx.NxRow
import dev.hivens.ui.nx.NxSection
import dev.hivens.ui.nx.NxSlider
import dev.hivens.ui.nx.NxToggle
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.familyForText
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.childGap
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.window.api.WindowChrome
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/**
 * Interface + Behavior block. Drives anything user-facing about how the
 * launcher looks and how it behaves around launches: language, background
 * shortcut, close-after-launch, offline mode. Whose frame the window wears is
 * the window's config, which the editor changes, not a setting here.
 *
 * Two [NxSection] planes (Interface, Behavior) per the island model;
 * expressiveness stays as a row state (the offline accent), never a
 * whole-row wash.
 *
 * The way to the theme picker and the day and night switch belong to the
 * colour provider's controls, which the look draws wherever this leaves the
 * slots of [instance], the settings screen, for them, and nothing at all where
 * they are absent or their provider does not draw.
 *
 * Update, content, launch and protocol knobs live in [AdvancedSection].
 */
// Public for the host's tests that draw the section in the host's own harness.
@Composable
fun AppearanceSection(
    instance: WidgetInstance,
    form: SettingsFormState,
    save: () -> Unit,
    onOpenBackgroundSettings: () -> Unit,
    currentLanguage: LanguageInfo,
    languages: List<LanguageInfo>,
    onLanguageChanged: (tag: String) -> Unit,
) {
    val s = strings(SettingsPageModule.ID)
    var langExpanded by remember { mutableStateOf(false) }
    var langShown by remember { mutableStateOf(false) }
    val langTurn by animateFloatAsState(if (langExpanded) 180f else 0f, animationSpec = Motion.tap, label = "langChevron")

    // The rows take their gap themselves rather than from the section's spacing, so a slot
    // whose controls are absent takes none. The language row is always there and starts the
    // section, so it takes none either.
    val gap = Modifier.childGap(INTERFACE_ROW_GAP, Orientation.Vertical)
    NxSection(s.text("settingsSectionUI"), spacing = 0.dp) {
        // Language. The whole row opens the picker; the trailing shows the
        // current language and hosts the menu.
        NxRow(
            title    = s.text("settingsLanguage"),
            icon     = NxIcon.Language,
            iconTint = NxColor.lead(),
            onClick  = { langExpanded = true },
            highlighted = langShown,
            trailing = {
                Box {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // The picker lists every language under its own name, so a row can carry a
                        // script the UI face has no glyphs for even while the interface is Latin.
                        NxText(
                            currentLanguage.nativeName,
                            color = NxColor.lead(),
                            fontWeight = FontWeight.Bold,
                            fontFamily = familyForText(currentLanguage.nativeName),
                        )
                        Symbol(NxIcon.ExpandMore, null, tint = NxColor.lead(), modifier = Modifier.rotate(langTurn))
                    }
                    NxChoiceMenu(
                        expanded         = langExpanded,
                        onDismissRequest = { langExpanded = false },
                        align            = NxMenuAlign.End,
                        onShownChange    = { langShown = it },
                    ) {
                        languages.forEach { language ->
                            NxChoiceItem(
                                label    = language.nativeName,
                                selected = language.tag == currentLanguage.tag,
                                onClick  = { langExpanded = false; onLanguageChanged(language.tag) },
                            )
                        }
                    }
                }
            },
        )

        InterfaceSizeRow(gap)

        SlotRenderer(instance, SlotId("theme.link"), gap)

        // Custom background shortcut.
        NxRow(
            modifier = gap,
            title    = s.text("settingsBackground"),
            subtitle = s.text("settingsBackgroundSub"),
            icon     = NxIcon.Wallpaper,
            iconTint = NxColor.lead(),
            onClick  = onOpenBackgroundSettings,
            trailing = { Symbol(NxIcon.ChevronRight, null, tint = NxColor.lead()) },
        )

        SlotRenderer(instance, SlotId("theme.daynight"), gap)

        PackPageStyleRow(gap)

        SoundRows(gap)
    }

    Spacer(Modifier.height(16.dp))

    NxSection(s.text("settingsSectionBehavior")) {
        val host = rememberHostActions()
        NxToggle(
            s.text("settingsCloseAfterLaunch"), shownChecked(form.closeAfterStart, host.hideAfterLaunchSupported),
            description = s.text("settingsCloseAfterLaunchDesc"), icon = NxIcon.MoveToInbox,
            enabled = host.hideAfterLaunchSupported,
        ) {
            form.closeAfterStart = it; save()
        }
        if (!host.hideAfterLaunchSupported) {
            NxText(text = s.text("settingsUnsupportedHere"), style = NxType.bodySmall, color = NxInk.quiet)
        }

        // The launch keeps this in its own settings.
        val launch = rememberScopedSource(LaunchKeys.Defaults).valueOrNull()
        val changeLaunch = rememberScopedCommand(LaunchKeys.UpdateDefaults)
        if (launch != null) {
            NxToggle(s.text("settingsOfflineMode"), launch.offline, description = s.text("settingsOfflineModeDesc"), icon = NxIcon.WifiOff, accent = NxColor.status(Status.Error)) { on ->
                changeLaunch?.invoke(SettingsChange { it.copy(offline = on) })
            }
        }
    }
}

/** The interface's sounds and how loud they are. Nothing where the build has none. */
@Composable
private fun SoundRows(modifier: Modifier) {
    val settings = rememberScopedSource(SoundKeys.Settings).valueOrNull() ?: return
    val update = rememberScopedCommand(SoundKeys.Update) ?: return
    val s = strings(SettingsPageModule.ID)
    val sounds = rememberSounds()
    // Turning them on is heard, though the press that did it came while they were off.
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(settings.enabled) {
        if (settings.enabled && asked) sounds.play(SoundRole.Open)
        asked = false
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NxToggle(
            s.text("settingsSounds"), settings.enabled,
            description = s.text("settingsSoundsSub"), icon = if (settings.enabled) NxIcon.VolumeUp else NxIcon.VolumeOff, accent = NxColor.lead(),
        ) { on ->
            asked = on
            update { it.copy(enabled = on) }
        }
        if (settings.enabled) {
            // One knock at the volume chosen, once the hand has stopped.
            var chosen by remember { mutableStateOf<Float?>(null) }
            LaunchedEffect(chosen) {
                if (chosen == null) return@LaunchedEffect
                delay(200.milliseconds)
                sounds.play(SoundRole.Press)
            }
            NxSlider(
                label         = s.text("settingsSoundsVolume"),
                value         = settings.volume,
                range         = 0f..1f,
                valueText     = "%.0f%%".format(settings.volume * 100),
                onValueChange = { volume ->
                    chosen = volume
                    update { it.copy(volume = volume) }
                },
            )
        }
    }
}

/**
 * How large everything the launcher shows is drawn. Nothing on a phone, whose own system has the setting and draws the popups,
 * and nothing where no look manager keeps it.
 */
@Composable
private fun InterfaceSizeRow(modifier: Modifier) {
    val look = rememberScopedSource(LookKeys.Settings).valueOrNull() ?: return
    val update = rememberScopedCommand(LookKeys.UpdateSettings) ?: return
    if (rememberScopedSource(HostSystemKeys.Window).valueOrNull()?.state?.collectAsState()?.value?.chrome == WindowChrome.Absent) return
    val s = strings(SettingsPageModule.ID)
    ChoiceRow(s.text("settingsInterfaceSize"), s.text("settingsInterfaceSizeSub"), NxIcon.OpenInFull, "${look.scale}%", modifier) { close ->
        LookChoice.SCALES.forEach { percent ->
            NxChoiceItem(label = "$percent%", selected = percent == look.scale, onClick = { close(); update(SettingsChange { it.withScale(percent) }) })
        }
    }
}

/** Which of the styles brought in every pack's page is drawn in. Nothing where there is no choice of one. */
@Composable
private fun PackPageStyleRow(modifier: Modifier) {
    val styles = rememberScopedSource(PackPageKeys.Styles).valueOrNull()?.takeIf { it.offered.size > 1 } ?: return
    val choose = rememberScopedCommand(PackPageKeys.ChooseStyle) ?: return
    val s = strings(SettingsPageModule.ID)
    val drawn = styles.drawn?.let { strings(it.module).text(it.label) }
    ChoiceRow(s.text("settingsPackPageStyle"), s.text("settingsPackPageStyleSub"), NxIcon.Widgets, drawn, modifier) { close ->
        styles.offered.forEach { style ->
            NxChoiceItem(label = strings(style.module).text(style.label), selected = style == styles.drawn, onClick = { close(); choose(style.id) })
        }
    }
}

/** A row that opens the list of its [choices], with the [chosen] one at its end. A choice closes the list by the call it is handed. */
@Composable
private fun ChoiceRow(title: String, subtitle: String, icon: IconKey, chosen: String?, modifier: Modifier, choices: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, animationSpec = Motion.tap, label = "choiceChevron")
    NxRow(
        modifier = modifier,
        title    = title,
        subtitle = subtitle,
        icon     = icon,
        iconTint = NxColor.lead(),
        onClick  = { open = true },
        highlighted = shown,
        trailing = {
            Box {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    chosen?.let { NxText(it, color = NxColor.lead(), fontWeight = FontWeight.Bold) }
                    Symbol(NxIcon.ExpandMore, null, tint = NxColor.lead(), modifier = Modifier.rotate(turn))
                }
                NxChoiceMenu(expanded = open, onDismissRequest = { open = false }, align = NxMenuAlign.End, onShownChange = { shown = it }) {
                    choices { open = false }
                }
            }
        },
    )
}

/**
 * What the switch of a setting shows: the stored value where the setting can act,
 * off where it cannot. A switch drawn on over "not supported on this device" claimed
 * a title bar a phone never draws. The stored value is left as it is, so the setting
 * comes back as it was on a host that has it.
 */
internal fun shownChecked(stored: Boolean, available: Boolean): Boolean = stored && available

/**
 * A labelled single-select chip group (title + sub + wrapping [NxChoiceChip]s). The
 * chips wrap to a second line on a narrow pane instead of the longest label shrinking
 * per character. Shared across the settings sections so every enum choice reads the
 * same.
 */
@Composable
internal fun PickerBlock(
    title: String,
    sub: String,
    chips: @Composable FlowRowScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        NxText(title, color = NxInk.main, fontWeight = FontWeight.Medium)
        NxText(sub, style = NxType.bodySmall, color = NxInk.quiet)
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement   = Arrangement.spacedBy(8.dp),
            content               = chips,
        )
    }
}

/** The gap between the rows of the Interface section, the section's own default spacing. */
private val INTERFACE_ROW_GAP = 12.dp
