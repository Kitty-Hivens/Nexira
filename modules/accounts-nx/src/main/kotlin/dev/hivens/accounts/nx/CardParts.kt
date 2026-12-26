package dev.hivens.accounts.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.i18n.api.strings
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxSwitch
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.Status

/** From the edges of the card to what stands in it. */
internal val CARD_EDGE = 20.dp

/** The room inside a field of a sign-in form. */
internal val FIELD_INSET = PaddingValues(horizontal = 16.dp, vertical = 14.dp)

internal val fieldText: TextStyle
    @Composable get() = NxType.bodyLarge.copy(color = NxInk.main, fontSize = 16.sp)

/** The one thing a form is for: a bar in the lead colour over its whole width, and a spinner in it while it is under way. */
@Composable
internal fun MainAction(label: String, onClick: () -> Unit, working: Boolean = false) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val lead = NxColor.lead().let { if (hovered && !working) lerp(it, Color.White, 0.14f) else it }
    Box(
        Modifier.fillMaxWidth().height(56.dp).clip(NxShapes.control).background(Brush.horizontalGradient(listOf(lead, lerp(lead, Color.Black, 0.18f))))
            .hoverable(interaction).clickable(interactionSource = interaction, indication = null, enabled = !working, role = Role.Button, onClick = onClick)
            // The label gives way to the spinner, and the button keeps its name.
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val ink = NxColor.on(NxColor.lead())
        if (working) NxSpinner(Modifier.size(24.dp), strokeWidth = 3.dp, color = ink)
        else NxText(label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A second thing to do, as a plate of the card's own colour. */
@Composable
internal fun SideAction(label: String, icon: IconKey, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = NxInk.main) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        modifier.height(60.dp).background(NxColor.wash(NxInk.main, if (hovered) 0.2f else 0.13f)).hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = CARD_EDGE),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Symbol(icon, contentDescription = null, tint = tint, size = 24.dp)
        NxText(label, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** What went wrong, where the person is looking. */
@Composable
internal fun Trouble(text: String) {
    val error = NxColor.status(Status.Error)
    Row(
        Modifier.fillMaxWidth().clip(NxShapes.control).background(NxColor.wash(error, 0.18f)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Symbol(NxIcon.Warning, contentDescription = null, tint = error, size = 22.dp)
        NxText(text, fontSize = 15.sp, lineHeight = 20.sp, color = NxInk.main)
    }
}

/** The least of the actions, a word in the lead colour in the middle of its line. */
@Composable
internal fun TextAction(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        Modifier.fillMaxWidth().height(44.dp).clip(NxShapes.control).background(NxColor.wash(NxInk.main, if (hovered) 0.08f else 0f)).hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { NxText(label, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = NxColor.lead(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** Says that what a sign-in keeps goes to a file of the launcher's, where that is so. For every form whose sign-in is going to be kept. */
@Composable
internal fun KeptInFileLine() {
    if (rememberScopedSource(AccountKeys.KeptInFile).valueOrNull() == true) {
        NxText(strings(AccountsNxModule.ID).text("loginKeptInFile"), fontSize = 14.sp, lineHeight = 20.sp, color = NxInk.quiet)
    }
}

/** Whether the sign-in is kept for the next start. The choice is kept as it is turned. */
@Composable
internal fun KeepRow(label: String) {
    val on = rememberScopedSource(AccountKeys.Remember).valueOrNull() ?: return
    val set = rememberScopedCommand(AccountKeys.SetRemember) ?: return
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        NxText(label, Modifier.weight(1f), fontSize = 16.sp, color = NxInk.main)
        NxSwitch(checked = on, onCheckedChange = set)
    }
}
