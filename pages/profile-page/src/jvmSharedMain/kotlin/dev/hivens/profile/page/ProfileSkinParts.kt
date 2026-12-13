package dev.hivens.profile.page

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SkinUpload
import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.i18n.api.Strings
import dev.hivens.accounts.api.outcomeOf
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.press.IconButton
import dev.hivens.ui.press.OutlinedButton
import java.util.UUID
import dev.hivens.widget.api.FileRequest
import dev.hivens.scope.LocalScope
import dev.hivens.widget.api.PickedCopies
import dev.hivens.widget.api.WindowKeys
import dev.hivens.widget.api.pickFiles
import dev.hivens.scope.rememberScopedCommand
import kotlinx.coroutines.launch
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

// Shared skin pieces for the profile surface: the upload/refresh logic
// ([rememberSkinUploader]) and its block + status renderers, beside the
// wardrobe's live 3D view ([dev.hivens.wardrobe.page.SkinHero]). Reused by the Account tab (skin-forward
// hero) and the dormant skin-studio widget, so upload lives in exactly one place.

/** Pick-a-PNG-and-upload plus refresh, with a transient [status]. Invalidates the
 *  cache and calls onSkinChanged so a sibling [dev.hivens.wardrobe.page.SkinHero] re-loads. */
class SkinUploader internal constructor(
    val status: UploadStatus,
    val pick: () -> Unit,
    val refresh: () -> Unit,
)

/**
 * The uploader for the account of [providerKey], whose player is [playerName]. The
 * upload is the accounts module's, signed with the account's own session, or with the
 * session the launcher is signed in as where [asSignedIn] says so, which this never
 * holds either way.
 */
@Composable
fun rememberSkinUploader(
    providerKey: String,
    playerName: String,
    asSignedIn: Boolean = false,
    onSkinChanged: () -> Unit,
): SkinUploader {
    val s = strings(ProfilePageModule.ID)
    val skins = profileSkins()
    val scope = rememberCoroutineScope()
    // The picker is UI and belongs to the composition. The upload that follows it
    // does not stop because the reader left the screen mid-upload, and neither does
    // the wait for how it ended.
    val uploadScope = skins?.appScope
    val upload = rememberScopedCommand(AccountKeys.UploadSkin)
    val level = LocalScope.current
    var status by remember { mutableStateOf<UploadStatus>(UploadStatus.None) }
    val files = rememberScopedCommand(WindowKeys.PickFiles)

    val pick: () -> Unit = pick@{
        // One upload at a time, as the diagnostic bundle's button holds one write:
        // a second file picked while the first was still uploading raced it, and the
        // skin that stayed was whichever POST landed last.
        if (status == UploadStatus.Loading) return@pick
        val files = files ?: return@pick
        val skins = skins ?: return@pick
        val uploadScope = uploadScope ?: return@pick
        scope.launch {
            val request = FileRequest(title = s.text("profileUploadSkin"), extensions = listOf("png"))
            val picked = pickFiles(files, request).getOrNull()?.firstOrNull()
            val uploads = level?.find(AccountKeys.SkinUploads)?.state
            if (picked != null && status != UploadStatus.Loading && upload != null && uploads != null) {
                status = UploadStatus.Loading
                // The upload reads the file by its path, so a file with no path is
                // copied first, and the copy goes once the upload has ended.
                val local = PickedCopies.scratch(skins.dataDir).onDisk(listOf(picked))
                val path = local.paths.firstOrNull()
                if (path == null) {
                    local.discard()
                    status = UploadStatus.Error(s.text("profileUploadError", s.text("loginErrorGeneric")))
                    return@launch
                }
                val ticket = UUID.randomUUID().toString()
                upload(SkinUpload(providerKey, path.toString(), cape = false, ticket = ticket, asSignedIn = asSignedIn))
                uploadScope.launch {
                    try {
                        status = when (val outcome = uploads.outcomeOf(providerKey, ticket)) {
                            SkinUploadStatus.Done -> {
                                skins.skins.invalidate(playerName)
                                onSkinChanged()
                                UploadStatus.Success(s.text("profileUploadSuccess"))
                            }
                            is SkinUploadStatus.Failed -> UploadStatus.Error(s.text("profileUploadError", uploadFailureText(s, outcome)))
                            SkinUploadStatus.Uploading -> UploadStatus.Loading
                        }
                    } finally {
                        local.discard()
                    }
                }
            }
        }
    }
    val refresh: () -> Unit = {
        skins?.skins?.invalidate(playerName)
        onSkinChanged()
    }
    return SkinUploader(status, pick, refresh)
}

/**
 * A change-skin + refresh control block with the upload status above it, for the
 * account of [providerKey], or the session the launcher is signed in as with [asSignedIn].
 */
@Composable
fun SkinControls(
    providerKey: String,
    playerName: String,
    onSkinChanged: () -> Unit,
    modifier: Modifier = Modifier,
    asSignedIn: Boolean = false,
) {
    val s = strings(ProfilePageModule.ID)
    val uploader = rememberSkinUploader(providerKey, playerName, asSignedIn, onSkinChanged)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SkinUploadStatusLine(uploader.status)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = uploader.pick) { NxText(s.text("profileUploadSkin")) }
            IconButton(onClick = uploader.refresh) {
                Symbol(NxIcon.Refresh, s.text("profileRefresh"), tint = NxInk.quiet)
            }
        }
    }
}

@Composable
fun SkinUploadStatusLine(status: UploadStatus) {
    val s = strings(ProfilePageModule.ID)
    when (status) {
        is UploadStatus.Error -> StatusLine(status.message, NxColor.status(Status.Error))
        UploadStatus.Loading  -> StatusLine(s.text("profileUploadSkinLoading"), NxInk.quiet)
        // Success is silent on purpose -- the changed skin is the feedback.
        is UploadStatus.Success, UploadStatus.None -> Unit
    }
}

@Composable
private fun StatusLine(text: String, color: Color) {
    NxText(
        text = text,
        color = color,
        style = NxType.bodySmall,
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
    )
}

sealed class UploadStatus {
    object None : UploadStatus()
    object Loading : UploadStatus()
    data class Success(val message: String) : UploadStatus()
    data class Error(val message: String) : UploadStatus()
}

/**
 * Why an upload was not taken, in this page's own words. A code this build does not know reads as a refusal,
 * and a reason the provider gave is shown as the provider's own words beside the line rather than as the line.
 */
internal fun uploadFailureText(s: Strings, failed: SkinUploadStatus.Failed): String {
    val line = when (failed.code) {
        SkinUploadStatus.Failed.NO_SESSION -> s.text("uploadFailedNoSession")
        SkinUploadStatus.Failed.UNREADABLE -> s.text("uploadFailedUnreadable")
        SkinUploadStatus.Failed.WRONG_SIZE -> s.text("uploadFailedWrongSize")
        SkinUploadStatus.Failed.WRONG_FORMAT -> s.text("uploadFailedWrongFormat")
        SkinUploadStatus.Failed.HD_NOT_ALLOWED -> s.text("uploadFailedHd")
        else -> s.text("uploadFailedRefused")
    }
    val said = failed.detail?.takeIf { it.isNotBlank() } ?: return line
    return "$line ($said)"
}
