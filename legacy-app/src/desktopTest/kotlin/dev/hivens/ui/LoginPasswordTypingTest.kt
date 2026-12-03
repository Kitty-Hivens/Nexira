package dev.hivens.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.PasswordSignIn
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SignInFlow
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.profile.page.LoginPanel
import dev.hivens.profile.page.ProfilePageModule
import dev.hivens.themes.Themes
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.rememberWindowLayers
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.widgets.ChildLevel
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.LocalWidgetCommandRegistry
import dev.hivens.widget.api.LocalWidgetDataRegistry
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.command
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.model.ScopeLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The sign-in form's password field typed into: the letters stay masked, every one of
 * them, and Enter signs in with the whole password.
 */
class LoginPasswordTypingTest {

    private val signIns = CopyOnWriteArrayList<PasswordSignIn>()

    private val data = WidgetDataRegistry().apply {
        register(AccountKeys.SignIns, flowSource(MutableStateFlow<Map<String, SignInFlow>>(emptyMap())))
        register(AccountKeys.Providers, flowSource(MutableStateFlow(listOf(ProviderView(AccountKeys.SMARTYCRAFT, "SmartyCraft", ProviderView.PASSWORD)))))
        register(AccountKeys.Remember, flowSource(MutableStateFlow(false)))
    }

    private val commands = WidgetCommandRegistry().apply {
        register(AccountKeys.SignInSmartyCraft, command { request -> signIns += request })
        register(AccountKeys.SignInOffline, command { })
        register(AccountKeys.SignInCode, command { })
        register(AccountKeys.CancelSignIn, command { })
        register(AccountKeys.SetRemember, command { })
    }

    private val app: WidgetScope = testGraph { graph ->
        levelServices()
        single { WidgetScope.app(data, graph.app, Dispatchers.Unconfined, commands) }
    }.get()

    // The form's words are its module's own, taken in the way the language module takes them.
    private val words = NexiraStrings.engine(null, "en").apply {
        contribute(ProfilePageModule.ID, mapOf(ProfilePageModule.ID to ProfilePageModule.strings.tables))
    }

    private fun form(body: TypingScene.() -> Unit) = onEventThread {
        TypingScene(500, 700) {
            CompositionLocalProvider(LocalTranslator provides words.current.value) {
                NxThemed(Themes.default, dark = true) {
                    LayerHost(rememberWindowLayers(), Modifier.fillMaxSize()) {
                        CompositionLocalProvider(
                            LocalWidgetDataRegistry provides data,
                            LocalWidgetCommandRegistry provides commands,
                            LocalScope provides app,
                        ) {
                            ChildLevel(ScopeLevel.Window) {
                                ChildLevel(ScopeLevel.Composition) {
                                    LoginPanel(showOffline = false, showMicrosoft = false)
                                }
                            }
                        }
                    }
                }
            }
        }.use { scene ->
            scene.settleUntil("the form") { scene.fields().size == 2 }
            scene.body()
        }
    }

    @Test
    fun `a letter typed into the password is masked from the first frame`() = form {
        focusField(PASSWORD)
        commit("W")
        settle(2)
        assertEquals("•", drawnText(PASSWORD), "the letter just typed is drawn masked too")
        commit("x")
        settle(2)
        assertEquals("••", drawnText(PASSWORD))
    }

    @Test
    fun `Enter right after the last letter signs in with the whole password`() = form {
        focusField(NAME)
        commit("Steve")
        settle()
        focusField(PASSWORD)
        "hunter2".forEach { commit(it.toString()) }
        press(Key.Enter)
        settle()
        assertEquals(listOf(PasswordSignIn("Steve", "hunter2", remember = false)), signIns.toList())
    }

    @Test
    fun `a password from an input method is signed in with whole`() = form {
        focusField(NAME)
        commit("Steve")
        settle()
        focusField(PASSWORD)
        compose("пар")
        settle()
        assertTrue(composing)
        commit("пароль")
        press(Key.Enter)
        settle()
        assertEquals(listOf("пароль"), signIns.map { it.password })
    }

    private companion object {
        const val NAME = 0
        const val PASSWORD = 1
    }

