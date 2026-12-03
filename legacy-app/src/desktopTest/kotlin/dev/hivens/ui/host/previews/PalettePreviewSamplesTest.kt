package dev.hivens.ui.host.previews

import dev.hivens.services.Offer
import dev.hivens.ui.testGraph
import dev.hivens.widget.api.WidgetPreview
import dev.hivens.ui.launcherServices
import dev.hivens.widget.model.StandardDocument
import dev.hivens.widget.api.LocalDocument
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import dev.hivens.config.Storage
import dev.hivens.i18n.api.FixedTranslations
import dev.hivens.themes.ThemeLibraryFile
import dev.hivens.themes.ThemeManager
import dev.hivens.themes.Themes
import dev.hivens.themes.ThemesKeysContribution
import dev.hivens.themes.ThemesModule
import dev.hivens.themes.ThemesSettingsDomain
import dev.hivens.themes.api.ThemesApi
import dev.hivens.themes.api.ThemesKeys
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.i18n.ShippedLanguageProvider
import dev.hivens.ui.onEventThread
import dev.hivens.ui.settings.SettingsDomainFiles
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.uiCommandRegistry
import dev.hivens.ui.uiDataRegistry
import dev.hivens.ui.widgets.ChildLevel
import dev.hivens.ui.widgets.WidgetSurfaces
import dev.hivens.ui.widgets.themepicker.bringInControls
import dev.hivens.ui.widgets.themepicker.launcherAndControls
import dev.hivens.services.ContributedServices
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.LocalWidgetCommandRegistry
import dev.hivens.widget.api.LocalWidgetDataRegistry
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.LocalWidgetSurfaceRenderer
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.registerModuleKeys
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import dev.hivens.update.api.UpdateKeys
import dev.hivens.widget.api.command
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateView
import kotlin.test.assertIs

/**
 * A tile in the gallery for a widget that reads what its page hands it. The gallery
 * has no page, so it draws the widget on the samples the keys declare, and only a key
 * with none leaves the tile on its letter, which is [WidgetPreview.Refused].
 */
@OptIn(ExperimentalComposeUiApi::class)
class PalettePreviewSamplesTest {

    private val sampled = uiDataRegistry(
        activity         = MutableStateFlow(emptyList()),
        notifications    = MutableStateFlow(emptyList()),
        doNotDisturb     = MutableStateFlow(false),
        sslBypass        = flowSource(MutableStateFlow(false)),
        background       = MutableStateFlow(BackgroundSettings()),
    )

    private val commands = uiCommandRegistry({}, {}, {})

    init {
        // The themes module's keys, as the launcher brings them in: they are the app's and
        // answered wherever a widget stands, so only the page's keys are left for the
        // samples to stand in for.
        registerModuleKeys(ThemesApi.ID, ThemesKeysContribution, sampled, commands, launcherServices(listOf(ThemesModule)))
        // The colour provider's controls, whose page key the picker's widgets read, and the look's
        // state with nx drawing the colour, which they draw under.
        bringInControls(sampled, commands)
        // The launcher update's state, which the update panel reads, standing in where the update module answers it.
        sampled.register(UpdateKeys.State, flowSource(MutableStateFlow(UpdateView(running = "2.5.0", phase = UpdatePhase.UpToDate))))
        commands.register(UpdateKeys.ShowDetails, command {})
    }

    /** Where the themes module's manager, which those keys are answered over, keeps its files. */
    private val dataDir: Path = Files.createTempDirectory("palette-preview-samples")

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() {
        dataDir.deleteRecursively()
    }

    private val themes = ThemeManager(
        store        = SettingsDomainFiles(dataDir.resolve(Storage.SETTINGS_DIR), dataDir.resolve(Storage.SETTINGS_FILE)).of(ThemesSettingsDomain),
        file         = ThemeLibraryFile(dataDir.resolve(ThemeLibraryFile.FILE_NAME)) { _, _ -> },
        translations = FixedTranslations(NexiraStrings.translator("en")),
        scope        = CoroutineScope(Dispatchers.Unconfined),
    )

    /** The theme picker's keys as declared before they had samples: the app's answered, the page's choice with nothing to stand in for it. */
    private val bare = WidgetDataRegistry().apply {
        register(ThemesKeys.Offered, flowSource(MutableStateFlow(Themes.all)))
        register(ThemesKeys.Dark, flowSource(MutableStateFlow(true)))
        declare(SourceKey<Any>("theme.picker.selection", ScopeLevel.Page))
    }

    /** What the gallery makes of [kind], drawn the way the palette draws it, under a composition like the editor's. */
    private fun previewOf(kind: String, data: WidgetDataRegistry, commands: WidgetCommandRegistry): WidgetPreview {
        val app: WidgetScope = testGraph { graph ->
            // The themes module's manager, which its keys read, standing in where the module would make it.
            single(offer = Offer.Everyone) { themes }
            single { WidgetScope.app(data, graph.app, Dispatchers.Unconfined, commands) }
        }.get()
        val widget = WidgetKind(kind)
        return onEventThread {
            var host: OffscreenPreviewHost? = null
            val scene = ImageComposeScene(400, 400, density = Density(1f)) {
                ShippedLanguageProvider("en") {
                    NxThemed(Themes.default, dark = true) {
                        CompositionLocalProvider(
                            LocalWidgetDataRegistry provides data,
                            LocalWidgetCommandRegistry provides commands,
                            LocalScope provides app,
                            LocalWidgetRegistry provides launcherAndControls,
                            LocalDocument provides StandardDocument.load(),
                            LocalWidgetSurfaceRenderer provides WidgetSurfaces,
                        ) {
                            ChildLevel(ScopeLevel.Composition) {
                                host = OffscreenPreviewHost(currentCompositionLocalContext, LocalDensity.current)
                            }
                        }
                    }
                }
            }
            try {
                scene.render().close()
                val gallery = checkNotNull(host)
                try {
                    runBlocking { gallery.draw(widget, checkNotNull(launcherAndControls[widget])) }
                    gallery.peek(widget)
                } finally {
                    gallery.close()
                }
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun `the theme grid is drawn on its samples, not left on its letter`() {
        assertIs<WidgetPreview.Drawn>(previewOf("theme.picker.grid", sampled, commands))
    }

    @Test
    fun `the theme preview and the update panel are drawn on theirs`() {
        assertIs<WidgetPreview.Drawn>(previewOf("theme.picker.preview", sampled, commands))
        assertIs<WidgetPreview.Drawn>(previewOf("about.update.panel", sampled, commands))
    }

    @Test
    fun `the same widget with no samples to draw on keeps its letter`() {
        assertIs<WidgetPreview.Refused>(previewOf("theme.picker.grid", bare, WidgetCommandRegistry()))
    }
}
