package dev.hivens.pack.page.settings

import dev.hivens.pack.page.PackPageModule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hivens.packs.api.PackAbilities
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOperationView
import dev.hivens.packs.api.PackOrigin
import dev.hivens.i18n.api.strings
import dev.hivens.pack.ui.kit.humanSize
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.nx.DestructiveConfirmDialog
import dev.hivens.pack.ui.kit.rememberPackDeleteBlock
import dev.hivens.pack.ui.kit.rememberRunningPackGuard
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxSettingGroup
import dev.hivens.ui.nx.NxSettingRow
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.ReattachRequest
import dev.hivens.system.api.SystemKeys
import dev.hivens.scope.rememberScopedCommand
import java.nio.file.Path

/**
 * Storage and lifecycle: the pack's folder with what it takes on the disk, a repair of its files, a detach from its
 * source and the way back, and the delete.
 *
 * Everything here is a command of the packs module, which runs it for as long as it takes, so closing the sheet stops
 * none of it, and the sheet's footer says how it goes. A repair sits here and not under Version because it changes no
 * build: it restores what does not match the one installed, and leaves files the build never named alone.
 */
@Composable
internal fun PackDataSection(pack: PackInstance, instanceDir: Path, operation: PackOperationView?) {
    val s = strings(PackPageModule.ID)
    val repair = rememberScopedCommand(PackKeys.RepairPack)
    val detach = rememberScopedCommand(PackKeys.DetachPack)
    val reattach = rememberScopedCommand(PackKeys.ReattachPack)
    val delete = rememberScopedCommand(PackKeys.DeletePack)
    val measure = rememberScopedCommand(PackKeys.MeasurePack)
    val openFolder = rememberScopedCommand(SystemKeys.OpenFolder)

    // A repair rewrites whatever does not match, so it is one of the operations
    // that must not surprise a live session.
    val runningGuard = rememberRunningPackGuard(pack.id)

    var pendingDelete by remember(pack.id) { mutableStateOf(false) }
    val busy = operation?.isRunning == true
    // Everything that holds the pack, not only the operations this sheet starts: an
    // auto-update, a content install or update, a recovery at start.
    val held = busy || rememberScopedSource(PackKeys.Work).valueOrNull()?.get(pack.id) != null
    val deleteBlock = rememberPackDeleteBlock(pack.id)

    LaunchedEffect(pack.id, measure) { measure?.invoke(pack.id) }
    val sizeText = rememberScopedSource(PackKeys.Sizes).valueOrNull()?.get(pack.id)?.let { humanSize(it, s) }

    val can = rememberScopedSource(PackKeys.Abilities).valueOrNull()?.get(pack.id) ?: PackAbilities()

    // Detaching costs the pack its update source until it is reattached, so it asks. A way back is promised only where
    // there is one: an old record of the former SmartyCraft server sync has none.
    var confirmDetach by remember { mutableStateOf(false) }
    // Only a pack of a server's loses a sign-in by it: a copy is not held to the build, so the server's session is not for it.
    val bound = pack.cachedManifest?.authRequirement != null
    val detachDesc = when {
        can.detachUndoable && bound -> s.text("packSettingsDetachDescBound")
        can.detachUndoable -> s.text("packSettingsDetachDesc")
        bound -> s.text("packSettingsDetachDescFinalBound")
        else -> s.text("packSettingsDetachDescFinal")
    }

    // Reattaching drops what the player changed in the pack's mods, so it asks with
    // the list of what goes and what comes back.
    var confirmReattach by remember(pack.id) { mutableStateOf(false) }

    NxSettingGroup(s.text("packSettingsStorage")) {
        NxSettingRow(s.text("packSettingsFolder"), detail = sizeText ?: s.text("packSettingsSizeComputing")) {
            NxButton(
                s.text("packSettingsOpenFolder"),
                onClick = { openFolder?.invoke(instanceDir.toString()) },
                style = NxButtonStyle.Secondary,
                enabled = openFolder != null,
                compact = true,
            )
        }
        if (can.repair) {
            NxSettingRow(s.text("packSettingsRepair"), detail = s.text("packSettingsRepairDesc")) {
                NxButton(
                    s.text("packSettingsRepairAction"),
                    onClick = { runningGuard.run { repair?.invoke(pack.id) } },
                    style = NxButtonStyle.Secondary,
                    enabled = !busy,
                    compact = true,
                )
            }
        }
        // A pack detached from a source that is not loaded says so where its reattach would be.
        can.reattach?.let { target ->
            val source = if (target.loaded) target.source else s.text("packSourceMissing", target.source)
            NxSettingRow(s.text("packSettingsReattach", source), detail = s.text("packSettingsReattachDesc")) {
                NxButton(
                    s.text("packSettingsReattachAction"),
                    onClick = { runningGuard.run { confirmReattach = true } },
                    style = NxButtonStyle.Secondary,
                    enabled = target.loaded && !held,
                    compact = true,
                )
            }
        }
        if (pack.packRef.origin != PackOrigin.Local) {
            NxSettingRow(s.text("packSettingsDetach"), detail = detachDesc) {
                NxButton(
                    s.text("packSettingsDetachAction"),
                    onClick = { confirmDetach = true },
                    style = NxButtonStyle.Secondary,
                    // Not while other work holds the pack: the launcher refuses a
                    // detach then, and a row that did nothing on a click would read
                    // as broken.
                    enabled = !held,
                    compact = true,
                )
            }
        }
    }

    NxSettingGroup(s.text("packSettingsDangerZone"), danger = true) {
        NxSettingRow(s.text("packSettingsDelete"), detail = deleteBlock ?: s.text("packSettingsDeleteDesc")) {
            NxButton(
                s.text("packSettingsDelete"),
                onClick = { pendingDelete = true },
                style = NxButtonStyle.Destructive,
                enabled = deleteBlock == null,
                compact = true,
            )
        }
    }

    runningGuard.Dialog()

    if (confirmDetach) {
        DestructiveConfirmDialog(
            title        = s.text("packSettingsDetach"),
            body         = detachDesc,
            confirmLabel = s.text("packSettingsDetachAction"),
            dismissLabel = s.text("editorCancel"),
            onConfirm    = { detach?.invoke(pack.id) },
            onDismiss    = { confirmDetach = false },
        )
    }

    can.reattach?.takeIf { confirmReattach }?.let { target ->
        ReattachConfirmDialog(
            packId     = pack.id,
            sourceName = target.source,
            onConfirm  = { confirmed -> reattach?.invoke(ReattachRequest(pack.id, confirmed)) },
            onDismiss  = { confirmReattach = false },
        )
    }

    if (pendingDelete) {
        DestructiveConfirmDialog(
            title = s.text("packCardDeleteTitle"),
            body = s.text("packCardDeleteBody"),
            confirmLabel = s.text("packSettingsDelete"),
            dismissLabel = s.text("editorCancel"),
            onConfirm = {
                pendingDelete = false
                delete?.invoke(pack.id)
            },
            onDismiss = { pendingDelete = false },
        )
    }
}
