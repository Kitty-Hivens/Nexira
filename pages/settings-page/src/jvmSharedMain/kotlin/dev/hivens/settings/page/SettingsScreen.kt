package dev.hivens.settings.page

import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.i18n.api.LanguageInfo
import dev.hivens.ui.nx.FloatingRoom
import dev.hivens.ui.nx.LocalInOverlay
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.about.page.api.AboutPage
import dev.hivens.background.page.api.BackgroundPage
import dev.hivens.i18n.api.I18nKeys
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.services.SettingsChange
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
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
private val COMPACT_BELOW = 600.dp

/**
 * Settings orchestrator: form state, persistence, the "saved" banner,
 * and the [SettingsEntry] routing of the right pane. Sections live
 * in their per-domain files in this package.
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

    val parts = settingsParts() ?: return
    val settingsService = parts.settings
    val preferences = parts.files
    val dataDir = parts.dataDir
    val s = strings(SettingsPageModule.ID)

    val initialSettings = remember { settingsService.getSettings() }
    val form            = remember { SettingsFormState(initialSettings) }
    val entries = entriesWith(rememberScopedSource(SettingsSectionsSource).valueOrNull().orEmpty())
    var selected by rememberSaveable { mutableStateOf(SettingsCategory.Appearance.name) }
    // A section goes with its module, and the page is then on its first category.
    val current = entries.firstOrNull { it.id == selected } ?: entries.first()

    val sectionRetention = rememberSaveableStateHolder()

    fun save() {
        // The form as it stands at the click. The write lands later on the writer's
        // thread, by which time the form may have moved on.
        val asClicked = Snapshot.takeSnapshot()
        preferences.write("the settings") {
            try {
                asClicked.enter { settingsService.updateSettings { form.mergeInto(it) } }
            } finally {
                asClicked.dispose()
            }
        }
    }

    // In an overlay the overlay is the frame, with the title and the way out, so the page frames itself only where it
    // stands in the window.
    val framed = !LocalInOverlay.current
    Column(Modifier.fillMaxSize().padding(if (framed) 16.dp else 0.dp)) {
        // The frame is a panel: an opaque body and a bevel hairline that stays a
        // distinct plane with or without a wallpaper, and the sections inside it
        // step up from it rather than from the page.
        Framed(framed, Modifier.weight(1f).fillMaxWidth()) {
            // On a window too narrow for a column beside a page the categories go along the top as
            // pills, and the page takes the rest.
            val compact = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } < COMPACT_BELOW
            Row(Modifier.fillMaxSize().padding(16.dp)) {
                if (!compact) {
                    SettingsCategoryNav(
                        entries  = entries,
                        current  = current,
                        onSelect = { selected = it.id },
                    )
                }
                // One scroll state per category, so a category opens at its top.
                // Shared, it survived the switch: reading the bottom of Console
                // and clicking Advanced landed part-way down a page that had
                // never been scrolled.
                val categoryScroll = remember(current.id) { ScrollState(0) }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                if (compact) {
                    SettingsCategoryChips(
                        entries  = entries,
                        current  = current,
                        onSelect = { selected = it.id },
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
                        .padding(bottom = FloatingRoom),
                ) {
                    // Section-local state -- a half-typed console art draft, a
                    // filled-in field -- outlives a look at a neighbouring category.
                    // The scroll above is deliberately NOT in here: a category opens
                    // at its top, which is the whole point of keying it per category.
                    sectionRetention.SaveableStateProvider(current.id) {
                    if (current is SettingsEntry.Brought) BroughtSection(current.section) else when ((current as SettingsEntry.Own).category) {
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
                        SettingsCategory.Advanced -> AdvancedSection(
                            dataDir = dataDir,
                            form  = form,
                            save  = ::save,
                        )
                        SettingsCategory.Diagnostics -> DiagnosticsSection(
                            dataDir     = dataDir,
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

/** [content] in the page's panel where [framed], and as it is where something else frames it. */
@Composable
private fun Framed(framed: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    if (framed) NxSurface(kind = SurfaceKind.Panel, modifier = modifier) { content() } else Box(modifier) { content() }
}
