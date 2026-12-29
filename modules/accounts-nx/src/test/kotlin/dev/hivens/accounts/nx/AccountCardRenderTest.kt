package dev.hivens.accounts.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountRef
import dev.hivens.accounts.api.AccountRemoval
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import dev.hivens.accounts.api.SignInError
import dev.hivens.accounts.api.SignInFlow
import dev.hivens.accounts.nx.generated.AccountsNxWidgetRegistry
import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.take
import dev.hivens.look.shape.api.Shape
import dev.hivens.look.shape.rounded.roundedShapeAnswers
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.Rasters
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
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxThemed
import dev.hivens.wardrobe.api.LookKind
import dev.hivens.wardrobe.api.LookView
import dev.hivens.wardrobe.api.PlayerSkinView
import dev.hivens.wardrobe.api.WardrobeKeys
import dev.hivens.wardrobe.api.WardrobeView
import dev.hivens.widget.api.LocalSlotPath
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.system.api.SystemKeys
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.LayoutId
import dev.hivens.widget.model.NodePath
import dev.hivens.widget.model.NodeRoot
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.Tag

/**
 * The card in the states a person meets: several accounts, one, a form with its refusal, nobody signed in. Drawn to
 * build/render to be looked at, and held to grow with what it lists.
 */
@Tag("integration")
@OptIn(HostApi::class)
class AccountCardRenderTest {

    // What the shipped build offers, and nothing it does not.
    private val providers = listOf(
        ProviderView("smartycraft", "SmartyCraft", ProviderView.PASSWORD, registerUrl = "https://example.com"),
        ProviderView("microsoft", "Microsoft", ProviderView.DEVICE_CODE),
    )

    private fun account(provider: String, name: String) = AccountView(provider, "id-$name", name, "id-$name", online = true)
    private val accounts = listOf(
        account("smartycraft", "Steve"), account("smartycraft", "Alex"), account("smartycraft", "ANameOfSixteenCh"),
        account("microsoft", "Notch"),
    )

    /** Kept by a build that carried its provider. */
    private val orphan = account("elsewhere", "Far")
    private val playing = SessionState.SignedIn(SessionView("Steve", "id-Steve", "smartycraft", offline = false))

    /** A whole skin of the ordinary size: a face with eyes and a fringe, in [skin] and [hair], and the clothes in [shirt]. */
    private fun skin(skin: Int, hair: Int, shirt: Int): String {
        val bytes = ByteArray(64 * 64 * 4)
        fun fill(left: Int, top: Int, width: Int, height: Int, colour: (Int, Int) -> Int) {
            for (y in top until top + height) for (x in left until left + width) {
                val c = colour(x, y)
                val o = (y * 64 + x) * 4
                bytes[o] = (c shr 16).toByte(); bytes[o + 1] = (c shr 8).toByte(); bytes[o + 2] = c.toByte(); bytes[o + 3] = -1
            }
        }
        fill(0, 0, 32, 16) { _, y -> if (y < 11) hair else skin }
        fill(8, 8, 8, 8) { x, y ->
            if (y < 10 || (y == 10 && x in listOf(8, 15))) hair else if (y == 12 && x in listOf(9, 14)) 0xFFFFFF else if (y == 12 && x in listOf(10, 13)) 0x3A4BA0 else skin
        }
        val legs = 0x2B3350
        fill(16, 16, 24, 16) { _, _ -> shirt }
        for ((left, top) in listOf(40 to 16, 32 to 48)) fill(left, top, 16, 16) { _, y -> if (y < top + 9) shirt else skin }
        for ((left, top) in listOf(0 to 16, 16 to 48)) fill(left, top, 16, 16) { _, _ -> legs }
        val file = Files.createTempFile("skin", ".png").apply { toFile().deleteOnExit() }
        Files.write(file, requireNotNull(Rasters.found?.encodePng(Raster(64, 64, bytes))))
        return file.toString()
    }

    private val skins = mapOf(
        "smartycraft:id-Steve" to skin(0xB4846D, 0x2B1E0E, 0x2FA3A8), "smartycraft:id-Alex" to skin(0xEFC4A0, 0xE38A3C, 0x6FA35A), "microsoft:id-Notch" to skin(0xC99B7F, 0x5A3A22, 0x8A3B2E),
    ).mapValues { PlayerSkinView(PlayerSkinView.Status.Found, it.value, 1L) }

    private val standard = LookView("standard", "Steve", LookKind.Skin, requireNotNull(skins.getValue("smartycraft:id-Alex").texture), slim = false, standard = true)

    /** A window over the accounts of one state. */
    private class Window(val sources: SourceRegistry, val commands: CommandRegistry, val level: LevelScope)

