package dev.hivens.decor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.hivens.decor.api.ParticleContribution
import dev.hivens.decor.api.ParticlePalette
import dev.hivens.module.api.ModuleContribution
import dev.hivens.ui.effects.Mote
import dev.hivens.ui.effects.NxParticleField
import dev.hivens.ui.effects.ParticleDensity
import dev.hivens.ui.effects.ParticleRule
import dev.hivens.widget.api.DerivedWidgets
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.api.widgetPropsJson
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import dev.hivens.widget.model.WidgetSizing
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** What a person sets on a field another module brought: how thick it is. The field itself is that module's. */
@Serializable
internal data class BroughtParticlesProps(
    @PropLabel("widget.decor.particles.density") val density: ParticleDensity = ParticleDensity.Even,
)

/** Each field of a module as a widget of that module, `<module>.particles.<id>`, which a saved layout names it by. */
internal object BroughtParticles : DerivedWidgets {
    override val id: String = "decor.particles.brought"
    override val label: String = "Particles"

    override fun widgetsOf(moduleId: String, brought: List<ModuleContribution>): WidgetRegistry {
        val widgets = brought.filterIsInstance<ParticleContribution>()
            .associate { field -> WidgetKind("$moduleId.particles.${field.id}").let { it to FieldWidget(it, field) } }
        return object : WidgetRegistry {
            override fun all(): Map<WidgetKind, WidgetDescriptor> = widgets

            override fun get(kind: WidgetKind): WidgetDescriptor? = widgets[kind]
        }
    }
}

private class FieldWidget(override val kind: WidgetKind, field: ParticleContribution) : WidgetDescriptor {
    override val displayName: String = field.label
    override val removable: Boolean = true
    override val propsSerializer: KSerializer<BroughtParticlesProps> = BroughtParticlesProps.serializer()
    override val defaultPropsJson: JsonObject =
        widgetPropsJson.encodeToJsonElement(BroughtParticlesProps.serializer(), BroughtParticlesProps()).jsonObject
    override val sizing: WidgetSizing = WidgetSizing(minWidth = 80, minHeight = 80)
    private val rule = FieldRule(field)

    @Composable
    override fun Render(instance: WidgetInstance) {
        val props = instance.rememberProps<BroughtParticlesProps>()
        NxParticleField(field = rule, density = props.density, modifier = Modifier.fillMaxSize())
    }
}

/** A module's field as the rule the kit draws. */
private class FieldRule(private val field: ParticleContribution) : ParticleRule {
    override fun palette(ink: Color, quiet: Color, colors: List<Color>): List<Color> =
        field.palette(ParticlePalette(ink, quiet, colors)).ifEmpty { listOf(ink) }

    override fun moteAt(i: Int, t: Float, w: Float, h: Float): Mote {
        val mote = field.moteAt(i, t, w, h)
        return Mote(mote.x, mote.y, mote.radius, mote.alpha, mote.colour)
    }
}
