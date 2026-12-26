package dev.hivens.nexira

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.hivens.scope.LevelScope
import dev.hivens.system.api.ScreenFacts
import dev.hivens.ui.AndroidShell
import dev.hivens.ui.diag.Screens
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.init

/** The launcher's one screen: the shared shell, drawn edge to edge. */
class NexiraActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Before the content, so the shell's own back handlers are all asked first.
        holdBackAtRoot(onBackPressedDispatcher)
        // The system file picker is opened through the activity.
        FileKit.init(this)
        val graph = (application as NexiraApp).graph
        // The app level holds snapshot state, and a composition cannot read state made after it took its snapshot.
        // The look's thread makes the level as the process starts, and the first composition used to take its snapshot
        // while that was still under way. Had here, waiting for that thread where it is making it, the level is there
        // before anything composes. The shell reads it first thing anyway, so the frame waits no longer.
        val _ = graph.get<LevelScope>()
        val metrics = resources.displayMetrics
        // As it is held upright, whichever way it is held now: a wallpaper is made for this height once, and the phone turns.
        val (narrow, tall) = listOf(metrics.widthPixels, metrics.heightPixels).sorted()
        Screens.publish(listOf(ScreenFacts(narrow, tall, metrics.density, display.refreshRate)))
        setContent { AndroidShell(graph) }
    }
}
