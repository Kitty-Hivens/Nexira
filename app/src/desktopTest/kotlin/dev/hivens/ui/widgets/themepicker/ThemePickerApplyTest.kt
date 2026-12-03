package dev.hivens.ui.widgets.themepicker

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import dev.hivens.about.page.api.AboutPage
import dev.hivens.history.api.History
import dev.hivens.history.api.HistoryKeys
import dev.hivens.home.page.api.HomePage
import dev.hivens.pages.PagesHostWidget
import dev.hivens.pages.api.PagesHost
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.ScreenView
import dev.hivens.pages.api.Show
import dev.hivens.theme.picker.page.ThemePickerSurface
import dev.hivens.theme.picker.page.api.ThemePickerPage
import dev.hivens.themes.Themes
import dev.hivens.themes.api.ThemesKeys
import dev.hivens.ui.ConfigView
import dev.hivens.ui.FRAME_NANOS
import dev.hivens.ui.Standing
import dev.hivens.ui.i18n.ShippedLanguageProvider
import dev.hivens.ui.navigation.LauncherConfigs
import dev.hivens.ui.navigation.LauncherScreens
import dev.hivens.ui.onEventThread
import dev.hivens.ui.puppet.PuppetRegistry
import dev.hivens.ui.testGraph
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.widgets.ChildLevel
import dev.hivens.widget.api.CompositeWidgetRegistry
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.LocalWidgetCommandRegistry
import dev.hivens.widget.api.LocalWidgetDataRegistry
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.ProvideScoped
import dev.hivens.widget.api.ProvideScopedCommand
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.command
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.rememberLatestCommand
import dev.hivens.widget.model.Composition
import dev.hivens.widget.model.Config
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.ConfigLayout
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.LayoutId
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SlotContent
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.StandardDocument
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import dev.hivens.widget.model.widgets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Apply on the theme picker puts the choice in use and then leaves, in that order, and with nothing
 * to put it in use it does nothing at all rather than leave a choice behind that did not land. The
 * choice not yet applied is the page's, so it is still there after going back and forward again, and
 * a picker opened afresh starts at the theme in use.
 *
 * The picker is drawn the way the launcher draws it: the standard document's picker, its slots holding
 * the colour provider's controls, in the pages host's slot for it, in a frame the composition has once,
 * drawn by the config view.
 */
@OptIn(ExperimentalComposeUiApi::class)
class ThemePickerApplyTest {

    private val other = Themes.all.first { it.id != Themes.default.id }

    /** The picker's world, with Apply answered only when [answerApply], and what it fired. */
    private class World(answerApply: Boolean) {
        val fired = ArrayList<String>()
        // The themes on offer, the one in use and the choice are the themes module's app
        // keys, answered here as the app's own values and command.
        val data = WidgetDataRegistry().apply {
            register(ThemesKeys.Offered, flowSource(MutableStateFlow(Themes.all)))
            register(ThemesKeys.Active, flowSource(MutableStateFlow(Themes.default)))
            register(ThemesKeys.Dark, flowSource(MutableStateFlow(true)))
        }
        val commands = WidgetCommandRegistry().apply {
            if (answerApply) register(ThemesKeys.Choose, command { id: String -> fired += "apply $id" })
            declare(HistoryKeys.Back)
        }
        val app: WidgetScope

        init {
            bringInControls(data, commands)
            app = testGraph { graph ->
                single { WidgetScope.app(data, graph.app, Dispatchers.Unconfined, commands) }
            }.get()
        }

        @Composable
        fun Draw(content: @Composable () -> Unit) {
            ShippedLanguageProvider("en") {
                NxThemed(Themes.default, dark = true) {
                    CompositionLocalProvider(
                        LocalWidgetDataRegistry provides data,
                        LocalWidgetCommandRegistry provides commands,
                        LocalScope provides app,
                        LocalWidgetRegistry provides CompositeWidgetRegistry(listOf(launcherAndControls, FrameRegistry)),
                    ) {
                        ChildLevel(ScopeLevel.Composition) {
                            val back = rememberLatestCommand<Unit> { fired += "back" }
                            ProvideScopedCommand(HistoryKeys.Back, back) { content() }
                        }
                    }
                }
            }
        }
    }

    /** Draws the picker in a page, presses Apply, and says what it fired. */
    private fun pressApply(answerApply: Boolean): List<String> {
        val world = World(answerApply)
        onEventThread {
            val scene = ImageComposeScene(900, 700, density = Density(1f)) {
                world.Draw { ChildLevel(ScopeLevel.Page) { Standing(picker) { ThemePickerSurface(it) } } }
            }
            try {
                repeat(8) { scene.render(it * FRAME_NANOS).close() }
                PuppetRegistry.click("themePicker.apply").getOrThrow()
            } finally {
                scene.close()
            }
        }
        return world.fired
    }

