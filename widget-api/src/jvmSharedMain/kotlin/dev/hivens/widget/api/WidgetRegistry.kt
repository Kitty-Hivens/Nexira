package dev.hivens.widget.api

import dev.hivens.scope.missingNeeds
import androidx.compose.runtime.Composable
import dev.hivens.widget.model.Entrance
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.SurfaceSpec
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import dev.hivens.widget.model.WidgetSizing
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject

interface WidgetDescriptor {
    val kind: WidgetKind
    val displayName: String

    // false hides the remove affordance in the editor. Drives the
    // safety check on nav rail / auth panel widgets.
    val removable: Boolean

    // True when the widget paints its own plane, so nothing should paint one for
    // it and the editor should not offer to. See [dev.hivens.widget.model.Widget].
    val drawsOwnSurface: Boolean
        get() = false

    // Slot ids this widget exposes for nested sub-widgets. Empty for
    // leaves. Populated by the KSP processor from @Widget(slots = ...).
    // The editor lays a container's press layer under what these slots
    // hold, and the slot renderer draws each through the container's body.
    val slots: List<SlotId>
        get() = emptyList()

    // True for a container whose slots are named by what it holds, beyond [slots]. Populated
    // by the KSP processor from @Widget(openSlots = ...).
    val openSlots: Boolean
        get() = false

    /** Whether this widget holds widgets of its own: it declares slots, or names them by what it holds. */
    val container: Boolean
        get() = slots.isNotEmpty() || openSlots

    // The plane this widget sits on when nothing has said otherwise. Populated by
    // the KSP processor from @Widget(surface = ...); null means the widget draws
    // no plane of its own. See [resolveSurface] for how it meets an instance's.
    val defaultSurface: SurfaceSpec?
        get() = null

    // Typed-props support, populated by the KSP processor from
    // @Widget(propsClass = ...). A null serializer means the widget is
    // propless (the default) -- the editor shows no prop affordance.
    // When non-null, the editor builds its form from
    // propsSerializer.descriptor (element names / kinds / @SerialInfo
    // annotations) and reads current values from defaultPropsJson
    // overlaid with the instance's stored props. Widgets read typed
    // values via WidgetInstance.rememberProps.
    val propsSerializer: KSerializer<*>?
        get() = null

    val defaultPropsJson: JsonObject
        get() = JsonObject(emptyMap())

    // Service contracts this widget claims, populated by the KSP processor from
    // @ProvidesService / @InjectService. Names, not classes: the registry stays
    // reflection-free, and the only consumer is a comparison between the two
    // sets. Registration itself is still the widget's own provideService(...)
    // call -- the annotations describe intent, and recording them here is what
    // lets anything check that the intent is satisfiable.
    val provides: Set<String>
        get() = emptySet()

    val injects: Set<String>
        get() = emptySet()

    // What this widget needs, wants and can use, per axis. Populated by the KSP
    // processor from @Widget(minWidth = ..., prefWidth = ..., ...). Undeclared by
    // default, which reads as "no floor, no ceiling, content decides" everywhere
    // it is consulted. See [dev.hivens.widget.model.WidgetSizing].
    val sizing: WidgetSizing
        get() = WidgetSizing.UNDECLARED

    // How this widget arrives when its surface opens. Populated by the KSP
    // processor from @Widget(enter = ...). Null is [Entrance.DEFAULT]. See
    // [resolveEntrance] for how it meets an instance's own.
    val defaultEntrance: Entrance?
        get() = null

    // The source and command ids this widget reads. Populated by the KSP processor
    // from @Widget(needs = ...). The editor will not place the widget where one of
    // them has no answer, and the slot renderer draws [LocalMisplacedWidget] in its
    // place where a layout put it anyway. See [missingNeeds].
    val needs: List<String>
        get() = emptyList()

    // The id of the Boolean source this widget is shown under, or null for one shown
    // wherever it stands. Populated by the KSP processor from @Widget(shownWhen = ...).
    // Where the source answers false or nothing answers it, a slot leaves the widget out
    // altogether, and draws [LocalHiddenWidget] in its place while somebody arranges.
    // See [shownHere].
    val shownWhen: String?
        get() = null

    // The page source and command ids this container hands the widgets in its slots.
    // Populated by the KSP processor from @Widget(hands = ...). The editor admits a
    // widget needing one of them only under a container that hands it.
    val hands: List<String>
        get() = emptyList()

    @Composable
    fun Render(instance: WidgetInstance)
}

interface WidgetRegistry {
    fun all(): Map<WidgetKind, WidgetDescriptor>
    operator fun get(kind: WidgetKind): WidgetDescriptor?
}

/**
 * The plane an instance draws: its own if it has one, otherwise its widget's
 * declaration.
 *
 * The same order the props take -- declared defaults under the instance's
 * overrides -- and for the same reason. Without it a widget's plane depended on
 * how it reached the layout: seeded from the declaration when dropped from the
 * palette, absent when shipped in the bundled layout, so every bundled entry had
 * to repeat JSON its widget already carried and the two drifted apart the first
 * time one of them changed.
 *
 * A widget that wants no plane at all names an opacity of zero. That is a value
 * like any other, which "no surface record" is not: absence has to mean "nothing
 * said" for the declaration to be reachable through it.
 */
fun WidgetDescriptor.resolveSurface(instance: WidgetInstance): SurfaceSpec? =
    instance.surface ?: defaultSurface

/**
 * How an instance arrives: its own character if it names one this build knows,
 * otherwise its widget's declaration, otherwise [Entrance.DEFAULT]. Same order as
 * [resolveSurface]. An id from a newer build that this one does not know falls
 * through to the declaration rather than to nothing.
 */
fun WidgetDescriptor.resolveEntrance(instance: WidgetInstance): Entrance =
    Entrance.parse(instance.motion?.enter) ?: defaultEntrance ?: Entrance.DEFAULT