    // The secure field's own default differs between framework versions, and the newer one
    // hides every letter on a desktop and still shows the last on Android when the system
    // says so. A desktop run cannot see that difference, so the call itself is read.
    @Test
    fun `the password field is set to keep every letter hidden on every platform`() {
        val form = File("../profile-page/src/jvmSharedMain/kotlin/dev/hivens/profile/page/LoginPanel.kt")
        assertTrue(form.isFile, "this test reads the sign-in form's source at ${form.absolutePath}")
        assertTrue(Regex("""secure\s*=\s*true""").containsMatchIn(form.readText()), "the password is not asked of the kit as a secure field")
        val field = File("../nx-ui/src/jvmSharedMain/kotlin/dev/hivens/ui/nx/NxField.kt")
        assertTrue(field.isFile, "this test reads the kit's field at ${field.absolutePath}")
        val call = field.readText().substringAfter("BasicSecureTextField(").substringBefore("\n            )")
        assertTrue(
            Regex("""textObfuscationMode\s*=\s*if\s*\(revealed\)\s*TextObfuscationMode\.Visible\s+else\s+TextObfuscationMode\.Hidden\b""")
                .containsMatchIn(call),
            "the secure field leaves its masking to the framework's default while the password is hidden",
        )
    }

    @Test
    fun `the eye shows the password and hides it again`() = form {
        focusField(PASSWORD)
        commit("hunter2")
        settle()
        assertEquals("•••••••", drawnText(PASSWORD))
        click("Show password")
        assertEquals("hunter2", drawnText(PASSWORD), "the password after the eye was pressed")
        click("Hide password")
        assertEquals("•••••••", drawnText(PASSWORD), "the password after the eye was pressed again")
    }

    @Test
    fun `a shown password is still not copied out`() = form {
        focusField(PASSWORD)
        clipboard.text = "from before"
        commit("hunter2")
        settle()
        click("Show password")
        focusField(PASSWORD)
        press(Key.A, shortcut = true)
        press(Key.C, shortcut = true)
        settleAWhile()
        assertEquals("from before", clipboard.text, "a copy of the shown password reached the clipboard")
    }

    /**
     * The password field draws [expected] masked at the next frame, and Enter right then signs
     * in with it: the form holds what the field holds. The name is left empty, so the sign in
     * keeps the focus in the field.
     */
    private fun TypingScene.signsInWith(expected: String, what: String) {
        settle(1)
        assertEquals("•".repeat(expected.length), drawnText(PASSWORD), "the field after $what")
        press(Key.Enter)
        settle()
        assertEquals(expected, signIns.last().password, "the password signed in with after $what")
    }

    @Test
    fun `Ctrl and C and Ctrl and X copy nothing out of the password`() = form {
        focusField(PASSWORD)
        clipboard.text = "from before"
        commit("hunter2")
        settle()
        press(Key.A, shortcut = true)
        settle(1)
        assertEquals("hunter2".length, selection.length, "Ctrl and A selected the whole password")
        press(Key.C, shortcut = true)
        settleAWhile()
        assertEquals("from before", clipboard.text, "a copy of the password reached the clipboard")
        press(Key.X, shortcut = true)
        settleAWhile()
        assertEquals("from before", clipboard.text, "a cut of the password reached the clipboard")
        signsInWith("hunter2", "a refused copy and cut")
    }

    @Test
    fun `a password pasted with Ctrl and V is the one signed in with`() = form {
        focusField(PASSWORD)
        clipboard.text = "hunter2"
        paste()
        signsInWith("hunter2", "a paste")
    }

    @Test
    fun `a paste over a selected password replaces it`() = form {
        focusField(PASSWORD)
        clipboard.text = "hunter2"
        commit("wrong")
        settle()
        press(Key.A, shortcut = true)
        paste()
        signsInWith("hunter2", "a paste over the password")
    }

    @Test
    fun `typing over a selected password replaces it`() = form {
        focusField(PASSWORD)
        commit("wrong")
        settle()
        press(Key.A, shortcut = true)
        commit("right")
        signsInWith("right", "typing over the password")
    }
}
