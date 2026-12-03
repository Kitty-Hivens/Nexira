package dev.hivens.village

import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.time.LocalDateTime
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** The snow as a simulation: it piles up where it falls, holds no steeper than snow can, and goes where it is taken. */
class SnowSimTest {

    private val width = 440
    private val height = 228
    private val layers = VillageArt(width, height, Light.at(LocalDateTime.of(2026, 12, 2, 12, 30))).paint()

    private fun sim() = SnowSim(width, height, arrayOf(layers.farTops, layers.midTops, layers.nearTops), width * height / 120, layers.homes)

    /** Runs [minutes] of snowfall in steps a frame long, with no pointer. */
    private fun SnowSim.run(minutes: Int) = repeat(minutes * 60 * 60) { advance(1f / 60f, null) }

    @Test
    fun `snow piles up on the hills it falls on, and no deeper than it can lie`() {
        val snow = sim()
        snow.run(10)
        for (depth in intArrayOf(Depth.MID, Depth.NEAR)) {
            val lying = snow.pack[depth]
            assertTrue(lying.average() > 0.3, "snow lies on layer $depth after ten minutes: ${lying.average()}")
            assertTrue(lying.all { it in 0f..7f }, "no column of layer $depth deeper than the most it holds")
        }
        assertTrue(snow.pack[Depth.FAR].all { it == 0f }, "the far hills keep no snow")
    }

    @Test
    fun `drifts slide until they are no steeper than snow holds`() {
        val snow = sim()
        snow.pack[Depth.NEAR][200] = 7f
        repeat(600) { snow.advance(1f / 60f, null) }
        for (x in 1 until width) {
            val step = abs(snow.surface(Depth.NEAR, x) - snow.surface(Depth.NEAR, x - 1))
            val terrain = abs(layers.nearTops[x] - layers.nearTops[x - 1]).toFloat()
            assertTrue(step <= terrain + 1.5f || snow.pack[Depth.NEAR][x] < 0.01f && snow.pack[Depth.NEAR][x - 1] < 0.01f, "the drift at $x stands $step over a step of $terrain")
        }
    }

    @Test
    fun `a footstep presses the snow down and a gust takes it off a crest`() {
        val snow = sim()
        snow.run(5)
        val x = width / 2
        snow.tread(Depth.MID, x, 0.4f)
        assertTrue(snow.pack[Depth.MID][x] <= 0.4f)
        val crest = layers.ridges.first { it.depth == Depth.NEAR }
        val before = snow.pack[Depth.NEAR][crest.x]
        snow.gust(crest)
        assertTrue(snow.pack[Depth.NEAR][crest.x] < before || before == 0f, "the gust took snow off the crest")
        assertTrue(snow.grains.isNotEmpty(), "and lifted it into the air")
    }

    @Test
    fun `ten minutes of snowfall, drawn`() {
        val snow = sim()
        snow.run(10)
        val art = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        fun over(px: IntArray) = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).also { it.setRGB(0, 0, width, height, px, 0, width) }
        val g = art.createGraphics()
        listOf(layers.sky, layers.clouds, layers.far, layers.mid).forEach { g.drawImage(over(it), 0, 0, null) }
        fun lying(depth: Int, tops: IntArray) {
            for (x in 0 until width) {
                val deep = snow.pack[depth][x]
                val rows = deep.toInt() + (if (deep % 1f > ((x * 5) % 4) / 4f + 0.12f) 1 else 0)
                if (rows <= 0) continue
                g.color = Color(layers.settledSnow, true); g.fillRect(x, tops[x] - rows, 1, rows)
                g.color = Color(layers.freshSnow, true); g.fillRect(x, tops[x] - rows, 1, 1)
            }
        }
        lying(Depth.MID, layers.midTops)
        g.drawImage(over(layers.near), 0, 0, null)
        lying(Depth.NEAR, layers.nearTops)
        g.dispose()
        val out = BufferedImage(width * 5, height * 5, BufferedImage.TYPE_INT_RGB)
        val o = out.createGraphics()
        o.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR)
        o.drawImage(art, 0, 0, width * 5, height * 5, null)
        o.dispose()
        File("build/render").mkdirs()
        ImageIO.write(out, "png", File("build/render/village-snowed.png"))
    }

    @Test
    fun `snow settles on a ledge of the interface, sheds as it moves and falls when it goes`() {
        val snow = sim()
        val plate = SnowSim.Ledge("plate", 150, 290, 60)
        snow.ledges(listOf(plate))
        repeat(5 * 60 * 60) { snow.advance(1f / 60f, null) }
        val lying = checkNotNull(snow.onLedges["plate"])
        assertTrue(lying.snow.average() > 0.3, "snow lies on the ledge after five minutes: ${lying.snow.average()}")
        assertTrue(lying.snow.all { it in 0f..4f }, "and no deeper than a ledge holds")
        val before = lying.snow.sum()
        snow.ledges(listOf(SnowSim.Ledge("plate", 150, 290, 64)))
        assertTrue(lying.snow.sum() < before, "a ledge that moved shed some of its snow")
        snow.grains.clear()
        snow.ledges(emptyList())
        assertTrue(snow.onLedges.isEmpty())
        assertTrue(snow.grains.any { it.depth == Depth.OVER }, "the snow of a ledge that went falls in front of everything")
    }
}
