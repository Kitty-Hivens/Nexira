package dev.hivens.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.RemovalView
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SignInFlow
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.profile.page.ProfilePageModule
import dev.hivens.profile.page.ProfileSurface
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalScope
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.services.ScopeLevel
import dev.hivens.themes.Themes
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.rememberWindowLayers
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.widgets.ChildLevel
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.widgets
import dev.hivens.widget.model.SlotContent
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

/** What is typed into the sign-in form stays when the window goes between the profile page's wide and narrow layouts. */
@Tag("integration")
class SignInFormResizeTest {

    private val data = SourceRegistry().apply {
        register(AccountKeys.Session, flowSource(MutableStateFlow<SessionState>(SessionState.SignedOut)))
        register(AccountKeys.Accounts, flowSource(MutableStateFlow<List<AccountView>>(emptyList())))
        register(AccountKeys.SignIns, flowSource(MutableStateFlow<Map<String, SignInFlow>>(emptyMap())))
        register(AccountKeys.Providers, flowSource(MutableStateFlow(listOf(ProviderView("smartycraft", "SmartyCraft", ProviderView.PASSWORD)))))
        register(AccountKeys.Remember, flowSource(MutableStateFlow(false)))
        register(AccountKeys.Removals, flowSource(MutableStateFlow(emptyMap<String, RemovalView>())))
    }

    private val commands = CommandRegistry().apply {
        register(AccountKeys.SignInPassword, command { })
        register(AccountKeys.SignInDeviceCode, command { })
        register(AccountKeys.SignInOffline, command { })
        register(AccountKeys.SignInCode, command { })
        register(AccountKeys.CancelSignIn, command { })
        register(AccountKeys.SetRemember, command { })
        register(AccountKeys.RemoveAccount, command { })
        register(AccountKeys.SignOut, command { })
        register(AccountKeys.UploadSkin, command { })
    }

    private val app: LevelScope = testGraph { graph ->
        single { LevelScope.app(data, graph.app, Dispatchers.Unconfined, commands) }
    }.get()

    private val words = NexiraStrings.engine(null, "en").apply {
        contribute(ProfilePageModule.ID, mapOf(ProfilePageModule.ID to ProfilePageModule.strings.tables))
    }

    private val page = containerOf(
        "screen.profile",
        "signin" to SlotContent(listOf(WidgetInstance(WidgetKind("profile.signin"), "signin"))),
    )

    @Test
    fun `a half filled form keeps its name and password through both layouts`() = run {
        val room = mutableStateOf(WIDE)
        TypingScene(WIDE, 800) {
            CompositionLocalProvider(LocalTranslator provides words.current.value) {
                NxThemed(Themes.default, dark = true) {
                    LayerHost(rememberWindowLayers(), Modifier.fillMaxSize()) {
                        CompositionLocalProvider(
                            LocalSourceRegistry provides data,
                            LocalCommandRegistry provides commands,
                            LocalScope provides app,
                            LocalWidgetRegistry provides ProfilePageModule.widgets,
                        ) {
                            ChildLevel(ScopeLevel.Window) {
                                ChildLevel(ScopeLevel.Composition) {
                                    Box(Modifier.width(room.value.dp).fillMaxHeight()) {
                                        Standing(page) { ProfileSurface(it, session = null, authResolving = false) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }.use { scene ->
            scene.settleUntil("the form") { scene.fields().size == 2 }
            scene.focusField(0)
            scene.commit("Steve")
            scene.settle()
            scene.focusField(1)
            scene.commit("hunter2")
            scene.settle()
            for (width in listOf(NARROW, WIDE)) {
                room.value = width
                scene.settle()
                assertEquals("Steve", scene.fieldText(0), "the name at $width")
                assertEquals("•••••••", scene.drawnText(1), "the password at $width")
            }
        }
    }

    private companion object {
        const val WIDE = 1000
        const val NARROW = 450
    }
}
