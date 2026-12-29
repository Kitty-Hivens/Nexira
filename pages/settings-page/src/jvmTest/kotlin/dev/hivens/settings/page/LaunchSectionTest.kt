package dev.hivens.settings.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.take
import dev.hivens.launch.api.JavaRuntime
import dev.hivens.launch.api.JavaRuntimes
import dev.hivens.launch.api.LaunchDefaults
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.module.api.NoServices
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalScope
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.services.HostApi
import dev.hivens.services.LevelServices
import dev.hivens.services.LevelServicesHost
import dev.hivens.services.ScopeLevel
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.Tag
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a pack with nothing of its own is launched with, set from the settings, and the Javas kept for games under it. */
@OptIn(HostApi::class)
class LaunchSectionTest {

    @Test
    fun `a window size switched on starts from one, and switched off is none`() {
        val sized = LaunchDefaults().withWindowSize(true)
        assertEquals(1280 to 720, sized.windowWidth to sized.windowHeight)
        assertTrue(sized.hasWindowSize)
        assertEquals(800, LaunchDefaults(windowWidth = 800).withWindowSize(true).windowWidth)
        assertEquals(LaunchDefaults(fullScreen = true), sized.copy(fullScreen = true).withWindowSize(false))
    }

    @Test
    fun `a side is kept where a window can be that`() {
        assertEquals(1920, windowSide("1920"))
        listOf("", "0", "10001").forEach { assertNull(windowSide(it), it) }
    }

    private object Bare : LevelServicesHost {
        override val services: LevelServices = NoServices
        override fun child(level: ScopeLevel): LevelServicesHost = this
        override fun close() = Unit
    }

    private object OneJava : JavaRuntimes {
        override val majors = listOf(8, 17)
        override suspend fun installed() = listOf(JavaRuntime(17, "17.0.19", Path.of("java-17"), 311L * 1024 * 1024))
        override suspend fun install(major: Int, onPercent: (Int) -> Unit) = Unit
        override suspend fun remove(major: Int) = Unit
    }

    private val english = I18nEngine(null, "en").apply {
        take(SettingsPageModule.ID, SettingsPageModule.strings)
        take(PackUiKitModule.ID, PackUiKitModule.strings)
    }.current.value

    /** Draws both sections over [kept], or with no launch where it is null, and hands the scene to [read]. */
    private fun drawn(kept: MutableStateFlow<LaunchDefaults>?, read: (TestScene) -> Unit) {
        val sources = SourceRegistry()
        val commands = CommandRegistry()
        if (kept != null) {
            sources.register(LaunchKeys.Defaults, flowSource(kept))
            commands.register(LaunchKeys.UpdateDefaults, command { change -> kept.value = change.apply(kept.value) })
        }
        val app = LevelScope.app(sources, Bare, Dispatchers.Unconfined, commands)
        val shelf = JavaShelf(OneJava, CoroutineScope(Dispatchers.Unconfined))
        val scene = TestScene(760, 1200, density = Density(1f)) {
            CompositionLocalProvider(
                LocalTranslator provides english,
                LocalSourceRegistry provides sources,
                LocalCommandRegistry provides commands,
                LocalScope provides app,
            ) {
                NxThemed(Themes.default, dark = true) {
                    Column(Modifier.width(720.dp)) {
                        LaunchDefaultsSection()
                        JavasSection(shelf)
                    }
                }
            }
        }
        try {
            scene.settle(8)
            read(scene)
        } finally {
            scene.close()
            app.close()
        }
    }

    private fun TestScene.texts(): List<String> = semantics { owners ->
        owners.flatMap { it.unmergedRootSemanticsNode.all() }.mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") }
    }

    /** Presses what is labelled [label], or carries it inside. */
    private fun TestScene.press(label: String) {
        val done = semantics { owners ->
            owners.flatMap { it.rootSemanticsNode.all() }
                .firstOrNull { node -> node.config.getOrNull(SemanticsActions.OnClick) != null && node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } }
                ?.config?.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
        }
        assertEquals(true, done, "$label is not there to be pressed")
        settle(8)
    }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    @Test
    @Tag("integration")
    fun `an amount of memory is set and given back to the launcher`() {
        val kept = MutableStateFlow(LaunchDefaults())
        drawn(kept) { scene ->
            scene.press("Custom")
            assertTrue(kept.value.setsMemory)
            scene.press("Auto")
            assertEquals(LaunchDefaults(), kept.value)
        }
    }

    @Test
    @Tag("integration")
    fun `every default has its control, and a Java says its version and the room it takes`() {
        drawn(MutableStateFlow(LaunchDefaults(memoryMb = 4096, jvmArgs = "-Xmx6G", windowWidth = 1280, windowHeight = 720))) { scene ->
            val out = Path.of("build/render/launch-section.png")
            Files.createDirectories(out.parent)
            Files.write(out, scene.render(scene.settle(8)).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            val texts = scene.texts()
            listOf("Memory amount", "Adaptive memory", "Custom window size", "Width", "Height", "Fullscreen", "JVM arguments", "Java 8", "Not installed", "Java 17", "17.0.19, 311.0 MB")
                .forEach { assertTrue(it in texts, "$it is not among $texts") }
            assertTrue(texts.any { "-Xmx6G" in it && it != "-Xmx6G" }, "an amount typed into the arguments is said to win")
        }
    }

    @Test
    @Tag("integration")
    fun `a build with no launch has no defaults to set`() = drawn(null) { scene -> assertFalse("Memory amount" in scene.texts()) }
}
