package dev.hivens.mottie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SignInError
import dev.hivens.accounts.api.SignInFlow
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.services.HostApi
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

/** Signing in with Microsoft, which a build with no client id never shows, over accounts that are made up. */
@Tag("integration")
@OptIn(HostApi::class)
class SignInDrawnTest {
    private val flows = MutableStateFlow<Map<String, SignInFlow>>(emptyMap())
    private var done = 0

    private val accounts = object : CompiledModule {
        override val id = "made.up.accounts"
        override val name = id
        override val provides = mapOf(id to ApiVersion(1, 0))
        override val contributions: List<ModuleContribution> = listOf(
            object : KeyContribution {
                override val id = "made.up.keys"
                override val label = id
                override fun declare(keys: ModuleKeys) {
                    val ways = listOf(ProviderView(AccountKeys.SMARTYCRAFT, "SmartyCraft", ProviderView.PASSWORD), ProviderView(AccountKeys.MICROSOFT, "Microsoft", ProviderView.DEVICE_CODE))
                    keys.source(AccountKeys.Providers, sample = { ways }) { flowSource(MutableStateFlow(ways)) }
                    keys.source(AccountKeys.SignIns, sample = { emptyMap() }) { flowSource(flows) }
                    keys.source(AccountKeys.Session, sample = { SessionState.SignedOut }) { flowSource(MutableStateFlow<SessionState>(SessionState.SignedOut)) }
                    keys.source(AccountKeys.Accounts, sample = { emptyList() }) { flowSource(MutableStateFlow(emptyList())) }
                    keys.source(AccountKeys.Remember, sample = { true }) { flowSource(MutableStateFlow(true)) }
                    keys.command(AccountKeys.CancelSignIn) { command { key -> flows.value -= key } }
                }
            },
        )
    }

    @Test
    fun `the code is shown until it is taken, and then signing in is over`() {
        BroughtUp(listOf(accounts), Files.createTempDirectory("mottie")).use { modules ->
            val scene = onComposeThread { ImageComposeScene(420, 560, density = Density(1f)) {
                modules.Provide {
                    MottieTheme(startLight = false) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { SignIn(onDone = { done++ }, onBack = {}) }
                    }
                }
            } }
            var time = 0L
            fun draw(name: String) {
                // Past the end of whatever moves into its place.
                repeat(40) { time += 33_000_000L; onComposeThread { scene.render(time) }; Thread.sleep(2) }
                val picture = checkNotNull(onComposeThread { scene.render(time) }.encodeToData(EncodedImageFormat.PNG))
                File("build/render").apply { mkdirs() }.resolve("$name.png").writeBytes(picture.bytes)
            }
            fun microsoft(flow: SignInFlow?) { flows.value = if (flow == null) emptyMap() else mapOf(AccountKeys.MICROSOFT to flow) }

            microsoft(SignInFlow.Failed(SignInError(SignInError.FAILED)))
            draw("microsoft-failed")
            microsoft(SignInFlow.DeviceCode("H7KQ2MPX", "https://www.microsoft.com/link"))
            draw("microsoft-code")
            assertEquals(0, done)
            microsoft(null)
            draw("microsoft-done")
            assertEquals(1, done, "the sign-in worked and the card still asks for it")
            onComposeThread { scene.close() }
        }
    }
}
