package dev.hivens.ui.nx

import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GeomSize
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.theme.TestTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import org.junit.jupiter.api.Tag

/** Throwaway: the real transport glyphs against the ones I drew by hand. */
@Tag("integration")
class GlyphCompareProbe {

    /** What I drew yesterday, kept verbatim for the comparison. */
    @Composable
    private fun HandDrawn(forward: Boolean) {
        val tint = NxInk.main
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(18.dp)) {
                val w = size.width
                val h = size.height * 0.78f
                val top = (size.height - h) / 2f
                val triW = w * 0.60f
                val barW = w * 0.13f
                val gap = w * 0.06f
                val total = triW + gap + barW
                val x0 = (w - total) / 2f
                val p = Path()
                if (forward) {
                    p.moveTo(x0, top); p.lineTo(x0 + triW, top + h / 2f); p.lineTo(x0, top + h); p.close()
                    drawPath(p, tint)
                    drawRect(tint, topLeft = Offset(x0 + triW + gap, top), size = GeomSize(barW, h))
                } else {
                    val xEnd = x0 + total
                    p.moveTo(xEnd, top); p.lineTo(xEnd - triW, top + h / 2f); p.lineTo(xEnd, top + h); p.close()
                    drawPath(p, tint)
                    drawRect(tint, topLeft = Offset(x0, top), size = GeomSize(barW, h))
                }
            }
        }
    }

    @Composable
    private fun Real(icon: dev.hivens.ui.icons.IconKey) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Symbol(icon, null, tint = NxInk.main, fill = 1f, weight = 500, modifier = Modifier.size(22.dp))
        }
    }

    @Composable
    private fun Label(t: String) {
        NxText(t, style = NxType.labelSmall, color = NxInk.quiet)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun probe() {
        val d = 6f
        val scene = ImageComposeScene((230 * d).toInt(), (86 * d).toInt(), density = Density(d)) {
            NxThemed(TestTheme, dark = true) {
                Column(
                    Modifier.fillMaxSize().background(NxColor.page).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Label("real")
                        Real(NxIcon.SkipPrevious)
                        Real(NxIcon.Pause)
                        Real(NxIcon.SkipNext)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Label("mine")
                        HandDrawn(forward = false)
                        Real(NxIcon.Pause)
                        HandDrawn(forward = true)
                    }
                }
            }
        }
        val img = scene.render()
        scene.close()
        File("build/render").mkdirs()
        img.encodeToData(EncodedImageFormat.PNG)?.bytes?.let { File("build/render/glyph-compare.png").writeBytes(it) }
    }
}