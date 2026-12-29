// The probe plays the host: it makes the app level the dialog's commands are read from.
@file:OptIn(HostApi::class)

package dev.hivens.ui.update

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import dev.hivens.i18n.api.LocalTranslator
import kotlinx.coroutines.flow.MutableStateFlow
import dev.hivens.scope.flowSource
import dev.hivens.about.page.AboutPageModule
import dev.hivens.about.page.AboutColophonWidget
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalScope
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.command
import dev.hivens.services.HostApi
import dev.hivens.services.LevelServices
import dev.hivens.services.LevelServicesHost
import dev.hivens.services.ScopeLevel
import dev.hivens.themes.Themes
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.rememberWindowLayers
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxThemed
import dev.hivens.update.api.LinkQuality
import dev.hivens.update.api.LinkView
import dev.hivens.update.api.UpdateKeys
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateUrgency
import dev.hivens.update.api.UpdateView
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat
import java.nio.file.Files
import java.nio.file.Path
import kotlin.reflect.KClass
import kotlin.test.Test
import org.junit.jupiter.api.Tag

/**
 * The launcher update's dialog in every phase a person meets it in, drawn to PNGs to be looked at: what the about page's
 * button opens. Kept, as a design probe is, so the sheet can be drawn again after the dialog or the look changes.
 *
 * Writes under `build/render/update-dialog`, the way the other design probes of this module do.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class UpdateDialogProbe {

    private val notes = """
        |## Что нового
        |- Настройки и сборки пака открываются поверх страницы
        |- Время в игре пишется по ходу и не считает сон
        |- NeoForge и Forge от 1.13 ставятся на телефоне
        |- Полосы прокрутки в палитре виджетов и в описаниях
    """.trimMargin()

    private val base = UpdateView(running = "2.4.10", phase = UpdatePhase.Available, target = "2.5.0", notes = notes, page = "https://github.com/Kitty-Hivens/Nexira/releases/tag/v2.5.0")
    private val link = LinkView(bytesPerSecond = 3_400_000, smoothedBytesPerSecond = 3_100_000, quality = LinkQuality.Good, drops = 0, etaSeconds = 42)

    private val states = listOf(
        "available" to base,
        "mandatory" to base.copy(urgency = UpdateUrgency.Mandatory("an old build cannot reach the mirror any more")),
        "fetching" to base.copy(phase = UpdatePhase.Fetching(done = 38_000_000, total = 96_000_000), link = link),
        "fetching-slow" to base.copy(phase = UpdatePhase.Fetching(done = 12_000_000, total = 96_000_000), link = link.copy(quality = LinkQuality.Slow, etaSeconds = 640)),
        "assembling" to base.copy(phase = UpdatePhase.Assembling),
        "ready" to base.copy(phase = UpdatePhase.Ready),
        "failed" to base.copy(phase = UpdatePhase.Failed("the index did not check against the release key", retrying = true)),
        "given-up" to base.copy(phase = UpdatePhase.RolledBack("2.5.0", "Она закрылась с кодом 1, не успев открыться.")),
        "no-notes" to base.copy(notes = null),
    )

    @Test
    fun `the update dialog in every phase`() {
        val out = Path.of("build/render/update-dialog")
        Files.createDirectories(out)
        for (language in listOf("ru", "en")) {
            for ((name, view) in states) draw(view, language, out.resolve("update-$name-$language.png"))
        }
    }

    /** The top of the about page's sheet, where the update shows itself, as the update stands in [view]. */
    @Test
    fun `the about page's update button in the phases that show it`() {
        val out = Path.of("build/render/update-dialog")
        Files.createDirectories(out)
        val shown = listOf("available" to base, "ready" to base.copy(phase = UpdatePhase.Ready), "mandatory" to states[1].second)
        for (language in listOf("ru", "en")) {
            for ((name, view) in shown) drawColophon(view, language, out.resolve("about-$name-$language.png"))
        }
    }

    private fun drawColophon(view: UpdateView, language: String, file: Path) {
        val sources = SourceRegistry().apply { register(UpdateKeys.State, flowSource(MutableStateFlow(view))) }
        val commands = CommandRegistry().apply { register(UpdateKeys.ShowDetails, command {}) }
        val app = LevelScope.app(sources, NoServices, Dispatchers.Unconfined, commands)
        val words = NexiraStrings.engine(null, language)
            .apply { contribute(AboutPageModule.ID, mapOf(AboutPageModule.ID to AboutPageModule.strings.tables)) }.current.value
        run {
            val scene = TestScene(1400, 900, density = Density(DENSITY)) {
                CompositionLocalProvider(LocalTranslator provides words) {
                    NxThemed(Themes.default, dark = true) {
                        CompositionLocalProvider(LocalScope provides app, LocalCommandRegistry provides commands, LocalSourceRegistry provides sources) {
                            LayerHost(rememberWindowLayers(), Modifier.fillMaxSize()) {
                                Box(Modifier.fillMaxSize().background(NxColor.page)) { AboutColophonWidget() }
                            }
                        }
                    }
                }
            }
            try {
                val image = scene.render(scene.settle(12))
                try {
                    Files.write(file, requireNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
                } finally {
                    image.close()
                }
            } finally {
                scene.close()
            }
        }
        app.close()
    }

    private fun draw(view: UpdateView, language: String, file: Path) {
        val commands = CommandRegistry().apply {
            register(UpdateKeys.Fetch, command {})
            register(UpdateKeys.Restart, command {})
            register(UpdateKeys.Check, command {})
        }
        val sources = SourceRegistry()
        val app = LevelScope.app(sources, NoServices, Dispatchers.Unconfined, commands)
        val words = NexiraStrings.translator(language)
        run {
            val scene = TestScene(WIDTH, HEIGHT, density = Density(DENSITY)) {
                CompositionLocalProvider(LocalTranslator provides words) {
                    NxThemed(Themes.default, dark = true) {
                        CompositionLocalProvider(LocalScope provides app, LocalCommandRegistry provides commands, LocalSourceRegistry provides sources) {
                            LayerHost(rememberWindowLayers(), Modifier.fillMaxSize()) {
                                Box(Modifier.fillMaxSize().background(NxColor.page))
                                UpdateDialog(view, onDismiss = {})
                            }
                        }
                    }
                }
            }
            try {
                val image = scene.render(scene.settle(12))
                try {
                    Files.write(file, requireNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
                } finally {
                    image.close()
                }
            } finally {
                scene.close()
            }
        }
        app.close()
    }

    private object NoServices : LevelServicesHost {
        override val services: LevelServices = object : LevelServices {
            override fun <T : Any> find(type: KClass<T>): T? = null

            override fun <T : Any> get(type: KClass<T>): T = throw NoSuchElementException("no services here")
        }

        override fun child(level: ScopeLevel): LevelServicesHost = this

        override fun close() = Unit
    }

    private companion object {
        const val DENSITY = 1.5f
        const val WIDTH = 1500
        const val HEIGHT = 1200
    }
}
