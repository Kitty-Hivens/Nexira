package dev.hivens.editor.props

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.i18n.api.Strings
import dev.hivens.editor.editorStrings
import dev.hivens.ui.press.IconButton
import dev.hivens.ui.press.TextButton
import dev.hivens.widget.api.widgetLabel
import dev.hivens.widget.api.widgetOptionLabel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.editor.DocumentEditor
import dev.hivens.editor.EditReach
import dev.hivens.editor.rememberPlaceLabels
import dev.hivens.editor.reachOf
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.widget.api.LocalDocument
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.resolveEntrance
import dev.hivens.widget.api.readableProps
import dev.hivens.widget.model.Entrance
import dev.hivens.widget.model.WidgetMotion
import dev.hivens.ui.nx.NxSelect
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.model.PropHidden
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.NodePath
import dev.hivens.widget.model.Insets
import dev.hivens.widget.model.propsWith
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.contentAt
import kotlin.math.roundToInt
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

// Right-edge prop editor. Opened by a widget's "tune" chrome affordance,
// which sets the host's prop target (path + instanceId). Resolves the
// live instance from the document each recomposition so external
// edits (or a reset) reflect immediately. Mounted at the same edge as
// the palette; the host hides the palette while this is open so they do
// not overlap.
@Composable
fun WidgetPropPanel(
    visible: Boolean,
    path: NodePath?,
    instanceId: String?,
    editor: DocumentEditor,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val document = LocalDocument.current
    val registry = LocalWidgetRegistry.current

    // Latch the last real target so the slide-out animation still has
    // content: on dismiss / edit-mode exit the host clears propTarget the
    // same frame `visible` goes false, which would otherwise blank the
    // panel mid-animation. The conditional write converges (same value on
    // re-composition) and only updates while a target is set.
    var lastPath by remember { mutableStateOf<NodePath?>(null) }
    var lastId   by remember { mutableStateOf<String?>(null) }
    if (path != null && instanceId != null) {
        lastPath = path
        lastId   = instanceId
    }
    val resolvePath = path ?: lastPath
    val resolveId   = instanceId ?: lastId

    val instance: WidgetInstance? = if (resolvePath != null && resolveId != null) {
        document?.contentAt(resolvePath)?.widgets?.firstOrNull { it.instanceId == resolveId }
    } else {
        null
    }
    val descriptor = instance?.let { registry[it.kind] }
    val serializer = descriptor?.propsSerializer

    AnimatedVisibility(
        // Shown for ANY targeted widget, propless included -- the Backing
        // section (per-widget glass / corner / padding) is universal, and the
        // typed-prop section only renders when the widget has a props class.
        visible  = visible && descriptor != null,
        enter    = fadeIn(spring()) + slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it },
        exit     = fadeOut(spring()) + slideOutHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it },
        modifier = modifier,
    ) {
        // Non-null inside the gate; an explicit check keeps smart-cast happy and
        // survives the exit frame where the target may have just vanished
        // (dismiss / edit-mode exit / widget removed). Uses the latched resolve*
        // so exit renders the last content. serializer stays nullable (propless).
        if (descriptor != null && resolvePath != null && resolveId != null
        ) {
            PropPanelBody(
                descriptor = descriptor,
                serializer = serializer,
                instance   = instance,
                path       = resolvePath,
                instanceId = resolveId,
                editor     = editor,
                onDismiss  = onDismiss,
            )
        }
    }
}

