package dev.hivens.nexira

import android.content.Context
import android.util.Log
import hivens.auth.AccountStore
import hivens.auth.AuthProviderRegistry
import hivens.core.api.interfaces.IJavaManager
import hivens.core.api.interfaces.ILauncherService
import hivens.core.api.interfaces.IPackRepository
import hivens.core.api.interfaces.ISettingsService
import hivens.core.update.PackUpdater
import hivens.launcher.PackInstallService
import hivens.launcher.launch.LauncherController
import hivens.launcher.launch.GameHost
import hivens.launcher.platform.PlatformPaths
import kotlinx.coroutines.runBlocking

/**
 * Asks the running graph for the things the application is entered through, then
 * reads and writes something real through it. The same check as the desktop's graph
 * test, on the device and with the Android host module.
 */
object GraphProbe {

    private const val TAG = "NexiraProbe"

    fun run(context: Context) = runBlocking {
        val graph = (context.applicationContext as NexiraApp).graph
        fun <T : Any> probe(name: String, get: () -> T) {
            val outcome = runCatching { get() }
            Log.i(TAG, "graph $name: " + outcome.fold({ "ok" }, { "FAILED ${it.javaClass.simpleName}: ${it.message?.take(160)}" }))
        }
        probe("paths") { graph.get<PlatformPaths>().also { Log.i(TAG, "graph dataDir=${it.dataDir}") } }
        probe("settings") { graph.get<ISettingsService>().also { it.getSettings() } }
        probe("launcher service") { graph.get<ILauncherService>() }
        probe("launcher controller") { graph.get<LauncherController>() }
        probe("pack updater") { graph.get<PackUpdater>() }
        probe("pack install service") { graph.get<PackInstallService>() }
        probe("auth providers") { graph.get<AuthProviderRegistry>() }
        probe("account store") { graph.get<AccountStore>().also { Log.i(TAG, "graph accounts=${it.listAccounts().size}") } }
        probe("game host") { graph.get<GameHost>() }
        probe("java manager") { graph.get<IJavaManager>() }
        probe("library") { graph.get<hivens.launcher.PackImportService>() }
        val repo = graph.get<IPackRepository>()
        Log.i(TAG, "graph pack registry lists ${repo.list().size} instance(s)")
        Log.i(TAG, "graph java manager bound: ${graph.find<IJavaManager>() != null} (the shipped runtime)")
    }
}
