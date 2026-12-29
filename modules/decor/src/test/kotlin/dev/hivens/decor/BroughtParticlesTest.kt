package dev.hivens.decor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import dev.hivens.decor.api.ParticleContribution
import dev.hivens.decor.api.ParticleMote
import dev.hivens.decor.api.ParticlePalette
import dev.hivens.module.api.ModuleContribution
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.theme.NxThemed
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A field another module brings is a widget of that module, under the kind a saved layout names it by. */
@Tag("integration")
class BroughtParticlesTest {

    private class Field : ParticleContribution {
        override val id = "sparks"
        override val label = "sparks"
        override fun palette(of: ParticlePalette) = listOf(Color.Yellow)
        override fun moteAt(i: Int, t: Float, w: Float, h: Float) = ParticleMote(i * 3f % w, t % h, 2f, 0.5f, i)
    }

    private object Other : ModuleContribution {
        override val id = "other"
        override val label = "other"
    }

    private val widgets = BroughtParticles.widgetsOf("looks", listOf(Other, Field()))

    @Test
    fun `a field is a widget of its module with a density, and nothing else is one`() {
        val widget = widgets.all().values.single()
        assertEquals("looks.particles.sparks", widget.kind.value)
        assertEquals("sparks", widget.displayName)
        assertTrue(widget.removable)
        assertNotNull(widget.propsSerializer)
        assertTrue("density" in widget.defaultPropsJson)
        assertNull(widgets[WidgetKind("looks.particles.nope")])
    }

    @Test
    fun `a field draws`() {
        val widget = widgets.all().values.single()
        val scene = TestScene(120, 120, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) { widget.Render(WidgetInstance(instanceId = "i", kind = widget.kind)) }
        }
        try {
            scene.render(0L)
            scene.render(500_000_000L)
        } finally {
            scene.close()
        }
    }
}