@Composable
private fun PropPanelBody(
    descriptor: WidgetDescriptor,
    serializer: KSerializer<*>?,
    instance: WidgetInstance,
    path: NodePath,
    instanceId: String,
    editor: DocumentEditor,
    onDismiss: () -> Unit,
) {
    val s = editorStrings()
    val placeLabelOf = rememberPlaceLabels()
    val sd = serializer?.descriptor
    // Effective values: the encoded default baseline overlaid with the
    // instance's stored overrides, the ones the widget can read. Every key is
    // present, so each field's current value is non-null. A stored value the
    // widget cannot read is left out here as it is when the widget decodes, so
    // the row shows the default the widget is drawing with and says why.
    val readable: JsonObject = remember(serializer, instance.props) {
        serializer?.let { readableProps(it, instance.props) } ?: instance.props
    }
    val effective: JsonObject = remember(descriptor.defaultPropsJson, readable) {
        JsonObject(descriptor.defaultPropsJson + readable)
    }

    NxSurface(
        // A popup: solid and above everything, so a settings panel stays readable
        // and does not composite with the layers it floats over.
        kind     = SurfaceKind.Popup,
        shape    = NxShapes.sheet,
        shadowDp = PANEL_SHADOW_DP,
        modifier = Modifier
            .width(320.dp)
            .fillMaxHeight()
            .padding(top = 64.dp, bottom = 96.dp, end = 16.dp),
    ) {
    Column(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier              = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Symbol(icon = NxIcon.Tune,
                    contentDescription = null,
                    tint               = NxColor.lead(),
                    modifier           = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                NxText(
                    text       = widgetLabel(descriptor.kind, descriptor.displayName),
                    style      = NxType.titleSmall,
                    color      = NxInk.main,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Symbol(icon = NxIcon.Close,
                    contentDescription = s.text("editorClose"),
                    tint               = NxInk.quiet,
                    modifier           = Modifier.size(16.dp),
                )
            }
        }
        // Whom a change reaches, said before anything is changed: a frame widget or a shared slot changes every screen,
        // and where the widget is shown is its own condition.
        LocalDocument.current?.let { document ->
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 6.dp)) {
                val reach = document.reachOf(path, instance)
                ScopeLine(s.text(if (reach == EditReach.EveryScreen) "editorReachEveryScreen" else "editorReachThisScreen"))
                instance.shownOn?.let { ScopeLine(s.text("editorShownOn", it.joinToString(transform = placeLabelOf))) }
                if (instance.hiddenOn.isNotEmpty()) ScopeLine(s.text("editorHiddenOn", instance.hiddenOn.joinToString(transform = placeLabelOf)))
            }
        }

        Column(
            modifier            = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (sd != null) {
                for (i in 0 until sd.elementsCount) {
                    val anns = sd.getElementAnnotations(i)
                    if (anns.any { it is PropHidden }) continue
                    val name = sd.getElementName(i)
                    val labelKey = anns.filterIsInstance<PropLabel>().firstOrNull()?.value ?: name
                    val label = widgetLabel(descriptor.kind, labelKey)
                    val element = sd.getElementDescriptor(i)
                    val cur = rowValue(element, effective[name] ?: continue) ?: continue
                    if (name in instance.props && name !in readable) {
                        NxText(
                            text  = s.text("editorPropUnreadable"),
                            style = NxType.bodySmall,
                            color = NxColor.status(Status.Warning),
                        )
                    }
                    PropFieldRow(
                        label       = label,
                        element     = element,
                        annotations = anns,
                        current     = cur,
                        optionLabels = choicesOf(element, anns).associateWith { widgetOptionLabel(descriptor.kind, labelKey, it) },
                        onChange    = { newValue ->
                            // What differs from the declaration, not the whole
                            // effective object.
                            //
                            // Writing everything froze every other field at the
                            // default of the day, so a later release that moved
                            // one could no longer move this instance, and the
                            // frozen value read exactly like a choice the user
                            // had made. A field put back to its default drops
                            // out of the record again and follows the
                            // declaration, which is the same rule read by
                            // [effective] one screen up.
                            editor.props(path, instanceId, name) { stored ->
                                propsWith(descriptor.defaultPropsJson, stored, name, newValue)
                            }
                        },
                    )
                }
                Spacer(Modifier.size(8.dp))
            }

            // Outer spacing, read off the placement so every widget carries it, the
            // players (which paint their own plane and reach no backing rows) included.
            // Above Backing because it frames the widget rather than describing its plane.
            PaddingSection(
                padding = instance.placement?.padding ?: Insets(),
                write   = { key, change -> editor.padding(path, instanceId, key, change) },
            )
            Spacer(Modifier.size(8.dp))

            // How it arrives, on every widget: the character it declares or one of
            // its own, and the delay its place in the slot gives it or one pinned.
            val order = LocalDocument.current?.contentAt(path)?.widgets
                ?.indexOfFirst { it.instanceId == instanceId }?.coerceAtLeast(0) ?: 0
            MotionSection(
                entrance = descriptor.resolveEntrance(instance),
                delayMs  = instance.motion?.delayMs ?: Motion.stagger(order),
                write    = { key, change -> editor.motion(path, instanceId, key, change) },
            )
            Spacer(Modifier.size(8.dp))

        }

        TextButton(
            onClick  = { editor.reset(path, instanceId) },
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
        ) {
            Symbol(NxIcon.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            NxText(s.text("editorResetToDefault"), style = NxType.labelMedium)
        }
    }
    }
}

