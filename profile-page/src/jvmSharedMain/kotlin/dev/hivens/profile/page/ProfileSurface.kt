package dev.hivens.profile.page
import dev.hivens.ui.nx.NxSpinner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import dev.hivens.i18n.api.strings
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.ui.puppet.PuppetScreen
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.SystemKeys
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.ui.theme.NxColor

// The page as the pages draw it, for the session the launcher is signed in as. Not removable, which keeps it out of the
// palette, and with no arrival of its own, since the page that holds it arrives.
@Widget(id = "screen.profile", enter = "none", removable = false, slots = ["nav", "skin", "account", "signin"])
@Composable
fun ProfileScreenWidget(instance: WidgetInstance) {
    val state = rememberScopedSource(AccountKeys.Session).valueOrNull()
    ProfileSurface(instance, session = (state as? SessionState.SignedIn)?.session, authResolving = state is SessionState.Resolving)
}

/** Under this width the category list stacks above the section instead of standing beside it. */
private val STACK_BELOW = 560.dp

// profile surface composable. What the profile config holds.
// Slots: `nav` (left rail, fixed width), `signin` (right pane, the login
// form when signed out / credential management when signed in), `account`
// (right pane, the skin-forward identity hero when signed in). The `skin`
// slot stays seeded but unrendered -- its widget is dormant until a
// dedicated skin screen is built; the skin now leads the Account tab.
// Header title stays in surface chrome -- a per-screen invariant the user
// cannot meaningfully remove without losing the screen's identity. The inner
// frame is a panel, matching the Settings frame.
//
// Only one of `signin` / `account` renders at a time; the inactive slot is
// unmounted so the editor's chrome decorator does not paint phantom chrome
// around the hidden section.
//
// While startup auto-login is still resolving ([authResolving]) the card
// shows a spinner instead of mounting the sign-in form -- the same Loading
// treatment Home gives, so the ~1s credential check doesn't flash a full
// login form at an already signed-in user.
//
// No verticalScroll on the right pane. A scroll modifier hands
// children a maxHeight = Infinity constraint, and LazyList-based
// widgets (CompactNewsFeed, LibraryBody, ...) abort with an
// `infinity maximum height` IllegalStateException. Without scroll,
// the parent Column distributes its bounded height among non-
// weighted children, so any widget the user drops via the editor
// renders. Trade-off: a stack of fixed-height widgets exceeding
// the pane overflows off-screen; the user resets the surface to
// recover.
@Composable
fun ProfileSurface(
    instance: WidgetInstance,
    session: SessionView?,
    authResolving: Boolean,
) {
    val s = strings(ProfilePageModule.ID)
    val skins = profileSkins()
    // The page's own, shared with the nav that picks it. Drawn outside any page,
    // which only a test does, the surface keeps one of its own.
    val selection = rememberScopedSource(ProfileSelectionSource).valueOrNull() ?: remember { ProfileSelection() }
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)

    // Puppet handlers stay at surface scope so automation drivers can invoke
    // them regardless of the active tab. Skin refresh / top-up are signed-in
    // only, so they no-op without a session.
    PuppetScreen("Profile")
    PuppetClick("profile.refreshSkin") { session?.let { skins?.skins?.invalidate(it.name) } }
    PuppetClick("profile.topUp", enabled = openUrl != null) { openUrl?.invoke("https://smartycraft.ru/cabinet") }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        // Title lives in the top-bar breadcrumb now -- no in-screen duplicate.
        NxSurface(
            kind     = SurfaceKind.Panel,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            if (authResolving && session == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    NxSpinner(
                        color       = NxColor.wash(NxColor.lead(), 0.35f),
                        modifier    = Modifier.size(28.dp),
                        strokeWidth = 2.dp,
                    )
                }
            } else {
                // By the room the pane has: a 200dp list beside a section leaves the section
                // a hundred and a bit on a phone, so below this the list goes on top of it.
                BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
                    val stacked = maxWidth < STACK_BELOW
                    // The slot ids are historical: "account" hosts the SmartyCraft
                    // section, "signin" the Microsoft one. Reused as-is so the
                    // bundled layout + reconcile stay untouched.
                    @Composable
                    fun Section(modifier: Modifier) = when (selection.category) {
                        ProfileCategory.SmartyCraft -> SlotRenderer(instance, SlotId("account"), modifier)
                        ProfileCategory.Microsoft -> SlotRenderer(instance, SlotId("signin"), modifier)
                    }
                    if (stacked) {
                        Column(Modifier.fillMaxSize()) {
                            SlotRenderer(instance, SlotId("nav"), Modifier.fillMaxWidth().height(IntrinsicSize.Min))
                            Section(Modifier.weight(1f).fillMaxWidth())
                        }
                    } else {
                        Row(Modifier.fillMaxSize()) {
                            SlotRenderer(instance, SlotId("nav"), Modifier.width(200.dp).fillMaxHeight())
                            Section(Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
        }
    }
}
