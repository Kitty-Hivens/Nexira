package dev.hivens.pack.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.packs.api.OperationStatus
import dev.hivens.packs.api.PackOperationKind
import dev.hivens.packs.api.PackOperationView
import dev.hivens.packs.api.SourceOperation
import dev.hivens.ui.nx.NxProgressBar
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.Status

/** How far [operation] on a pack is and how it ended, in one line, whichever page started it. */
@Composable
fun PackOperationLine(operation: PackOperationView) {
    val text = operation.text(strings(PackUiKitModule.ID))
    val at = operation.status
    if (at !is OperationStatus.Running) {
        if (text != null) Line(text, at.colour())
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        NxProgressBar(if (at.total > 0) at.done.toFloat() / at.total else null, Modifier.width(150.dp))
        if (text != null) Line(text, NxInk.quiet)
    }
}

@Composable
private fun Line(text: String, colour: Color) =
    NxText(text, style = NxType.labelSmall, color = colour, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** A repair that left a file missing is no success, though it ran to its end. */
@Composable
private fun OperationStatus.colour() = NxColor.status(
    when (this) {
        is OperationStatus.Done -> Status.Success
        is OperationStatus.Repaired -> if (failed.isEmpty()) Status.Success else Status.Warning
        else -> Status.Error
    },
)

/** What an operation says of itself in the words of [s], which is this module's. Null where there is nothing to say. */
fun PackOperationView.text(s: Strings): String? = when (val at = status) {
    is OperationStatus.Running -> when {
        at.total <= 0 -> null
        kind == PackOperationKind.Repair -> s.text("packOperationRepairing", at.done, at.total, at.file)
        kind == PackOperationKind.Reattach -> s.text("packOperationReattaching", at.done, at.total, at.file)
        else -> s.text("packOperationApplying", at.done, at.total, at.file)
    }
    is OperationStatus.Done -> at.version?.let { s.text(if (kind == PackOperationKind.Reattach) "packOperationReattached" else "packOperationApplied", it) }
    is OperationStatus.Repaired ->
        if (at.failed.isEmpty()) {
            s.text("packOperationRepaired", at.checked, at.repaired)
        } else {
            s.text("packOperationRepairIncomplete", at.checked, at.repaired, at.failed.size, shortNameList(at.failed))
        }
    is OperationStatus.Failed -> s.text("packOperationFailed", at.message)
    is OperationStatus.Refused -> s.text("packOperationRefused", at.by.label(s))
    OperationStatus.GameRunning -> s.text(if (kind == PackOperationKind.Delete) "packDeleteBlockedRunning" else "packOperationBlockedRunning")
    OperationStatus.PreviewStale -> s.text("packOperationReattachStale")
    OperationStatus.Incomplete -> s.text("packOperationDeleteIncomplete")
    OperationStatus.Cancelled -> null
    is OperationStatus.SourceRefused -> at.text(s)
}

/** What a refusal of the pack's source says: that it is not loaded, or which of its operations it cannot do. */
private fun OperationStatus.SourceRefused.text(s: Strings): String = when (operation) {
    null -> s.text("packSourceRefusedMissing", origin)
    SourceOperation.Install -> s.text("packSourceRefusedInstall", origin)
    SourceOperation.Update -> s.text("packSourceRefusedUpdate", origin)
    SourceOperation.Reattach -> s.text("packSourceRefusedReattach", origin)
    SourceOperation.Repair -> s.text("packSourceRefusedRepair", origin)
}
