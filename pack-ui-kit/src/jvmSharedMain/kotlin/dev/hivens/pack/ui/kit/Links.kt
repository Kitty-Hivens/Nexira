package dev.hivens.pack.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import dev.hivens.widget.api.SystemKeys
import dev.hivens.widget.api.rememberScopedCommand
import org.slf4j.LoggerFactory
import java.net.URI
import java.util.Locale

/**
 * True when [url] is safe to hand to the platform opener.
 *
 * Only http and https. These links arrive in pack descriptions and mod
 * metadata -- text a third party wrote -- and `Desktop.browse` passes whatever
 * it gets to the system handler, which acts on `file:`, `smb:` and every
 * scheme some installed application has registered for. A link that reads like
 * a homepage should not be able to open a local file or reach for a network
 * share, and the user sees the label, not the target.
 */
fun isBrowsableUrl(url: String): Boolean {
    val scheme = runCatching { URI(url) }.getOrNull()?.scheme?.lowercase(Locale.ROOT) ?: return false
    return scheme == "http" || scheme == "https"
}

/** Hands a link to [open] when it is http(s) and refuses it otherwise. Best effort, never throws into the UI. */
fun openInBrowser(url: String, open: (String) -> Unit) {
    if (!isBrowsableUrl(url)) {
        LoggerFactory.getLogger("HtmlRender").warn("Refusing to open a link that is not http(s): {}", url.take(120))
        return
    }
    open(url)
}

/**
 * Opens a link in the person's browser through the host's [SystemKeys.OpenUrl], behind the gate of [openInBrowser],
 * or null where the host does not answer the key.
 */
@Composable
fun rememberBrowserOpener(): ((String) -> Unit)? {
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl) ?: return null
    return remember(openUrl) { { url: String -> openInBrowser(url, openUrl) } }
}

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