@Composable
private fun ScopeLine(text: String) {
    NxText(text = text, style = NxType.bodySmall, color = NxInk.quiet)
}

/**
 * How far the editor's docked panels stand off the page.
 *
 * One number across the three of them, because they are one kind of thing and
 * were three hand-rolled planes that happened to agree.
 */
internal const val PANEL_SHADOW_DP = 18f


/**
 * How the widget arrives when the surface it is on opens.
 *
 * The character is chosen from the closed set by name, never as a duration, so
 * every choice here is one the motion scale already draws well. The delay opens on
 * what the widget waits now, its place in the slot unless it pins one, and moving
 * it pins that number.
 */
@Composable
private fun MotionSection(entrance: Entrance, delayMs: Int, write: (key: String, change: (WidgetMotion) -> WidgetMotion) -> Unit) {
    val s = editorStrings()
    NxText(
        text       = s.text("editorMotionTitle"),
        style      = NxType.labelMedium,
        color      = NxInk.quiet,
        fontWeight = FontWeight.SemiBold,
    )
    PanelRow(s.text("editorMotionEnter")) {
        NxSelect(
            options  = Entrance.entries,
            selected = entrance,
            onSelect = { write("enter") { cur -> cur.copy(enter = it.id) } },
            label    = { it.label(s) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    LabeledSlider(
        label         = s.text("editorMotionDelay"),
        value         = delayMs.toFloat(),
        range         = 0f..WidgetMotion.MAX_DELAY_MS.toFloat(),
        format        = "%.0f",
        keyStep       = 10f,
        onValueChange = { write("delayMs") { cur -> cur.copy(delayMs = it.roundToInt()) } },
    )
}

private fun Entrance.label(s: Strings): String = when (this) {
    Entrance.None -> s.text("entranceNone")
    Entrance.Fade -> s.text("entranceFade")
    Entrance.Rise -> s.text("entranceRise")
    Entrance.Settle -> s.text("entranceSettle")
}

/**
 * The widget's outer spacing, from [Placement.padding] rather than the plane.
 *
 * On every widget, since it reserves room around the widget rather than insetting
 * anything the widget draws. An all-sides slider, with the four sides under a
 * disclosure.
 */
@Composable
private fun PaddingSection(padding: Insets, write: (key: String, change: (Insets) -> Insets) -> Unit) {
    val s = editorStrings()
    NxText(
        text       = s.text("editorPaddingTitle"),
        style      = NxType.labelMedium,
        color      = NxInk.quiet,
        fontWeight = FontWeight.SemiBold,
    )
    LabeledSlider(
        label         = s.text("editorBackingPadding"),
        value         = padding.all ?: 0f,
        range         = 0f..64f,
        format        = "%.0f",
        keyStep       = 1f,
        onValueChange = { write("all") { cur -> cur.copy(all = it) } },
    )
    var showMore by remember { mutableStateOf(false) }
    DisclosureRow(s.text("editorSurfaceMore"), showMore) { showMore = !showMore }
    AnimatedVisibility(
        visible = showMore,
        enter = Motion.reveal.enter,
        exit = Motion.reveal.exit,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Each side opens at the uniform value and, once moved, pins that side
            // independently of it.
            CornerRow(s.text("editorBackingPaddingTop"), padding.top(0f)) { write("top") { cur -> cur.copy(top = it) } }
            CornerRow(s.text("editorBackingPaddingEnd"), padding.end(0f)) { write("end") { cur -> cur.copy(end = it) } }
            CornerRow(s.text("editorBackingPaddingBottom"), padding.bottom(0f)) { write("bottom") { cur -> cur.copy(bottom = it) } }
            CornerRow(s.text("editorBackingPaddingStart"), padding.start(0f)) { write("start") { cur -> cur.copy(start = it) } }
        }
    }
}
