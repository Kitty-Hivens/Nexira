@file:OptIn(HostApi::class)

package dev.hivens.rails

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalScope
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.services.HostApi
import dev.hivens.services.NoServices
import dev.hivens.services.ScopeLevel
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals

@Tag("integration")
class SignOutEntryTest {

    @Test
    fun `the sign-out keeps its place whoever is signed in, so nothing beside it moves`() {
        val session = MutableStateFlow<SessionState>(SessionState.Resolving)
        val sources = SourceRegistry().apply { register(AccountKeys.Session, flowSource(session)) }
        val commands = CommandRegistry().apply { registerFactory(AccountKeys.AskSignOut) { command<Unit> { } } }
        val window = LevelScope.app(sources, NoServices, Dispatchers.Unconfined, commands).child(ScopeLevel.Window)
        val entry = WidgetInstance(WidgetKind("nav.entry"), "sign-out", props = JsonObject(mapOf("target" to JsonPrimitive("Logout"))))
        val heights = ArrayList<Int>()
        TestScene(100, 200, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                CompositionLocalProvider(LocalSourceRegistry provides sources, LocalCommandRegistry provides commands, LocalScope provides window) {
                    Column(Modifier.width(64.dp).onSizeChanged { heights += it.height }) { NavEntry(entry) }
                }
            }
        }.use { scene ->
            for (state in listOf(SessionState.SignedOut, SessionState.SignedIn(SessionView("Steve", "", "someone", offline = false)), SessionState.SignedOut)) {
                session.value = state
                val _ = scene.settle(4)
            }
        }
        window.close()
        assertEquals(listOf(54), heights, "one height, taken once")
    }
}
