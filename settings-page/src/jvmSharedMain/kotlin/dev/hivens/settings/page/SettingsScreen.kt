package dev.hivens.settings.page

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.config.ExperimentalProtocolOverride
import dev.hivens.config.Protocol
import dev.hivens.i18n.api.strings
import dev.hivens.i18n.api.LanguageInfo
import dev.hivens.ui.puppet.PuppetScreen
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.about.page.api.AboutPage
import dev.hivens.background.page.api.BackgroundPage
import dev.hivens.i18n.api.I18nKeys
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.services.SettingsChange
import dev.hivens.widget.api.WindowKeys
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

// The page as the pages draw it. The language module's keys where it is brought in, and the one language in use where
// it is not. Not removable, which keeps it out of the palette, and with no arrival of its own, since the page that holds
// it arrives.
@Widget(id = "screen.settings", enter = "none", removable = false, slots = ["theme.link", "theme.daynight"])
@Composable
fun SettingsScreenWidget(instance: WidgetInstance) {
    val show: (Show) -> Unit = rememberScopedCommand(PagesKeys.Show) ?: {}
    val language = rememberScopedSource(I18nKeys.Language).valueOrNull() ?: LocalTranslator.current.language
    val languages = rememberScopedSource(I18nKeys.Languages).valueOrNull() ?: listOf(language)
    val update = rememberScopedCommand(I18nKeys.UpdateSettings)
    SettingsScreen(
        instance                 = instance,
        currentLanguage          = language,
        languages                = languages,
        onLanguageChanged        = { tag -> update?.invoke(SettingsChange { it.copy(language = tag) }) },
        onOpenBackgroundSettings = { show(Show(BackgroundPage.Screen)) },
        onOpenAbout              = { show(Show(AboutPage.Screen)) },
    )
}

/** Under this window width, in dp, the categories go along the top: the width a phone held upright has. */
private const val COMPACT_BELOW = 600

/**
 * Settings orchestrator: form state, persistence, the "saved" banner,
 * and the [SettingsCategory] routing of the right pane. Sections live
 * in their per-domain files in this package.
 *
 * save() mirrors [Protocol.setMimicLauncherVersion] inline -- that read is
 * per-protocol-call, so without the mirror the user would need a restart
 * for the knob to take effect.
 */
@Composable
fun SettingsScreen(
    /** The settings screen's widget, whose slots the appearance section leaves for the look's controls. */
    instance: WidgetInstance,
    currentLanguage: LanguageInfo,
    languages: List<LanguageInfo>,
    onLanguageChanged: (tag: String) -> Unit,
    onOpenBackgroundSettings: () -> Unit = {},
    onOpenAbout: () -> Unit = {}
) {
    PuppetScreen("Settings")

    val parts = settingsParts() ?: return
    val settingsService = parts.settings
    val preferences = parts.files
    val paths = parts.paths
    val s = strings(SettingsPageModule.ID)

    val initialSettings = remember { settingsService.getSettings() }
    val form            = remember { SettingsFormState(initialSettings) }
    // Saved by name rather than ordinal: an ordinal would quietly point somewhere
    // else the first time the enum is reordered.
    var selectedCategory by rememberSaveable(
        stateSaver = Saver(save = { it.name }, restore = { SettingsCategory.valueOf(it) }),
    ) { mutableStateOf(SettingsCategory.Appearance) }

    val sectionRetention = rememberSaveableStateHolder()

    fun save() {
        // The form as it stands at the click. The write lands later on the writer's
        // thread, by which time the form may have moved on.
        val asClicked = Snapshot.takeSnapshot()
        preferences.write("the settings") {
            val toPersist = try {
                asClicked.enter { settingsService.updateSettings { form.mergeInto(it) } }
            } finally {
                asClicked.dispose()
            }
            // Apply the mimic-version override immediately so the next protocol
            // handshake picks it up. Without this the user would have to restart
            // for the change to take effect, even though the system property
            // mechanism Protocol.MIMIC_LAUNCHER_VERSION reads is live.
            @OptIn(ExperimentalProtocolOverride::class)
            Protocol.setMimicLauncherVersion(toPersist.mimicVersionOverride)
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        // Title lives in the top-bar breadcrumb now -- no in-screen duplicate.
        // The frame is a panel: an opaque body and a bevel hairline that stays a
        // distinct plane with or without a wallpaper, and the sections inside it
        // step up from it rather than from the page.
        NxSurface(
            kind     = SurfaceKind.Panel,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            // On a window too narrow for a column beside a page the categories go along the top as
            // pills, and the page takes the rest.
            val compact = (rememberScopedSource(WindowKeys.State).valueOrNull()?.width ?: Int.MAX_VALUE) < COMPACT_BELOW
            Row(Modifier.fillMaxSize().padding(16.dp)) {
                if (!compact) {
                    SettingsCategoryNav(
                        current  = selectedCategory,
                        onSelect = { selectedCategory = it },
                    )
                }
                // One scroll state per category, so a category opens at its top.
                // Shared, it survived the switch: reading the bottom of Console
                // and clicking Advanced landed part-way down a page that had
                // never been scrolled.
                val categoryScroll = remember(selectedCategory) { ScrollState(0) }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                if (compact) {
                    SettingsCategoryChips(
                        current  = selectedCategory,
                        onSelect = { selectedCategory = it },
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(categoryScroll)
                        // Inside the scrolled content: without it the last plane
                        // ended flush against the clip with its bevel cut through.
                        .padding(bottom = 24.dp),
                ) {
                    // Section-local state -- a half-typed console art draft, a
                    // filled-in field -- outlives a look at a neighbouring category.
                    // The scroll above is deliberately NOT in here: a category opens
                    // at its top, which is the whole point of keying it per category.
                    sectionRetention.SaveableStateProvider(selectedCategory.name) {
                    when (selectedCategory) {
                        SettingsCategory.Appearance -> AppearanceSection(
                            instance                     = instance,
                            form                         = form,
                            save                         = ::save,
                            onOpenBackgroundSettings     = onOpenBackgroundSettings,
                            currentLanguage              = currentLanguage,
                            languages                    = languages,
                            onLanguageChanged            = onLanguageChanged,
                        )
                        SettingsCategory.Console -> ConsoleSection()
                        SettingsCategory.Network -> NetworkSection()
                        SettingsCategory.Smarty -> SmartySection(
                            form = form,
                            save = ::save,
                        )
                        SettingsCategory.Advanced -> AdvancedSection(
                            paths = paths,
                            form  = form,
                            save  = ::save,
                        )
                        SettingsCategory.Diagnostics -> DiagnosticsSection(
                            paths       = paths,
                            onOpenAbout = onOpenAbout,
                        )
                    }
                    }
                }
                }
            }
        }

    }
}
