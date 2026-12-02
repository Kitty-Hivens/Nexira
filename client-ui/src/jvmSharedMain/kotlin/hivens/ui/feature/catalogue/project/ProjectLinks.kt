package hivens.ui.feature.catalogue.project

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import hivens.catalogue.api.ProjectTarget
import hivens.catalogue.pack.page.api.CataloguePackPage
import hivens.launcher.sources.EngineSources
import hivens.pages.api.PagesKeys
import hivens.pages.api.Show
import hivens.project.page.api.ProjectPage
import hivens.ui.render.rememberBrowserOpener
import hivens.widget.api.rememberScopedCommand

/**
 * The catalogue's own project routes, as they appear in a URL.
 *
 * Modrinth types its project pages by what the project IS, and every one of them
 * is a page this launcher can draw itself. Anything else under the same host --
 * a user, a collection, the settings -- is not, and goes out to a browser like
 * any other address.
 */
private val PROJECT_ROUTES = setOf("mod", "plugin", "datapack", "resourcepack", "shader", "modpack")

/**
 * A catalogue project a URL points at: its slug, and whether it is a modpack, which
 * opens as a pack rather than as a project to install into one.
 */
data class ModrinthLink(val slug: String, val modpack: Boolean)

/**
 * The project a catalogue URL points at, or null when it points at anything else.
 *
 * Deliberately tolerant about the shape of the address and strict about the host:
 * a link is followed into the app only when it is certain what it leads to, and
 * a guess that lands a reader on the wrong page is worse than a browser window.
 */
fun modrinthProjectLink(url: String): ModrinthLink? {
    val withoutScheme = url.substringAfter("://", url)
    val host = withoutScheme.substringBefore('/').removePrefix("www.").lowercase()
    if (host != "modrinth.com") return null
    val path = withoutScheme.substringAfter('/', "").substringBefore('?').substringBefore('#')
    val parts = path.split('/').filter { it.isNotBlank() }
    val route = parts.firstOrNull()?.lowercase()
    if (parts.size < 2 || route !in PROJECT_ROUTES) return null
    // `/mod/sodium` and `/mod/sodium/versions` both name the same project; only
    // the slug decides where the reader lands.
    val slug = parts[1].takeIf { it.isNotBlank() } ?: return null
    return ModrinthLink(slug, modpack = route == MODPACK_ROUTE)
}

/** [modrinthProjectLink]'s slug alone. */
fun modrinthProjectSlug(url: String): String? = modrinthProjectLink(url)?.slug

private const val MODPACK_ROUTE = "modpack"

/**
 * A project's own address in the catalogue.
 *
 * The route is `mod` whatever the project actually is: the catalogue answers an
 * id under any of its project routes, and this address exists to be handed
 * straight back to [modrinthProjectSlug], not to be shown to anybody.
 */
fun projectUrl(projectId: String): String = "https://modrinth.com/mod/$projectId"

/**
 * How a link is followed here: the address, and the pack a project it opens should
 * install into, when the page holding the link has one.
 *
 * A composition local rather than something pulled out of the graph, because the
 * callers are a markdown body and two rail widgets, and a widget must be able to
 * DRAW without an application around it -- a render sheet stands one up from
 * fixtures and has no navigation to offer it.
 *
 * Nothing by default, which [rememberLinkFollower] reads as the browser, which is
 * what a link does when nothing claims it. The shell provides the version that
 * keeps a reader inside the app.
 */
val LocalLinkFollower: ProvidableCompositionLocal<((url: String, intoInstanceId: String?) -> Unit)?> =
    compositionLocalOf { null }

/**
 * Follows a link the way a reader expects: a mod opens as a page HERE, everything
 * else opens where links open.
 *
 * The launcher draws project pages of its own now, so handing a link to one out
 * to a browser sends the reader out of the app to read a page the app was already
 * able to show them. [intoInstanceId] is the pack the page holding the link
 * installs into, and the page a link opens installs into it too: without it a
 * dependency followed from a pack's mod offered no install, or asked for a pack
 * the reader had already chosen.
 */
@Composable
fun rememberLinkFollower(intoInstanceId: String? = null): (String) -> Unit {
    val follow = LocalLinkFollower.current
    val browse = rememberBrowserOpener()
    return remember(follow, browse, intoInstanceId) {
        { url: String -> if (follow != null) follow(url, intoInstanceId) else browse?.invoke(url) }
    }
}

/**
 * Where a link leads inside the app, or null for an address the app does not draw.
 * A modpack opens on its pack page, which installs it as a pack of its own rather
 * than into [intoInstanceId]. Telling a Modrinth address apart is still the shell's,
 * until a source can claim the addresses it serves.
 */
fun linkTarget(url: String, intoInstanceId: String?): Show? {
    val link = modrinthProjectLink(url) ?: return null
    return if (link.modpack) {
        CataloguePackPage.show(EngineSources.Modrinth.id, link.slug)
    } else {
        ProjectPage.show(ProjectTarget.Catalogue(link.slug, intoInstanceId))
    }
}

/**
 * The shell's own follower: a catalogue project becomes a navigation, a modpack to
 * its pack page, and anything else goes out to the browser through the same gate as
 * any link, since the address comes from a third party's description.
 */
@Composable
fun rememberNavigatingLinkFollower(): (url: String, intoInstanceId: String?) -> Unit {
    val browse = rememberBrowserOpener()
    val show = rememberScopedCommand(PagesKeys.Show)
    return remember(browse, show) {
        { url: String, intoInstanceId: String? ->
            val target = linkTarget(url, intoInstanceId)
            if (target != null && show != null) show(target) else browse?.invoke(url)
        }
    }
}
