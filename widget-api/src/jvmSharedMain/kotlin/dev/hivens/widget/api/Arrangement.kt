package dev.hivens.widget.api

import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import dev.hivens.widget.model.NodePath

/**
 * What whoever arranges a composition hooks into how its slots are drawn, for as long as somebody arranges it: the
 * chrome every widget wears, what an empty slot and a widget of a kind nobody registered draw, how a widget whose
 * condition does not hold is shown, what each slot wears, where each slot reports itself, and how the slots move.
 *
 * Published on the composition's level under [CompositionKeys.Arrangement] by an editor, which is a widget of the
 * composition like any other, a resident say. Every root of the composition is drawn with it, so it reaches every slot
 * without anybody wrapping the composition, and it goes when its publisher goes. A hook left null keeps what stands
 * above the root, a host's own diagnostics say. Where nothing is published nobody is arranging, and the slots are
 * drawn as anybody uses them.
 */
@Immutable
class Arrangement(
    /** Wraps every widget the slots draw. */
    val widget: WidgetDecorator? = null,
    /** Drawn in a slot that holds nothing. */
    val emptySlot: EmptySlotDecorator? = null,
    /** Drawn in place of a widget whose kind nobody registered. */
    val unknownWidget: UnknownWidgetDecorator? = null,
    /** Draws a widget whose show condition does not hold where it stands, which nobody arranging would see otherwise. */
    val hiddenWidget: HiddenWidgetDecorator? = null,
    /** What each slot wears, see [SlotChromeModifier]. */
    val slotChrome: SlotChromeModifier? = null,
    /** Told where each placement slot is on screen, see [SlotBoundsReporter]. */
    val reportSlot: SlotBoundsReporter? = null,
    /** Told that a slot which reported has left. */
    val withdrawSlot: ((NodePath) -> Unit)? = null,
    /** How long a slot takes to move to its new size when what it holds changes, in ms, 0 for at once. */
    val motionMs: Int = 0,
    /** Whether a placement slot fits a widget too large for it, see [LocalPlacementReflow]. */
    val reflow: Boolean = true,
    /** Whether a primary drag on an empty part of a map moves it, see [LocalMapPanOnPrimary]. */
    val mapPanOnPrimary: Boolean = true,
)

/**
 * Whether somebody arranges the composition this is drawn in: true wherever an [Arrangement] stands on its level. For a
 * widget that shows itself differently to whoever arranges it, a spacer drawing where it is, or a widget with nothing to
 * show drawing its name so it can be picked up. Provided at every root of the composition, and by a host or a test that
 * draws widgets apart from one.
 */
val LocalArranging: ProvidableCompositionLocal<Boolean> = staticCompositionLocalOf { false }

/**
 * Draws [content], a root of a composition's document, with the [Arrangement] its level holds, or with what stands
 * above where none does. The same providers either way, so somebody starting or stopping to arrange changes values and
 * never the shape of the tree, and nothing drawn is made again for it.
 */
@Composable
internal fun WithArrangement(content: @Composable () -> Unit) {
    val arrangement = rememberScopedSource(CompositionKeys.Arrangement).valueOrNull()
    CompositionLocalProvider(
        LocalArranging provides (arrangement != null || LocalArranging.current),
        LocalWidgetDecorator provides (arrangement?.widget ?: LocalWidgetDecorator.current),
        LocalEmptySlotDecorator provides (arrangement?.emptySlot ?: LocalEmptySlotDecorator.current),
        LocalUnknownWidgetDecorator provides (arrangement?.unknownWidget ?: LocalUnknownWidgetDecorator.current),
        LocalHiddenWidget provides (arrangement?.hiddenWidget ?: LocalHiddenWidget.current),
        LocalSlotChromeModifier provides (arrangement?.slotChrome ?: LocalSlotChromeModifier.current),
        LocalSlotBoundsReporter provides (arrangement?.reportSlot ?: LocalSlotBoundsReporter.current),
        LocalSlotBoundsWithdrawal provides (arrangement?.withdrawSlot ?: LocalSlotBoundsWithdrawal.current),
        LocalSlotMotionMs provides (arrangement?.motionMs ?: LocalSlotMotionMs.current),
        LocalPlacementReflow provides (arrangement?.reflow ?: LocalPlacementReflow.current),
        LocalMapPanOnPrimary provides (arrangement?.mapPanOnPrimary ?: LocalMapPanOnPrimary.current),
        content = content,
    )
}
