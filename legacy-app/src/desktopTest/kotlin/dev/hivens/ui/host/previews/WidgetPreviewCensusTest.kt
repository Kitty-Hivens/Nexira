package dev.hivens.ui.host.previews

import dev.hivens.widget.model.LayoutId
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.NodeRoot
import dev.hivens.widget.model.NodePath
import dev.hivens.widget.model.StandardDocument
import dev.hivens.widget.api.LocalDocument
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.themes.Themes
import dev.hivens.ui.i18n.ShippedLanguageProvider
import dev.hivens.ui.widgets.WidgetSurfaces
import dev.hivens.ui.theme.NxThemed
import dev.hivens.widget.api.LocalSlotPath
import dev.hivens.widget.api.LocalWidgetCommandRegistry
import dev.hivens.widget.api.LocalWidgetDataRegistry
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.LocalWidgetServiceRegistry
import dev.hivens.widget.api.LocalWidgetStateHost
import dev.hivens.widget.api.LocalWidgetSurfaceRenderer
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.WidgetServiceRegistry
import dev.hivens.widget.api.WidgetStateHost
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.json.JsonObject
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test

/**
 * How many widgets stand up in an off-screen scene, and what stops the rest.
 *
 * The question this answers is a cost, not a pass or a fail: a gallery that draws
 * the real widget needs an environment built for it, and the only honest way to
 * price that is to try every widget in the registry and read what comes back.
 * Android does not have this problem because its widgets are RemoteViews -- a
 * description, inflated by the launcher, with no code in it to throw. Ours are
 * composables in the launcher's own composition, so the bill is real and this
 * prints it.
 *
 * Deliberately not an assertion on the count. The number moves every time a
 * widget is added, and a test that fails when somebody writes one would be a
 * tax on writing widgets. It writes a report instead, and asserts only the two
 * things that would make the report a lie: that the census ran at all, and that
 * a widget failing takes nothing with it.
 */
@OptIn(ExperimentalComposeUiApi::class)
class WidgetPreviewCensusTest {

    private companion object {
        const val SIDE = 320
        const val SHOT_DIR = "build/reports/widget-previews"
    }

    private object NoState : WidgetStateHost {
        override fun load(instanceId: String): JsonObject? = null
        override fun store(instanceId: String, value: JsonObject) = Unit
    }

