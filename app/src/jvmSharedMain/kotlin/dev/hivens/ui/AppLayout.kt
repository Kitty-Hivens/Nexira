package dev.hivens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.hivens.about.page.api.AboutPage
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.home.page.api.HomePage
import dev.hivens.library.page.api.LibraryPage
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.Show
import dev.hivens.profile.page.api.ProfilePage
import dev.hivens.settings.page.api.SettingsPage
import dev.hivens.ui.chrome.LocalWindowClass
import dev.hivens.ui.chrome.rememberWindowClass
import dev.hivens.pack.ui.kit.LocalLinkFollower
import dev.hivens.ui.host.CompositionWindows
import dev.hivens.ui.host.hostService
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.ui.screens.*
import dev.hivens.ui.theme.Backdrop
import dev.hivens.ui.theme.LocalPlane
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.Plane
import dev.hivens.ui.focus.releaseFocusOnPress
import dev.hivens.ui.widgets.Commands
import dev.hivens.ui.widgets.MisplacedWidget
import dev.hivens.ui.widgets.Sources
import dev.hivens.ui.widgets.backdrop.BackdropKeys
import dev.hivens.wardrobe.page.api.WardrobePage
import dev.hivens.widget.api.CompositionKeys
import dev.hivens.widget.api.LocalMisplacedWidget
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.ProvideScoped
import dev.hivens.widget.api.ProvideScopedCommand
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.rememberLatestCommand
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.Composition as CompositionRecord
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.WidgetInstance
import kotlinx.coroutines.flow.MutableStateFlow
import dev.hivens.catalogue.kit.rememberNavigatingLinkFollower
import dev.hivens.catalogue.kit.LocalCatalogueSearch
import dev.hivens.catalogue.kit.rememberShellCatalogueSearch

// ─── Layout ──────────────────────────────────────────────────────────────────

@Composable
fun AppLayout(
    /** The composition the window draws, by its name in the document. */
    composition: CompositionName,
) {
    val windowClass = rememberWindowClass()
    // The page shown and what shows one, as the pages module answers them, nothing where it is not brought in.
    val shown = rememberScopedSource(PagesKeys.Shown).valueOrNull()
    val show = rememberShow()

    // Transparent only over a picture the composition's backdrop says it shows, so the page's colour shows where there
    // is none, or no backdrop at all. Everything inside is told which of the two it sits on, so a plane over a picture
    // knows it is over one.
    val overWallpaper = rememberScopedSource(BackdropKeys.Behind).valueOrNull() == Backdrop.Wallpaper
    val rowBackground = if (overWallpaper) Color.Transparent else NxColor.page
    val page = Plane(step = 0, color = NxColor.page, over = if (overWallpaper) Backdrop.Wallpaper else Backdrop.Page)

    // The interface as a document: the person's own where they have one, the standard one where not.
    val store: DocumentStore = hostService()
    val document by store.document.collectAsState()

    // The config the composition draws: the one the document starts it on.
    val config = document.compositions[composition]?.start ?: return

    // The config drawn and the windows the composition owns, put over the composition's
    // level, which AppRoot made around everything it draws. Everything else a widget reads
    // here, the history and the session among it, the level makes for itself. The editor
    // is a resident of the composition, drawn by the config view with the rest.
    ProvideComposition(config) {
        // Links that point at a project the launcher can draw stop going out to a
        // browser from here down, and a project's tags open the catalogue. Provided
        // at the shell rather than per surface, so a markdown body, a page header and
        // a rail widget follow the same rule.
        CompositionLocalProvider(
            LocalLinkFollower provides rememberNavigatingLinkFollower(),
            LocalCatalogueSearch provides rememberShellCatalogueSearch(shown, show),
            LocalPlane provides page,
            LocalWindowClass provides windowClass,
        ) {
            ConfigView(
                name     = composition,
                document = document,
                config   = config,
                modifier = Modifier.fillMaxSize().background(rowBackground).releaseFocusOnPress(),
            )
        }
    }
}

/**
 * Puts over the composition's level for [content] the [config] it draws, where it stands
 * (the screen its pages show, which a widget's condition of where it is shown is read
 * against), and the windows the composition owns: which are open, and the
 * commands that open and close them, drawn here so that they go when the composition goes.
 * Each command is one object for the composition's life that runs the latest lambda it was
 * handed, so a reader does not recompose because the shell did.
 *
 * Widgets that cannot stand without what they read draw the placeholder for a widget
 * that stands where something it reads has no answer, which is also put here.
 */
@Composable
internal fun ProvideComposition(config: ConfigId, content: @Composable () -> Unit) {
    val store: DocumentStore = hostService()
    val document by store.document.collectAsState()
    // The document is read as it is when a window is asked for, so a document changed by an edit does not make the
    // windows anew and close the ones open.
    val owned = remember(store) { CompositionWindows { store.document.value } }
    val openOwned by owned.open.collectAsState()
    ProvideScoped(CompositionKeys.Config, config) {
    ProvideWhere {
    ProvideScoped(CompositionKeys.Windows, openOwned) {
    ProvideScopedCommand(CompositionKeys.ShowWindow, rememberLatestCommand<CompositionName> { owned.show(it) }) {
    ProvideScopedCommand(CompositionKeys.CloseWindow, rememberLatestCommand(owned::close)) {
        CompositionLocalProvider(LocalMisplacedWidget provides MisplacedWidget) {
            content()
            OwnedWindows(document, owned)
        }
    }
    }
    }
    }
    }
}

