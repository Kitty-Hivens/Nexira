package hivens.ui.widgets.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import hivens.themes.Themes
import hivens.ui.i18n.ShippedLanguageProvider
import hivens.ui.settle
import hivens.ui.theme.NxColor
import hivens.ui.theme.NxThemed
import hivens.sessions.api.SessionKeys
import hivens.sessions.api.SessionView
import hivens.widget.api.LocalWidgetCommandRegistry
import hivens.widget.api.LocalWidgetDataRegistry
import hivens.widget.api.WidgetCommandRegistry
import hivens.widget.api.WidgetDataRegistry
import hivens.widget.api.flowSource
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The running games as the title bar carries them, at the bar's own height, with
 * one short and one long pack name. The bar is 44dp, and an entry that does not
 * fit in it would push the lanes beside it off.
 */
class TopBarSessionsRenderTest {

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `running games sit in the title bar`() {
        val started = System.currentTimeMillis() - 3_725_000
        val sessions = mapOf(
            "a" to SessionView("a", "Industrial", startedAtEpochMillis = started),
            "b" to SessionView("b", "Create: Above and Beyond, with a long name", startedAtEpochMillis = started),
        )
        // The source the sessions module answers, the way the widget reads it.
        val data = WidgetDataRegistry().apply { register(SessionKeys.Active, flowSource(MutableStateFlow(sessions))) }

        val d = 2f
        val scene = ImageComposeScene((720 * d).toInt(), (44 * d).toInt(), density = Density(d)) {
            CompositionLocalProvider(LocalWidgetDataRegistry provides data, LocalWidgetCommandRegistry provides WidgetCommandRegistry()) {
                ShippedLanguageProvider("ru") {
                    NxThemed(Themes.default, dark = true) {
                        Box(
                            Modifier.fillMaxSize().background(NxColor.page),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.CenterEnd) {
                                TopBarSessionsWidget()
                            }
                        }
                    }
                }
            }
        }
        val t = scene.settle(frames = 30)
        val img = scene.render(t)
        scene.close()
        File("build/render").mkdirs()
        val png = img.encodeToData(EncodedImageFormat.PNG)?.bytes
        png?.let { File("build/render/topbar-sessions.png").writeBytes(it) }
        assertTrue((png?.size ?: 0) > 0)
    }
}
