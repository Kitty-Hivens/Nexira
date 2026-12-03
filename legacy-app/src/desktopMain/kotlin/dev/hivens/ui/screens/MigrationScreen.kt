package dev.hivens.ui.screens

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.i18n.nexiraStrings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.hivens.launcher.platform.DataDirMigration
import dev.hivens.ui.surface.NxCard
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxProgressBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Path
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

/**
 * Mandatory full-screen migration UI shown on first Nexira launch when
 * a non-empty Aura-era data directory is present. Blocks app boot:
 * normal UI does not render until the copy completes (and the user
 * restarts).
 *
 * State machine:
 *   Ready -> InProgress -> Completed | Failed
 *                 ^                       |
 *                 +-----------------------+ (Retry)
 *
 * Closing the window or killing the process before Completed leaves
 * the legacy `.migrated` marker unwritten, so the next launch shows
 * this screen again. Already-copied files are REPLACE_EXISTING'd on
 * retry.
 *
 * Restart-after-completion: Compose state (the launcher's services, cached
 * settings.json contents, etc.) was instantiated against the empty
 * Nexira data dir before migration ran. Re-reading everything in-place
 * is intrusive; quitting and letting the user re-launch is the simple
 * correct path.
 */
@Composable
fun MigrationScreen(
    source: DataDirMigration.Source,
    target: Path,
    onQuit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var state: UiState by remember { mutableStateOf(UiState.Ready) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NxColor.page),
        contentAlignment = Alignment.Center,
    ) {
        NxCard(modifier = Modifier.widthIn(min = 480.dp, max = 640.dp)) {
            Column(
                modifier = Modifier.padding(36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                when (val st = state) {
                    UiState.Ready -> ReadyContent(
                        source = source,
                        target = target,
                        onStart = {
                            state = UiState.InProgress(bytesDone = 0L, currentFile = null)
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    DataDirMigration.migrate(source, target) { done, current ->
                                        state = UiState.InProgress(
                                            bytesDone = done,
                                            currentFile = source.path.relativize(current).toString(),
                                        )
                                    }
                                }
                                state = result.fold(
                                    onSuccess = { UiState.Completed },
                                    onFailure = { UiState.Failed(it.message ?: it::class.simpleName.orEmpty()) },
                                )
                            }
                        },
                    )
                    is UiState.InProgress -> ProgressContent(source = source, state = st)
                    UiState.Completed -> CompletedContent(onQuit = onQuit)
                    is UiState.Failed -> FailedContent(
                        error = st.error,
                        onRetry = { state = UiState.Ready },
                        onQuit = onQuit,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadyContent(
    source: DataDirMigration.Source,
    target: Path,
    onStart: () -> Unit,
) {
    val s = nexiraStrings()
    NxText(
        text = s.text("migrationWelcome"),
        style = NxType.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = NxInk.main,
    )
    NxText(
        text = s.text("migrationDescription"),
        style = NxType.bodyMedium,
        color = NxInk.quiet,
        textAlign = TextAlign.Center,
    )
    NxSurface(SurfaceKind.Field, Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PathRow(label = s.text("migrationFromHeader"), path = source.path.toString())
            PathRow(label = s.text("migrationToHeader"), path = target.toString())
            Spacer(Modifier.height(4.dp))
            NxText(
                text = s.text("migrationSize", (source.totalBytes / 1_048_576L).toInt(), source.fileCount),
                style = NxType.bodySmall,
                color = NxInk.quiet,
            )
        }
    }
    NxButton(
        label = s.text("migrationStart"),
        onClick = onStart,
        modifier = Modifier.fillMaxWidth(),
        style = NxButtonStyle.Primary,
    )
}

@Composable
private fun ProgressContent(source: DataDirMigration.Source, state: UiState.InProgress) {
    val s = nexiraStrings()
    val totalMb = (source.totalBytes / 1_048_576L).coerceAtLeast(1L).toInt()
    val doneMb = (state.bytesDone / 1_048_576L).toInt()
    val fraction = if (source.totalBytes > 0L) {
        (state.bytesDone.toFloat() / source.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    NxText(
        text = s.text("migrationInProgress"),
        style = NxType.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = NxInk.main,
    )
    if (state.currentFile != null) {
        NxText(
            text = s.text("migrationCurrentFile", state.currentFile),
            style = NxType.bodySmall,
            color = NxInk.quiet,
            fontFamily = NxType.mono,
            textAlign = TextAlign.Center,
        )
    }
    NxProgressBar(fraction, height = 8.dp)
    NxText(
        text = s.text("migrationProgressBytes", doneMb, totalMb),
        style = NxType.bodySmall,
        color = NxInk.quiet,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun CompletedContent(onQuit: () -> Unit) {
    val s = nexiraStrings()
    NxText(
        text = s.text("migrationCompletedTitle"),
        style = NxType.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = NxColor.status(Status.Success),
    )
    NxText(
        text = s.text("migrationCompletedBody"),
        style = NxType.bodyMedium,
        color = NxInk.quiet,
        textAlign = TextAlign.Center,
    )
    NxButton(
        label = s.text("migrationQuit"),
        onClick = onQuit,
        modifier = Modifier.fillMaxWidth(),
        style = NxButtonStyle.Primary,
    )
}

@Composable
private fun FailedContent(error: String, onRetry: () -> Unit, onQuit: () -> Unit) {
    val s = nexiraStrings()
    NxText(
        text = s.text("migrationFailedTitle"),
        style = NxType.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = NxColor.status(Status.Error),
    )
    NxText(
        text = s.text("migrationFailedBody", error),
        style = NxType.bodyMedium,
        color = NxInk.quiet,
        textAlign = TextAlign.Center,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NxButton(
            label = s.text("migrationRetry"),
            onClick = onRetry,
            modifier = Modifier.weight(1f),
            style = NxButtonStyle.Primary,
        )
        NxButton(
            label = s.text("migrationQuit"),
            onClick = onQuit,
            modifier = Modifier.weight(1f),
            style = NxButtonStyle.Secondary,
        )
    }
}

@Composable
private fun PathRow(label: String, path: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        NxText(
            text = "$label:",
            style = NxType.bodySmall,
            fontWeight = FontWeight.Bold,
            color = NxInk.quiet,
            modifier = Modifier.width(64.dp),
        )
        NxText(
            text = path,
            style = NxType.bodySmall,
            color = NxInk.main,
            fontFamily = NxType.mono,
        )
    }
}

private sealed interface UiState {
    object Ready : UiState
    data class InProgress(val bytesDone: Long, val currentFile: String?) : UiState
    object Completed : UiState
    data class Failed(val error: String) : UiState
}