/**
 * Puts over the composition's level for [content] where it stands: the screen the pages show, which a widget's
 * condition of where it is shown is read against. Nowhere where nothing shows pages.
 */
@Composable
internal fun ProvideWhere(content: @Composable () -> Unit) {
    val shown = rememberScopedSource(PagesKeys.Shown).valueOrNull()?.screen
    val where = remember(shown) { setOfNotNull(shown?.value) }
    ProvideScoped(CompositionKeys.Where, where, content)
}

/** What shows a page of the composition this level is, one function for the composition's life, doing nothing where no module shows pages. */
@Composable
internal fun rememberShow(): (Show) -> Unit {
    val command = rememberScopedCommand(PagesKeys.Show)
    val latest by rememberUpdatedState(command)
    return remember { { latest?.invoke(it) } }
}

/**
 * Hands the composition's level what the document says of the composition [name]: its name, the config it starts on,
 * the configs it has and its whole record, as the document changes. Into the level itself rather than over it, so what a module makes
 * there reads them as it makes it: the history module keeps a composition's history by its name, and the pages module
 * reads the screen it starts on from the pages host in the record.
 */
@Composable
internal fun ProvideCompositionFacts(name: CompositionName, document: Document) {
    val level = LocalScope.current?.nearest(ScopeLevel.Composition) ?: return
    val composition = document.compositions[name] ?: return
    val facts = remember(level, name, composition.start) { CompositionFacts(level, name, composition) }
    SideEffect {
        facts.configs.value = composition.configs.keys
        facts.record.value = composition
    }
}

/** What [ProvideCompositionFacts] put into [level], taken out again when it leaves the composition. */
private class CompositionFacts(level: WidgetScope, name: CompositionName, record: CompositionRecord) : RememberObserver {
    val configs = MutableStateFlow(record.configs.keys)
    val record = MutableStateFlow(record)

    private val handles = listOf(
        level.provide(CompositionKeys.Name, name),
        level.provide(CompositionKeys.Start, record.start),
        level.provideSource(CompositionKeys.Configs, flowSource(this.configs)),
        level.provideSource(CompositionKeys.Record, flowSource(this.record)),
    )

    override fun onRemembered() = Unit
    override fun onForgotten() = close()
    override fun onAbandoned() = close()

    private fun close() = handles.forEach { it.close() }
}

// ─── Sidebar ─────────────────────────────────────────────────────────────────

@Composable
fun AppSidebar(
    /** The left region, whose slots the rail's entries stand in. */
    instance: WidgetInstance,
    isAuthenticated: Boolean,
    onSection: (ScreenId) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier.width(64.dp).fillMaxHeight(),
) {
    val consoleVisible = rememberScopedSource(ConsoleKeys.Visible).valueOrNull() == true
    val setConsoleVisible = rememberScopedCommand(ConsoleKeys.SetVisible)

    // Puppet: sidebar navigation.
    PuppetClick("nav.home")     { onSection(HomePage.Screen) }
    PuppetClick("nav.library")  { onSection(LibraryPage.Screen) }
    PuppetClick("nav.browse")   { onSection(BrowsePage.Screen) }
    PuppetClick("nav.profile") { onSection(ProfilePage.Screen) }
    PuppetClick("nav.wardrobe") { onSection(WardrobePage.Screen) }
    PuppetClick("nav.settings") { onSection(SettingsPage.Screen) }
    PuppetClick("nav.about")    { onSection(AboutPage.Screen) }
    PuppetClick("nav.console")  { setConsoleVisible?.invoke(!consoleVisible) }
    if (isAuthenticated) {
        PuppetClick("nav.logout") { onLogout() }
    }

    // No plane of its own: the rail's NxSurface wrapper (ShellLeftRegion) owns the background, so its own opacity and
    // blur drive the matte, and the region applies the system insets.
    Column(
        modifier            = modifier.fillMaxHeight().padding(vertical = 4.dp).selectableGroup(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Items sit flush (spacing 0) so the rail is one contiguous column
        // of clickable slots with no dead gap between buttons. Each NavSlot
        // is taller than its icon and centers it, so the breathing room is
        // the slot's own padding -- and stays clickable. No leading spacer
        // for the same reason; fillMaxWidth keeps the slot's Column at rail
        // width so items center.
        // Scrolls when the window is shorter than the rail's content, which a phone held
        // sideways is: the bottom group was cut off with no way to reach it. When it fits,
        // the minimum height keeps the top group up and the bottom group down as before.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                SlotRenderer(instance, SlotId("top"), Modifier.fillMaxWidth(), spacing = 0.dp)
                Column(Modifier.fillMaxWidth()) {
                    SlotRenderer(instance, SlotId("bottom"), Modifier.fillMaxWidth(), spacing = 0.dp)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
