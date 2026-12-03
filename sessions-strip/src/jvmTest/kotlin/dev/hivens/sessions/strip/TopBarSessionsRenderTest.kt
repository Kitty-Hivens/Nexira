// The test answers the sessions' source the way a host would.
@file:OptIn(HostApi::class)

package dev.hivens.sessions.strip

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
import dev.hivens.i18n.api.LanguageInfo
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.Translator
import dev.hivens.themes.Themes
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxThemed
import dev.hivens.sessions.api.SessionKeys
import dev.hivens.sessions.api.SessionView
import dev.hivens.services.HostApi
import dev.hivens.widget.api.LocalWidgetCommandRegistry
import dev.hivens.widget.api.LocalWidgetDataRegistry
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.flowSource
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.text.MessageFormat
import java.util.Locale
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
            CompositionLocalProvider(
                LocalWidgetDataRegistry provides data,
                LocalWidgetCommandRegistry provides WidgetCommandRegistry(),
                LocalTranslator provides RussianWords,
            ) {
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
        var t = 0L
        repeat(30) {
            scene.render(t).close()
            t += FRAME_NANOS
        }
        val img = scene.render(t)
        scene.close()
        File("build/render").mkdirs()
        val png = img.encodeToData(EncodedImageFormat.PNG)?.bytes
        png?.let { File("build/render/topbar-sessions.png").writeBytes(it) }
        assertTrue((png?.size ?: 0) > 0)
    }

    /** The module's own Russian words, the way the language module serves them, and every other namespace's keys. */
    private object RussianWords : Translator {
        private val table = SessionsStripModule.strings.tables.getValue("ru")
        override val language = LanguageInfo("ru", "Russian", "slavic")

        override fun strings(namespace: String): Strings = object : Strings {
            override val namespace = namespace
            override val language = "ru"
            override val locale: Locale = Locale.forLanguageTag("ru")
            private val own = if (namespace == SessionsStripModule.ID) table else emptyMap()
            override fun text(key: String, vararg args: Any?): String = own[key]?.let { MessageFormat(it, locale).format(args) } ?: key
            override fun has(key: String): Boolean = key in own
        }

        override fun inLanguage(tag: String): Translator = this
    }

    private companion object {
        const val FRAME_NANOS = 16_666_667L
    }
}
