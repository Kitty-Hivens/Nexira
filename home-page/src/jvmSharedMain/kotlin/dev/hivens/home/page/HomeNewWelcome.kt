package dev.hivens.home.page

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SessionState
import dev.hivens.i18n.api.strings
import dev.hivens.widget.api.rememberProps
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable
import dev.hivens.ui.theme.NxInk

@Serializable
data class WelcomeProps(
    // Blank keeps the localized, name-personalized greeting; a non-blank
    // value is the user's own banner text (single language, by choice).
    @PropLabel("widget.home.new.welcome.customGreeting") val customGreeting: String = "",
    @PropLabel("widget.home.new.welcome.showSubtitle") val showSubtitle: Boolean = true,
)

// Greeting banner. Personalizes with the authenticated player name;
// in unauthenticated / loading states the welcome stays generic so the
// banner does not flicker between greetings during login.
@Widget(
    id = "home.new.welcome",
    enter = "rise",
    displayName = "widget.home.new.welcome",
    propsClass = WelcomeProps::class,
    needs = ["app.state"],
)
@Composable
fun HomeNewWelcome(instance: WidgetInstance) = NxSurface(SurfaceKind.Panel, borderWidthDp = 0f) {
    HomeNewWelcomeBody(instance)
}

@Composable
private fun HomeNewWelcomeBody(instance: WidgetInstance) {
    val p = instance.rememberProps<WelcomeProps>()
    val appState = rememberScopedSource(AccountKeys.Session).valueOrNull() ?: return
    val s = strings(HomePageModule.ID)
    val playerName = (appState as? SessionState.SignedIn)?.session?.name

    // No plane of its own. The widget's surface is declared in the layout and painted
    // by the kernel, so the editor's surface rows move THIS card rather than adding a
    // second one behind it.
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        NxText(
            text       = when {
                p.customGreeting.isNotBlank() -> p.customGreeting
                playerName != null            -> s.text("homeWelcomeGreeting", playerName)
                else                          -> s.text("appName")
            },
            style      = NxType.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color      = NxInk.main,
        )
        if (p.showSubtitle) {
            Spacer(Modifier.height(4.dp))
            NxText(
                text  = s.text("homeWelcomeSubtitle"),
                style = NxType.bodySmall,
                color = NxInk.quiet,
            )
        }
    }
}
