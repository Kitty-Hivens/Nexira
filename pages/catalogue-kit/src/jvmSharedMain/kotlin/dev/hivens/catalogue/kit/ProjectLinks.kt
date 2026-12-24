package dev.hivens.catalogue.kit

import dev.hivens.system.api.SystemKeys
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.catalogue.pack.page.api.CataloguePackPage
import dev.hivens.launcher.sources.EngineSources
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.scope.rememberScopedCommand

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
    val browse = rememberScopedCommand(SystemKeys.OpenUrl)
    val show = rememberScopedCommand(PagesKeys.Show)
    return remember(browse, show) {
        { url: String, intoInstanceId: String? ->
            val target = linkTarget(url, intoInstanceId)
            if (target != null && show != null) show(target) else browse?.invoke(url)
        }
    }
}