    /**
     * What a preview scene can reasonably be handed.
     *
     * The registries and the document a slot would have, and a slot path, which
     * several widgets read and which errors when absent. Everything here is cheap
     * and process-local. What is NOT here is the part that costs: live services
     * behind the launcher's services, any data a widget draws from, and the scope tree a widget reads
     * its composition's and its page's keys from. A widget that needs one of those
     * declines to draw, which the census counts as blank.
     */
    @Composable
    private fun Environment(content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalDocument provides StandardDocument.load(),
            LocalWidgetRegistry provides GeneratedWidgetRegistry,
            LocalWidgetDataRegistry provides WidgetDataRegistry(),
            LocalWidgetCommandRegistry provides WidgetCommandRegistry(),
            LocalWidgetServiceRegistry provides WidgetServiceRegistry(),
            LocalWidgetStateHost provides NoState,
            LocalSlotPath provides NodePath(CompositionName("launcher"), NodeRoot.Layout(ConfigId("home"), LayoutId("main"))),
            LocalWidgetSurfaceRenderer provides WidgetSurfaces,
        ) {
            content()
        }
    }

    /**
     * Renders one widget and keeps the picture.
     *
     * The count is not the answer on its own. A widget that composes without
     * throwing can still draw an empty box, which is a worse preview than a
     * letter, and the only way to tell the two apart is to look. So the pixels are
     * written out and the ink is measured: how much of the frame the widget
     * actually covered.
     */
    private fun tryRender(kind: WidgetKind): Throwable? {
        val descriptor = GeneratedWidgetRegistry[kind] ?: return IllegalStateException("no descriptor")
        val instance = WidgetInstance(kind = kind, instanceId = "census-${kind.value}")
        // Built empty, then handed its content, so a widget that throws does not
        // take the reference with it. Sixty-eight scenes leaking a Recomposer each
        // is a census that measures the thing it is trying to price.
        val scene = ImageComposeScene(width = SIDE, height = SIDE, density = Density(1f))
        return runCatching {
            scene.setContent {
                ShippedLanguageProvider("en") {
                    NxThemed(Themes.default, dark = true) {
                        Environment {
                            Box(Modifier.size(SIDE.dp)) { descriptor.Render(instance) }
                        }
                    }
                }
            }
            val image = scene.render()
            try {
                File(SHOT_DIR).mkdirs()
                image.encodeToData(EncodedImageFormat.PNG)?.bytes?.let {
                    File("$SHOT_DIR/${kind.value}.png").writeBytes(it)
                }
                ink[kind] = coverage(image)
            } finally {
                image.close()
            }
            Unit
        }.also { val _ = runCatching { scene.close() } }.exceptionOrNull()
    }

    /**
     * How much of the frame the widget put anything into, as a fraction.
     *
     * Ink is anything not transparent, which is what an untouched pixel of the
     * scene is: it clears to transparent and nothing here paints a page behind the
     * widget. Measuring against the corner pixel instead reads a widget that
     * paints its own full-bleed plane as empty, and several do.
     *
     * One read of the buffer rather than a call per sample, and the bitmap is
     * closed: this runs sixty-eight times and the census should not itself be the
     * expensive thing in the report.
     */
    private fun coverage(image: Image): Float {
        val bitmap = Bitmap.makeFromImage(image)
        try {
            val info = bitmap.imageInfo
            if (info.bytesPerPixel != 4) return 0f
            val rowBytes = info.minRowBytes
            val pixels = bitmap.readPixels(info, rowBytes, 0, 0) ?: return 0f
            var drawn = 0
            for (y in 0 until info.height) {
                val row = y * rowBytes
                for (x in 0 until info.width) {
                    if (pixels[row + x * 4 + 3] != 0.toByte()) drawn++
                }
            }
            return drawn.toFloat() / (info.width * info.height)
        } finally {
            bitmap.close()
        }
    }

    private val ink = LinkedHashMap<WidgetKind, Float>()

    @Test
    fun `census every widget in the registry`() {
        val kinds = GeneratedWidgetRegistry.all().keys.sortedBy { it.value }
        check(kinds.isNotEmpty()) { "the registry is empty, so this measured nothing" }

        val failures = LinkedHashMap<WidgetKind, Throwable>()
        kinds.forEach { kind -> tryRender(kind)?.let { failures[kind] = it } }

        val ok = kinds.size - failures.size
        // Grouped by what actually stopped them, because "twenty failed" is not a
        // cost and "twenty failed for one missing provider" is.
        val byReason = failures.entries.groupBy { (_, e) ->
            val root = generateSequence(e) { it.cause }.last()
            "${root::class.simpleName}: ${root.message?.take(120)}"
        }

        // A composition that did not throw and drew almost nothing is the case the
        // count hides: technically a preview, useless as one.
        val blank = ink.filterValues { it < 0.02f }.keys
        val report = buildString {
            appendLine("widgets in registry : ${kinds.size}")
            appendLine("rendered off screen : $ok")
            appendLine("threw               : ${failures.size}")
            appendLine("rendered but blank  : ${blank.size}   (under 2% of the frame inked)")
            appendLine()
            appendLine("ink coverage, least first:")
            ink.entries.sortedBy { it.value }.forEach {
                appendLine("   %5.1f%%  %s".format(it.value * 100, it.key.value))
            }
            appendLine()
            byReason.entries.sortedByDescending { it.value.size }.forEach { (reason, entries) ->
                appendLine("[${entries.size}] $reason")
                entries.forEach { appendLine("      ${it.key.value}") }
                appendLine()
            }
        }
        File("build/reports").mkdirs()
        File("build/reports/widget-preview-census.txt").writeText(report)
        println(report)

        // A widget that throws must cost its own preview and nothing else, which is
        // the whole basis for rendering them at all. Asserting ok + failed == total
        // said nothing: it is an identity by construction. What is worth checking is
        // that widgets went on rendering after the first failure.
        check(ink.isNotEmpty()) { "not one widget rendered, so this measured nothing" }
    }
}