    @Test
    fun `apply puts the choice in use and then leaves`() {
        assertEquals(listOf("apply ${Themes.default.id}", "back"), pressApply(answerApply = true))
    }

    @Test
    fun `with nothing to apply it, apply does not leave`() {
        assertEquals(emptyList(), pressApply(answerApply = false))
    }

    /**
     * Picks [other] on the picker, goes [away] from it and comes back by [returning], and says
     * what Apply fired then.
     */
    private fun pickLeaveAndReturn(away: History.() -> History, returning: History.() -> History): List<String> {
        val world = World(answerApply = true)
        var history by mutableStateOf(History(HomePage.Screen).show(Show(ThemePickerPage.Screen)))
        onEventThread {
            val scene = ImageComposeScene(900, 700, density = Density(1f)) {
                world.Draw {
                    // What the pages module and the history answer: the page shown, and the pages the history can still bring back.
                    ProvideScoped(PagesKeys.Screens, SCREENS) {
                        ProvideScoped(PagesKeys.Shown, history.current) {
                            ProvideScoped(PagesKeys.Kept, history.entries.mapTo(HashSet()) { it.page }) {
                                ConfigView(LauncherConfigs.Composition, document, MAIN)
                            }
                        }
                    }
                }
            }
            var t = 0L
            fun frames(count: Int) = repeat(count) {
                scene.render(t).close()
                t += FRAME_NANOS
            }
            try {
                frames(8)
                PuppetRegistry.click("themePicker.select.${other.id}").getOrThrow()
                frames(4)
                history = history.away()
                frames(90)
                history = history.returning()
                frames(90)
                PuppetRegistry.click("themePicker.apply").getOrThrow()
            } finally {
                scene.close()
            }
        }
        return world.fired
    }

    @Test
    fun `a choice not yet applied is still there after going back and forward again`() {
        // On to another screen and back: the picker never left the history, so its page did not.
        assertEquals(
            listOf("apply ${other.id}", "back"),
            pickLeaveAndReturn(away = { show(Show(AboutPage.Screen)) }, returning = { back() }),
        )
    }

    @Test
    fun `a picker opened afresh starts at the theme in use`() {
        // The picker left the history, as a switch of tab leaves it, and was opened again: a new page.
        assertEquals(
            listOf("apply ${Themes.default.id}", "back"),
            pickLeaveAndReturn(away = { show(LauncherScreens.section(AboutPage.Screen, HomePage.Screen)) }, returning = { show(Show(ThemePickerPage.Screen)) }),
        )
    }

    /** The picker as the standard document has it. */
    private val picker: WidgetInstance =
        StandardDocument.load().compositions.values.flatMap { it.widgets().toList() }.first { it.kind.value == "screen.theme.picker" }

    /** A frame the composition has once, whose body holds the pages host: the picker in the host's slot for it. */
    private val document: Document = run {
        val host = WidgetInstance(
            PagesHost.KIND,
            "host",
            children = listOf(HomePage.Screen, AboutPage.Screen, ThemePickerPage.Screen)
                .associate { SlotId(it.value) to SlotContent(if (it == ThemePickerPage.Screen) listOf(picker) else emptyList()) },
        )
        Document(
            start = LauncherConfigs.Composition,
            compositions = mapOf(
                LauncherConfigs.Composition to Composition(
                    start = MAIN,
                    singles = mapOf(FRAME to WidgetInstance(FRAME, "frame", children = mapOf(BODY to SlotContent()))),
                    configs = mapOf(
                        MAIN to Config(
                            layouts = listOf(
                                ConfigLayout(LayoutId("main"), SlotContent(listOf(WidgetInstance(FRAME, "frame", children = mapOf(BODY to SlotContent(listOf(host))))))),
                            ),
                        ),
                    ),
                ),
            ),
        )
    }

    private object Frame : WidgetDescriptor {
        override val kind = FRAME
        override val displayName = "frame"
        override val removable = false
        override val slots = listOf(BODY)

        @Composable
        override fun Render(instance: WidgetInstance) = SlotRenderer(instance, BODY, Modifier.fillMaxSize())
    }

    private object Host : WidgetDescriptor {
        override val kind = PagesHost.KIND
        override val displayName = "host"
        override val removable = false
        override val openSlots = true

        @Composable
        override fun Render(instance: WidgetInstance) = PagesHostWidget(instance)
    }

    private object FrameRegistry : WidgetRegistry {
        private val kinds = listOf(Frame, Host).associateBy { it.kind }

        override fun all(): Map<WidgetKind, WidgetDescriptor> = kinds

        override fun get(kind: WidgetKind): WidgetDescriptor? = kinds[kind]
    }

    private companion object {
        val FRAME = WidgetKind("test.frame")
        val BODY = SlotId("body")
        val MAIN = ConfigId("main")
        val SCREENS = listOf(HomePage.Screen, AboutPage.Screen, ThemePickerPage.Screen).map { ScreenView(it, it.value, owner = "test") }
    }
}