    private fun window(kept: List<AccountView>, flows: Map<String, SignInFlow>, inFile: Boolean): Window {
        val sources = SourceRegistry().apply {
            register(AccountKeys.Accounts, flowSource(MutableStateFlow<List<AccountView>?>(kept)))
            register(AccountKeys.Providers, flowSource(MutableStateFlow(providers)))
            register(AccountKeys.SignIns, flowSource(MutableStateFlow(flows)))
            register(AccountKeys.Remember, flowSource(MutableStateFlow(true)))
            register(AccountKeys.KeptInFile, flowSource(MutableStateFlow(inFile)))
            register(AccountKeys.Removals, flowSource(MutableStateFlow(emptyMap())))
            register(WardrobeKeys.Players, flowSource(MutableStateFlow(skins)))
            register(WardrobeKeys.Wardrobe, flowSource(MutableStateFlow<WardrobeView?>(WardrobeView(emptyList(), listOf(standard), emptyList()))))
        }
        val commands = CommandRegistry().apply {
            register(AccountKeys.PlayAs, command<AccountRef> { })
            register(AccountKeys.RemoveAccount, command<AccountRemoval> { })
            register(AccountKeys.SignInPassword, command { })
            register(AccountKeys.SignInDeviceCode, command { })
            register(AccountKeys.SignInCode, command { })
            registerFactory(AccountKeys.AskSignOut) { command<Unit> { } }
            register(AccountKeys.CancelSignIn, command<String> { })
            register(AccountKeys.SetRemember, command<Boolean> { })
            register(SystemKeys.CopyText, command<String> { })
            register(SystemKeys.OpenUrl, command<String> { })
        }
        return Window(sources, commands, LevelScope.app(sources, NoServices, Dispatchers.Unconfined, commands).child(ScopeLevel.Window))
    }

    private class Shown(val state: SessionState, val kept: List<AccountView>, val picked: String? = null, val flows: Map<String, SignInFlow> = emptyMap(), val inFile: Boolean = false)

    private val states = listOf(
        Shown(playing, accounts),
        Shown(playing, accounts.take(1)),
        Shown(playing, accounts.take(1), "smartycraft", mapOf("smartycraft" to SignInFlow.Failed(SignInError(SignInError.REJECTED, "Неверный логин или пароль")))),
        Shown(SessionState.SignedOut, emptyList()),
        Shown(playing, accounts.take(1), "microsoft"),
        Shown(SessionState.SignedOut, listOf(orphan)),
    )

    /** The lists and the taller of the forms: what a phone may have no room for. */
    private val onAPhone = listOf(states[0], states[2])

    /** The heights the cards of [states] took, by their place, each [width] wide. A [wide] one is as tall as the room, [tall]. */
    private fun draw(
        name: String, dark: Boolean, states: List<Shown> = this.states, width: Int = 420, tall: Int = 812, wide: Boolean = false, look: @Composable (@Composable () -> Unit) -> Unit = { it() },
    ): List<Int> {
        val heights = IntArray(states.size)
        val windows = states.map { window(it.kept, it.flows, it.inFile) }
        val scene = TestScene((width + 28) * states.size + 48, tall + 48, density = Density(1f)) {
            CompositionLocalProvider(LocalTranslator provides I18nEngine(null, "ru").apply { take(AccountsNxModule.ID, AccountsNxModule.strings) }.current.value) {
                NxThemed(Themes.default, dark = dark) {
                    look {
                        Row(Modifier.fillMaxSize().background(NxColor.page).padding(24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                            states.forEachIndexed { i, shown ->
                                CompositionLocalProvider(
                                    LocalSourceRegistry provides windows[i].sources, LocalCommandRegistry provides windows[i].commands,
                                    LocalScope provides windows[i].level, LocalWidgetRegistry provides AccountsNxWidgetRegistry,
                                    LocalSlotPath provides NodePath(CompositionName("launcher"), NodeRoot.Layout(ConfigId("home"), LayoutId("main"))),
                                ) {
                                    AccountCard(
                                        WidgetInstance(WidgetKind("accounts.menu"), "card-$i"), shown.state, shown.kept,
                                        SignInHere().apply { picked = shown.picked }, Modifier.width(width.dp).onSizeChanged { heights[i] = it.height }, wide,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        try {
            // The skins are read off the thread that draws and fade in after. Few frames far apart, since a figure costs much without a GPU.
            repeat(3) { scene.render(it * 16_000_000L); Thread.sleep(150) }
            repeat(5) { scene.render(100_000_000L + it * 200_000_000L) }
            val image = scene.render(2_000_000_000L)
            File("build/render").apply { mkdirs() }.resolve("account-card-$name.png").writeBytes(requireNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
        } finally {
            scene.close()
            windows.forEach { it.level.close() }
        }
        return heights.toList()
    }

    @Test
    fun `each form says where the sign-in goes where that is not the system's keyring, one with no password as well`() {
        for (provider in providers) {
            val forms = listOf(false, true).map { Shown(playing, accounts.take(1), provider.key, inFile = it) }
            val (keyring, file) = draw("kept-in-file-${provider.key}", dark = true, forms)
            assertTrue(file > keyring, "nothing more is drawn for ${provider.name}: $file against $keyring")
        }
    }

    @Test
    fun `the card in its states, dark, light and in soft corners`() {
        val heights = draw("dark", dark = true)
        assertTrue(heights.all { it in 200..812 }, "each card has something in it and fits: $heights")
        assertTrue(heights[0] > heights[1], "a card grows with the accounts it lists: $heights")
        assertTrue(heights[2] > heights[4], "the password form with its refusal is the taller of the two forms: $heights")
        draw("light", dark = false)
        assertTrue(draw("phone-upright", dark = true, onAPhone, width = 377, tall = 760).all { it in 200..760 }, "a phone held upright has room for each")
        assertTrue(draw("phone-sideways", dark = true, onAPhone, width = 640, tall = 330, wide = true).all { it == 330 }, "a low window's card is as tall as the window")
        draw("rounded", dark = true) { content -> CompositionLocalProvider(Shape.local provides roundedShapeAnswers(), content = content) }
    }
}
