package dev.hivens.nexira

import android.app.Application
import dev.hivens.nexira.host.PhoneFiles
import dev.hivens.nexira.host.androidHost
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.launcher.di.launcherGraph
import dev.hivens.app.files.api.AppFiles
import dev.hivens.ui.androidUi
import dev.hivens.ui.bootstrap.FirstRunDefaults
import dev.hivens.ui.prepareLook
import kotlin.concurrent.thread

/** Holds what outlives any screen of the launcher. */
class NexiraApp : Application() {

    /**
     * The launcher's services, in the launcher's own process only. Held here and handed
     * to the activity's composition, never kept anywhere global.
     */
    lateinit var graph: LauncherGraph
        private set

    override fun onCreate() {
        super.onCreate()
        PhoneFiles.install(this)
        // Every process of the application starts this class, and the game's has no use
        // for the launcher's graph: it would only pay for the databases it opens.
        if (Application.getProcessName() == packageName) {
            FirstRunDefaults.seed(AppFiles.found.folder)
            graph = launcherGraph { launcher ->
                androidHost(this@NexiraApp)
                androidUi(launcher)
            }
            // What the shell is drawn and worded in is made by the modules on its first read, the
            // language module reading its tables cold for it. Made here, off the main thread, so the
            // first frame finds it made, or waits on it rather than making it there.
            val graph = graph
            thread(name = "nexira-look", isDaemon = true) {
                val _ = runCatching { prepareLook(graph) }
            }
        }
    }
}
