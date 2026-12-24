package dev.hivens.window.sdl

import dev.hivens.window.api.FrameArea
import dev.hivens.window.api.FramePart
import dev.hivens.window.api.FrameRole
import dev.hivens.window.api.WindowAllows
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What the window manager is told is at a point of a window that draws its own frame.
 *
 * A pure function of a point and the window, so it is held to its answers here rather than by dragging a window about.
 */
class FrameRegionsTest {

    private val width = 800
    private val height = 600
    private val grip = 6

    private fun regions(build: FrameRegions.() -> Unit = {}) = FrameRegions().apply(build)

    private fun FrameRegions.at(
        x: Int,
        y: Int,
        resizable: Boolean = true,
        filling: Boolean = false,
        movable: Boolean = true,
        grip: Int = this@FrameRegionsTest.grip,
        takes: (Float, Float) -> Boolean = { _, _ -> false },
    ) = at(x, y, width, height, grip, WindowAllows(resizable = resizable, movable = movable), filling, takes)

    private fun FrameRegions.put(id: String, area: FrameArea?, exclusion: Boolean) = put(FramePart(id, area, if (exclusion) FrameRole.Keeps else FrameRole.Drag))

    private fun bar(left: Float = 0f, top: Float = 0f, right: Float = 800f, bottom: Float = 40f) =
        FrameArea(left, top, right, bottom)

    @Test
    fun `a point in nothing in particular is content`() {
        assertEquals(WindowRegion.Content, regions().at(400, 300))
    }

    @Test
    fun `the bar is dragged by, and what sits in it keeps its own presses`() {
        val regions = regions {
            put("bar", bar(), exclusion = false)
            put("buttons", FrameArea(700f, 0f, 800f, 40f), exclusion = true)
        }
        assertEquals(WindowRegion.Drag, regions.at(400, 20))
        assertEquals(WindowRegion.Content, regions.at(750, 20), "a caption button the window manager swallowed is a button that does nothing")
        assertEquals(WindowRegion.Content, regions.at(400, 60), "below the bar is content")
    }

    /**
     * The fault a floating window manager showed: a toolbar drawn over the bar by a layer of its own registered nothing,
     * so its buttons were part of the bar and a press on one moved the window. What the interface says takes a press
     * keeps it, whoever drew it.
     */
    @Test
    fun `whatever the interface takes a press at is not dragged by, wherever it was drawn`() {
        val regions = regions { put("bar", bar(), exclusion = false) }
        val toolbarButton = FrameArea(300f, 5f, 340f, 35f)
        val takes = { x: Float, y: Float -> x in toolbarButton.left..toolbarButton.right && y in toolbarButton.top..toolbarButton.bottom }
        assertEquals(WindowRegion.Content, regions.at(320, 20, takes = takes), "a button over the bar was dragged by")
        assertEquals(WindowRegion.Drag, regions.at(400, 20, takes = takes), "the bar beside it stopped dragging")
        assertEquals(WindowRegion.Top, regions.at(320, 2, takes = takes), "an edge is still an edge")
    }

    @Test
    fun `a region is forgotten with a null`() {
        val regions = regions { put("bar", bar(), exclusion = false) }
        assertEquals(WindowRegion.Drag, regions.at(400, 20))
        regions.put("bar", null, exclusion = false)
        assertEquals(WindowRegion.Content, regions.at(400, 20))
    }

    @Test
    fun `a window the window manager places itself is not dragged by its bar`() {
        assertEquals(WindowRegion.Content, regions { put("bar", bar(), exclusion = false) }.at(400, 20, movable = false))
    }

    @Test
    fun `every edge and every corner answers for itself`() {
        val regions = regions()
        assertEquals(WindowRegion.Left, regions.at(2, 300))
        assertEquals(WindowRegion.Right, regions.at(798, 300))
        assertEquals(WindowRegion.Top, regions.at(400, 2))
        assertEquals(WindowRegion.Bottom, regions.at(400, 598))
        assertEquals(WindowRegion.TopLeft, regions.at(1, 1))
        assertEquals(WindowRegion.TopRight, regions.at(799, 1))
        assertEquals(WindowRegion.BottomLeft, regions.at(1, 599))
        assertEquals(WindowRegion.BottomRight, regions.at(799, 599))
    }

    @Test
    fun `a corner wins over the edges it is made of, and over the bar that runs through it`() {
        val regions = regions { put("bar", bar(), exclusion = false) }
        assertEquals(WindowRegion.TopLeft, regions.at(1, 1), "somebody grabbing a corner means the corner")
        assertEquals(WindowRegion.Top, regions.at(400, 1), "the top edge runs through the bar and is still the edge")
        assertEquals(WindowRegion.Drag, regions.at(400, 10), "a hair lower is the bar again")
    }

    @Test
    fun `a window that fills the screen has no edges to pull`() {
        val regions = regions { put("bar", bar(), exclusion = false) }
        assertEquals(WindowRegion.Content, regions.at(400, 300, filling = true))
        assertEquals(WindowRegion.Drag, regions.at(400, 1, filling = true), "the bar reaches the top edge instead")
        assertEquals(WindowRegion.Content, regions.at(1, 599, filling = true))
    }

    @Test
    fun `a window the person may not resize has no edges either`() {
        val regions = regions()
        assertEquals(WindowRegion.Content, regions.at(1, 1, resizable = false))
        assertEquals(WindowRegion.Content, regions.at(400, 598, resizable = false))
    }

    @Test
    fun `a window of no size is asked about nothing`() {
        assertEquals(WindowRegion.Content, FrameRegions().at(0, 0, 0, 0, grip, WindowAllows(), filling = false) { _, _ -> false })
    }

    @Test
    fun `a grip of nothing leaves the edges to the content`() {
        assertEquals(WindowRegion.Content, regions().at(0, 0, grip = 0))
    }

    @Test
    fun `two bars both drag, and an exclusion only cuts the one it lies in`() {
        val regions = regions {
            put("top", bar(), exclusion = false)
            put("side", FrameArea(0f, 100f, 60f, 500f), exclusion = false)
            put("field", FrameArea(100f, 0f, 300f, 40f), exclusion = true)
        }
        assertEquals(WindowRegion.Drag, regions.at(400, 20))
        assertEquals(WindowRegion.Content, regions.at(200, 20), "the field in the bar keeps its presses")
        assertEquals(WindowRegion.Drag, regions.at(30, 300), "the side bar is untouched by the field's exclusion")
    }
}
