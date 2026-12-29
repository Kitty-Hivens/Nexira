package dev.hivens.ui.press

import androidx.compose.foundation.Indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import dev.hivens.look.feedback.api.Feedback
import dev.hivens.look.feedback.api.FeedbackTarget
import dev.hivens.look.sound.api.SoundRole
import dev.hivens.look.sound.api.Sounds
import dev.hivens.look.sound.api.rememberSounds
import androidx.compose.ui.semantics.Role
import dev.hivens.ui.cursor.CursorRole
import dev.hivens.ui.cursor.cursor
import androidx.compose.foundation.clickable as foundationClickable
import androidx.compose.foundation.combinedClickable as foundationCombinedClickable
import androidx.compose.foundation.selection.selectable as foundationSelectable
import androidx.compose.foundation.selection.toggleable as foundationToggleable

// Compose's press modifiers under the pointer the look has for a press. Compose leaves the pointer to
// whoever writes the modifier, so a press written with its own has none, and one look could never put a
// hand over every button. These are called the same and take the same, and the project's scan refuses
// Compose's own anywhere else. One given no indication shows the one the feedback axis answers for a
// control, asked where it is pressed, so nothing set around it decides how a press looks. A press makes the
// look's sound for it as it is taken, whatever took it, a pointer or the keyboard.

/** How a press on a control shows, as the feedback axis answers it here. */
@Composable
fun pressIndication(): Indication = Feedback.indication(FeedbackTarget.Control)

/** The pointer the look has for something that is pressed, [enabled] or not. */
fun Modifier.pressCursor(enabled: Boolean = true): Modifier = cursor(if (enabled) CursorRole.Pressable else CursorRole.Disabled)

/** What a press is written with here: the look's pointer over it, and the look's sounds to play as it is taken. */
private fun Modifier.pressed(enabled: Boolean, press: @Composable Modifier.(Sounds) -> Modifier): Modifier =
    pressCursor(enabled).composed { press(rememberSounds()) }

private fun Sounds.on(role: SoundRole, act: () -> Unit): () -> Unit = {
    play(role)
    act()
}

/** On a shade brighter than off. */
private fun Sounds.onSwitch(act: (Boolean) -> Unit): (Boolean) -> Unit = { on ->
    play(SoundRole.Press, pitch = if (on) 1.04f else 0.97f)
    act(on)
}

/** A press that turns from one of several to another, a tab's. */
internal fun Modifier.turnable(interactionSource: MutableInteractionSource, onClick: () -> Unit): Modifier =
    pressed(enabled = true) { sounds -> foundationClickable(interactionSource, indication = null, onClick = sounds.on(SoundRole.Turn, onClick)) }

/** Compose's clickable, with the look's pointer. */
fun Modifier.clickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier = pressed(enabled) { sounds ->
    foundationClickable(interactionSource, pressIndication(), enabled, onClickLabel, role, sounds.on(SoundRole.Press, onClick))
}

/** Compose's clickable with an indication of its own, with the look's pointer. */
fun Modifier.clickable(
    interactionSource: MutableInteractionSource?,
    indication: Indication?,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier = pressed(enabled) { sounds ->
    foundationClickable(interactionSource, indication, enabled, onClickLabel, role, sounds.on(SoundRole.Press, onClick))
}

/** Compose's combinedClickable, with the look's pointer. */
fun Modifier.combinedClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    hapticFeedbackEnabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier = pressed(enabled) { sounds ->
    foundationCombinedClickable(interactionSource, pressIndication(), enabled, onClickLabel, role, onLongClickLabel, onLongClick, onDoubleClick, hapticFeedbackEnabled, sounds.on(SoundRole.Press, onClick))
}

/** Compose's combinedClickable with an indication of its own, with the look's pointer. */
fun Modifier.combinedClickable(
    interactionSource: MutableInteractionSource?,
    indication: Indication?,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    hapticFeedbackEnabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = pressed(enabled) { sounds ->
    foundationCombinedClickable(interactionSource, indication, enabled, onClickLabel, role, onLongClickLabel, onLongClick, onDoubleClick, hapticFeedbackEnabled, sounds.on(SoundRole.Press, onClick))
}

/** Compose's selectable, with the look's pointer. */
fun Modifier.selectable(
    selected: Boolean,
    enabled: Boolean = true,
    role: Role? = null,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier = pressed(enabled) { sounds ->
    foundationSelectable(selected, interactionSource, pressIndication(), enabled, role, sounds.on(SoundRole.Press, onClick))
}

/** Compose's selectable with an indication of its own, with the look's pointer. */
fun Modifier.selectable(
    selected: Boolean,
    interactionSource: MutableInteractionSource?,
    indication: Indication?,
    enabled: Boolean = true,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier = pressed(enabled) { sounds ->
    foundationSelectable(selected, interactionSource, indication, enabled, role, sounds.on(SoundRole.Press, onClick))
}

/** Compose's toggleable, with the look's pointer. */
fun Modifier.toggleable(
    value: Boolean,
    enabled: Boolean = true,
    role: Role? = null,
    interactionSource: MutableInteractionSource? = null,
    onValueChange: (Boolean) -> Unit,
): Modifier = pressed(enabled) { sounds ->
    foundationToggleable(value, interactionSource, pressIndication(), enabled, role, sounds.onSwitch(onValueChange))
}

/** Compose's toggleable with an indication of its own, with the look's pointer. */
fun Modifier.toggleable(
    value: Boolean,
    interactionSource: MutableInteractionSource?,
    indication: Indication?,
    enabled: Boolean = true,
    role: Role? = null,
    onValueChange: (Boolean) -> Unit,
): Modifier = pressed(enabled) { sounds ->
    foundationToggleable(value, interactionSource, indication, enabled, role, sounds.onSwitch(onValueChange))
}
