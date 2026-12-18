package dev.hivens.ui.chrome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import dev.hivens.about.page.api.AboutPage
import dev.hivens.background.page.api.BackgroundPage
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.OpenProject
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.catalogue.api.packTargetKey
import dev.hivens.catalogue.pack.page.api.CataloguePackPage
import dev.hivens.home.page.api.HomePage
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.api.Strings
import dev.hivens.library.page.api.LibraryPage
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.packs.api.PackKeys
import dev.hivens.pages.api.HistoryEntry
import dev.hivens.pages.api.PagesKeys
import dev.hivens.profile.page.api.ProfilePage
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.projectbuild.page.api.ProjectBuildPage
import dev.hivens.settings.page.api.SettingsPage
import dev.hivens.theme.picker.page.api.ThemePickerPage
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.wardrobe.page.api.WardrobePage
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

/**
 * The label of a crumb nothing has to be looked up for, or null where it has: a pack and a project are called
 * what they are called, and a screen a module brought what that module's words call it. Pure, so the mapping is
 * checked whole.
 */
fun staticCrumbLabel(entry: HistoryEntry, s: Strings): String? = when (entry.screen) {
    HomePage.Screen         -> s.text("crumbHome")
    LibraryPage.Screen      -> s.text("libraryHeaderTitle")
    BrowsePage.Screen       -> s.text(if (BrowsePage.Into.read(entry.opened) == null) "browseTitle" else "contentFindProjects")
    ProfilePage.Screen      -> s.text("profileTitle")
    WardrobePage.Screen     -> s.text("wardrobeTitle")
    SettingsPage.Screen     -> s.text("settingsTitle")
    ThemePickerPage.Screen       -> s.text("themePickerTitle")
    AboutPage.Screen        -> s.text("aboutTitle")
    AboutPage.Licenses      -> s.text("licensesTitle")
    BackgroundPage.Screen   -> s.text("backgroundTitle")
    PackVersionsPage.Screen -> s.text("packVersionsTitle")
    // The entry carries the build's own number, so this one needs nothing fetched.
    ProjectBuildPage.Screen        -> ProjectBuildPage.Build.read(entry.opened)?.versionNumber.orEmpty()
    else                         -> null
}

/**
 * What a project page is called before anything has been fetched, and if nothing
 * ever is.
 *
 * A file answers with its own name minus the extension, which is what the reader
 * clicked and is recognisable even when the catalogue has never heard of it. A
 * catalogue entry answers with its id, which is usually the slug and reads as a
 * name.
 */
private fun modFallbackLabel(target: ProjectTarget): String = when (target) {
    is ProjectTarget.Catalogue -> target.projectId
    is ProjectTarget.Installed -> target.fileName.substringBeforeLast('.')
}

/**
 * Human label for a breadcrumb segment. A pack's page is named by the pack (installed
 * pack via the repository, a source's via the catalogue) and not by its raw id, which
 * stands in until the name loads and where it never does. Everything else is the
 * synchronous [staticCrumbLabel].
 */
@Composable
fun rememberCrumbLabel(entry: HistoryEntry): String {
    val s = nexiraStrings()
    staticCrumbLabel(entry, s)?.let { return it }
    return when (entry.screen) {
        PackPage.Screen -> installedCrumb(PackPage.Pack.read(entry.opened).orEmpty())
        CataloguePackPage.Screen -> CataloguePackPage.Pack.read(entry.opened)?.let { catalogueCrumb(it.origin, it.packId) }.orEmpty()
        ProjectPage.Screen -> ProjectPage.Project.read(entry.opened)?.let { modCrumb(it) }.orEmpty()
        // A screen a module brought, in that module's own words. One whose module went
        // while it was open says so rather than naming nothing.
        else -> {
            val words = LocalTranslator.current
            rememberScopedSource(PagesKeys.Screens).valueOrNull()?.firstOrNull { it.id == entry.screen }
                ?.let { words.strings(it.owner).text(it.title) }?.ifBlank { null } ?: s.text("screenMissing")
        }
    }
}

/**
 * An installed pack's name, followed: read once, this crumb kept the name the pack had
 * when it was first shown. The rename happens in place, without navigating, and the top
 * bar is chrome that is never disposed, so only visiting a different pack could ever fix
 * it. The registry always has a value, so there is no loading state to pass through, and
 * an id the registry does not hold is a pack that is gone, with the id its honest label.
 */
@Composable
private fun installedCrumb(id: String): String {
    val packs = rememberScopedSource(PackKeys.Library).valueOrNull().orEmpty()
    return packs.firstOrNull { it.id == id }?.name ?: id
}

/**
 * A project page's title, taken from what the page itself published rather than
 * fetched a second time.
 *
 * Guarded on the target, because the trail can hold an entry that is not the
 * screen on top: an unguarded read would label every project crumb with whatever
 * page is open now. A page already left answers with the name it had, and one
 * never loaded with the route's own name, which is what the reader clicked.
 */
@Composable
private fun modCrumb(target: ProjectTarget): String {
    val open = rememberScopedSource(CatalogueKeys.OpenProject).valueOrNull()
    val names = rememberScopedSource(CatalogueKeys.Names).valueOrNull().orEmpty()
    return modCrumbLabel(target, open, names)
}

/**
 * Only an answer is a name. A page still waiting publishes the route's own id as
 * its title, and taken from there it covered the name a visit before had left in
 * [names] until the page had heard back.
 */
internal fun modCrumbLabel(target: ProjectTarget, open: OpenProject?, names: Map<String, String>): String =
    open?.takeIf { it.targetKey == target.key && !it.pending }?.title
        ?: names[target.key]
        ?: modFallbackLabel(target)

/**
 * A catalogue pack's title, from what its page published, the way a project crumb
 * is. Asking the catalogue for the page a second time cost a whole page read per
 * visit, a Modrinth pack's every build and its team included. The id stands in until
 * the page has read the pack, and for one it never could.
 */
@Composable
private fun catalogueCrumb(origin: String, id: String): String {
    val names = rememberScopedSource(CatalogueKeys.Names).valueOrNull().orEmpty()
    return names[packTargetKey(origin, id)] ?: id
}
