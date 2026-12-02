package hivens.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import hivens.about.page.api.AboutPage
import hivens.accounts.api.AccountKeys
import hivens.accounts.api.SessionState
import hivens.accounts.api.SessionView
import hivens.background.api.BackgroundKeys
import hivens.background.api.BackgroundSettings
import hivens.background.page.api.BackgroundPage
import hivens.browse.page.api.BrowsePage
import hivens.catalogue.api.CatalogueKeys
import hivens.catalogue.pack.page.api.CataloguePackPage
import hivens.console.api.ConsoleKeys
import hivens.history.api.HistoryKeys
import hivens.i18n.api.I18nKeys
import hivens.i18n.api.LocalTranslator
import hivens.pack.page.api.PackPage
import hivens.pack.versions.page.api.PackVersionsPage
import hivens.pages.api.PageValue
import hivens.pages.api.PagesKeys
import hivens.pages.api.Show
import hivens.project.page.api.ProjectPage
import hivens.projectbuild.page.api.ProjectBuildPage
import hivens.services.SettingsChange
import hivens.ui.feature.catalogue.browse.BrowseScreen
import hivens.ui.feature.catalogue.browse.CataloguePackDetailScreen
import hivens.ui.feature.catalogue.project.ModDetailScreen
import hivens.ui.feature.catalogue.project.ModVersionScreen
import hivens.ui.screens.detail.PackDetailScreen
import hivens.ui.screens.detail.settings.PackSettingsCategory
import hivens.ui.screens.detail.versions.PackVersionsScreen
import hivens.ui.screens.library.LibraryScreen
import hivens.ui.screens.settings.SettingsScreen
import hivens.ui.widgets.Commands
import hivens.ui.widgets.about.AboutSurface
import hivens.ui.widgets.bgsettings.BgSettingsSurface
import hivens.ui.widgets.profile.ProfileSurface
import hivens.ui.widgets.themepicker.ThemePickerSurface
import hivens.ui.widgets.wardrobe.WardrobeSurface
import hivens.widget.api.rememberCommand
import hivens.widget.api.rememberScopedAction
import hivens.widget.api.rememberScopedCommand
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.rememberSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.Widget
import hivens.widget.model.WidgetInstance
import hivens.widget.model.WidgetKind

// Each of the launcher's own screens as the widget the pages host holds for it, a container whose slots hold the widgets the
// screen is made of, until the screens are made of widgets themselves. None is an argument's: what an opening sets is
// a value of the page, and the rest is a source or a command like any widget's. Not removable, which keeps them out of
// the palette, and with no arrival of their own, since the page that holds one arrives.

/** The kind of the widget that draws the launcher's screen [id] whole. */
internal fun screenKind(id: String): WidgetKind = WidgetKind("screen.$id")

@Composable
private fun rememberShow(): (Show) -> Unit = rememberScopedCommand(PagesKeys.Show) ?: {}

@Composable
private fun rememberBack(): () -> Unit = rememberScopedAction(HistoryKeys.Back) ?: {}

@Composable
private fun <T : Any> pageValue(value: PageValue<T>): T? = rememberScopedSource(value.key).valueOrNull()

@Composable
private fun sessionState(): SessionState? = rememberScopedSource(AccountKeys.Session).valueOrNull()

@Composable
private fun session(): SessionView? = (sessionState() as? SessionState.SignedIn)?.session

@Widget(id = "screen.home", enter = "none", removable = false, slots = ["main"])
@Composable
fun HomeScreenWidget(instance: WidgetInstance) = NewHomeScreen(instance)

@Widget(id = "screen.library", enter = "none", removable = false, slots = ["header", "body"])
@Composable
fun LibraryScreenWidget(instance: WidgetInstance) {
    val show = rememberShow()
    LibraryScreen(instance, onOpenPack = { show(PackPage.show(it)) })
}

@Widget(id = "screen.browse", enter = "none", removable = false, slots = ["header", "body"])
@Composable
fun BrowseScreenWidget(instance: WidgetInstance) = BrowseScreen(instance, intoInstanceId = pageValue(BrowsePage.Into))

@Widget(id = "screen.profile", enter = "none", removable = false, slots = ["nav", "skin", "account", "signin"])
@Composable
fun ProfileScreenWidget(instance: WidgetInstance) =
    ProfileSurface(instance, session = session(), authResolving = sessionState() is SessionState.Resolving)

@Widget(id = "screen.wardrobe", enter = "none", removable = false)
@Composable
fun WardrobeScreenWidget() = WardrobeSurface(session = session(), onBack = rememberBack())

