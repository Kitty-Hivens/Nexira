package dev.hivens.rails

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SessionState
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.section
import dev.hivens.rails.api.RailSelection
import dev.hivens.rails.api.RailsKeys
import dev.hivens.rails.api.rememberRailSection
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxRailGlyph
import dev.hivens.ui.nx.NxRailItem
import dev.hivens.ui.nx.NxRailMark
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status
import dev.hivens.ui.theme.toWidgetColorOrNull
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What a `nav.entry` does, by the name saved documents hold. */
@Serializable
enum class NavTarget { Home, Browse, Profile, Wardrobe, Settings, About, Console, Logout }

@Serializable
data class NavEntryProps(
    val target: NavTarget = NavTarget.Home,
)

@Serializable
data class ScreenLinkProps(
    /** The id of the screen this opens. */
    val screen: String = "",
)

/**
 * The screen an entry of a saved document means by this, by its id. Any other screen is opened by a `nav.screen`, which
 * holds the id itself. Null for an entry that opens none.
 */
val NavTarget.screen: ScreenId?
    get() = when (this) {
        NavTarget.Home -> ScreenId("home")
        NavTarget.Browse -> ScreenId("browse")
        NavTarget.Profile -> ScreenId("profile")
        NavTarget.Wardrobe -> ScreenId("wardrobe")
        NavTarget.Settings -> ScreenId("settings")
        NavTarget.About -> ScreenId("about")
        NavTarget.Console, NavTarget.Logout -> null
    }

private val NavTarget.icon: IconKey
    get() = when (this) {
        NavTarget.Home -> NxIcon.Home
        NavTarget.Browse -> NxIcon.Search
        NavTarget.Profile -> NxIcon.Person
        NavTarget.Wardrobe -> IconKey.named("checkroom")
        NavTarget.Settings -> NxIcon.Settings
        NavTarget.About -> NxIcon.Info
        NavTarget.Console -> IconKey.named("terminal")
        NavTarget.Logout -> NxIcon.ExitToApp
    }

/** Whether the document names a target there is none of, the library of an earlier build say. Its props read as the default, a second Home. */
internal fun WidgetInstance.leadsNowhere(): Boolean {
    val named = (props["target"] as? JsonPrimitive)?.contentOrNull ?: return false
    return NavTarget.entries.none { it.name == named }
}

/**
 * One entry of a rail: a screen, the console's window or signing out. The console and the sign-out are not needs of it,
 * since the entries that open screens stand without either.
 */
@Widget(id = "nav.entry", displayName = "widget.nav.entry", propsClass = NavEntryProps::class, needs = ["pages.shown", "nav.show"])
@Composable
fun NavEntry(instance: WidgetInstance) {
    if (instance.leadsNowhere()) return
    val target = instance.rememberProps<NavEntryProps>().target
    val screen = target.screen
    when {
        screen != null -> ScreenEntry(instance, screen, target.icon)
        target == NavTarget.Console -> {
            val visible = rememberScopedSource(ConsoleKeys.Visible).valueOrNull() ?: return
            val setVisible = rememberScopedCommand(ConsoleKeys.SetVisible) ?: return
            NavSlot(target.icon, active = visible, outlineSwap = true) { setVisible(!visible) }
        }
        else -> {
            val session = rememberScopedSource(AccountKeys.Session).valueOrNull() ?: return
            // Asks first, through the window's sign-out question.
            val signOut = rememberScopedAction(AccountKeys.AskSignOut) ?: return
            // Keeps its place while nobody is signed in, or every sign-in and sign-out would move the entries beside it.
            val somebody = session is SessionState.SignedIn
            NavSlot(
                target.icon, active = false, iconTint = NxColor.status(Status.Error).copy(alpha = 0.75f).takeIf { somebody },
                enabled = somebody, onClick = signOut,
            )
        }
    }
}

/** An entry that opens one screen, whichever module brought it, wearing that screen's icon. A screen that is gone draws nothing. */
@Widget(id = "nav.screen", displayName = "widget.nav.screen", propsClass = ScreenLinkProps::class, needs = ["pages.screens", "nav.show"])
@Composable
fun NavScreenLink(instance: WidgetInstance) {
    val id = ScreenId(instance.rememberProps<ScreenLinkProps>().screen)
    val screen = rememberScopedSource(PagesKeys.Screens).valueOrNull()?.firstOrNull { it.id == id } ?: return
    ScreenEntry(instance, id, ScreenIcons.of(screen.icon.orEmpty()))
}

@Composable
private fun ScreenEntry(instance: WidgetInstance, screen: ScreenId, icon: IconKey) {
    val show = rememberScopedCommand(PagesKeys.Show) ?: return
    val screens = rememberScopedSource(PagesKeys.Screens).valueOrNull().orEmpty()
    // Nothing to lead to. Where nobody lists the screens, a preview say, the entry is drawn all the same.
    if (screens.isNotEmpty() && screens.none { it.id == screen }) return
    val start = rememberScopedSource(PagesKeys.Start).valueOrNull()
    val shown = rememberScopedSource(PagesKeys.Shown).valueOrNull()?.page
    val active = rememberRailSection(instance.instanceId, page = screen.value, shown = shown)
    NavSlot(icon, active, outlineSwap = true) { show(screen.section(start, screens)) }
}

/** A glyph on the rail, marked as the rail it stands in marks its entries. [outlineSwap] draws an idle one as an outline, unless the rail says otherwise. */
@Composable
internal fun NavSlot(icon: IconKey, active: Boolean, iconTint: Color? = null, outlineSwap: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val selection = rememberScopedSource(RailsKeys.Selection).valueOrNull() ?: RailSelection()
    val accent = selection.accent.toWidgetColorOrNull() ?: NxColor.lead()
    NxRailItem(active, onClick, enabled = enabled, mark = NxRailMark.valueOf(selection.mark.name), accent = accent, highlight = selection.hoverHighlight) {
        NxRailGlyph(icon, active, enabled = enabled, accent = accent, outlined = outlineSwap && selection.outlineIcons, tint = iconTint)
    }
}