// The language module's keys where it is brought in, and the one language in use where it is not.
@Widget(id = "screen.settings", enter = "none", removable = false, slots = ["theme.link", "theme.daynight"])
@Composable
fun SettingsScreenWidget(instance: WidgetInstance) {
    val show = rememberShow()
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

@Widget(id = "screen.theme.picker", enter = "none", removable = false, slots = ["header", "grid", "preview"])
@Composable
fun ThemesScreenWidget(instance: WidgetInstance) = ThemePickerSurface(instance)

@Widget(id = "screen.about", enter = "none", removable = false, slots = ["left", "right"])
@Composable
fun AboutScreenWidget(instance: WidgetInstance) = AboutSurface(instance, onBack = rememberBack())

@Widget(id = "screen.background", enter = "none", removable = false, slots = ["controls", "theme", "theme.link", "motion"])
@Composable
fun BackgroundScreenWidget(instance: WidgetInstance) {
    val update = rememberScopedCommand(BackgroundKeys.Update)
    BgSettingsSurface(
        instance          = instance,
        currentSettings   = rememberScopedSource(BackgroundKeys.Settings).valueOrNull() ?: BackgroundSettings(),
        onSettingsChanged = { change -> update?.invoke(change) },
        onBack            = rememberBack(),
    )
}

@Widget(id = "screen.pack", enter = "none", removable = false)
@Composable
fun PackScreenWidget() {
    val pack = pageValue(PackPage.Pack) ?: return
    val settings = pageValue(PackPage.Settings)
    val show = rememberShow()
    val rewrite = rememberScopedCommand(PagesKeys.Rewrite)
    // Aims the window's browse at the pack, where a catalogue module answers it.
    val aim = rememberScopedCommand(CatalogueKeys.Aim)
    PackDetailScreen(
        instanceId             = pack,
        appState               = sessionState(),
        onBack                 = rememberBack(),
        initialShowSettings    = settings != null,
        initialSettingsSection = PackSettingsCategory.entries.firstOrNull { it.name == settings },
        onOpenVersions         = { fromSettings ->
            // The builds are reached from the section named, so that is the one back lands on.
            if (fromSettings) rewrite?.invoke(mapOf(PackPage.Settings.of(PackSettingsCategory.Version.name)))
            show(PackVersionsPage.show(pack))
        },
        onOpenProject          = { show(ProjectPage.show(it)) },
        onFindProjects         = {
            aim?.invoke(pack)
            show(BrowsePage.into(pack))
        },
    )
}

@Widget(id = "screen.pack.versions", enter = "none", removable = false)
@Composable
fun PackVersionsScreenWidget() {
    val pack = pageValue(PackPage.Pack) ?: return
    PackVersionsScreen(instanceId = pack, onBack = rememberBack())
}

@Widget(id = "screen.catalogue.pack", enter = "none", removable = false, slots = ["header", "body"], hands = ["catalogue.pack.page"])
@Composable
fun CataloguePackScreenWidget(instance: WidgetInstance) {
    val pack = pageValue(CataloguePackPage.Pack) ?: return
    val show = rememberShow()
    CataloguePackDetailScreen(
        instance    = instance,
        origin      = pack.origin,
        packId      = pack.packId,
        onBack      = rememberBack(),
        onInstalled = { show(PackPage.show(it)) },
    )
}

@Widget(id = "screen.project", enter = "none", removable = false, slots = ["header", "body"], hands = ["project.page"])
@Composable
fun ProjectScreenWidget(instance: WidgetInstance) {
    val target = pageValue(ProjectPage.Project) ?: return
    val show = rememberShow()
    ModDetailScreen(instance, target = target, onOpenVersion = { id, number -> show(ProjectBuildPage.show(target, id, number)) })
}

@Widget(id = "screen.project.build", enter = "none", removable = false)
@Composable
fun BuildScreenWidget() {
    val target = pageValue(ProjectPage.Project) ?: return
    val build = pageValue(ProjectBuildPage.Build) ?: return
    ModVersionScreen(target = target, versionId = build.versionId)
}

// The console's own config. What it is drawn on is its window's, or its layer's on a phone.
@Widget(id = "screen.console", enter = "none", removable = false)
@Composable
fun ConsoleScreenWidget() {
    val settings by rememberSource(ConsoleKeys.Settings)
    val update = rememberCommand(ConsoleKeys.UpdateSettings)
    val console = rememberScopedSource(ConsoleKeys.Console).valueOrNull() ?: return
    ConsoleContent(settings = settings, onSettingsChange = update, gameConsole = console)
}
