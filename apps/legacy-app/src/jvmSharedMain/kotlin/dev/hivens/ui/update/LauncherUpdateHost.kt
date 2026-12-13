package dev.hivens.ui.update

import dev.hivens.app.information.api.AppInformation
import dev.hivens.http.HttpClientProvider
import dev.hivens.core.data.ReleaseChannel
import dev.hivens.transfer.TransferEngine
import dev.hivens.core.update.release.ReleaseKeys
import dev.hivens.core.update.release.SetStore
import dev.hivens.update.module.NetworkWatch
import dev.hivens.update.module.ResolvingNetworkWatch
import dev.hivens.update.module.UpdateHost
import java.nio.file.Path

/**
 * What the launcher hands its own update: the sets under `<dataDir>/app`, the direct channel's downloader and client,
 * and [restart]. No update is taken by a build made from source, which runs from no release, by a launcher that trusts
 * no release key, or where the platform says why not ([platformReason]).
 */
class LauncherUpdateHost(
    dataDir: Path,
    override val transfers: TransferEngine,
    override val http: HttpClientProvider,
    override val platform: String,
    platformReason: String? = null,
    private val restartWith: () -> Unit = {},
    override val running: String = AppInformation.found.version.removePrefix("v"),
    override val network: NetworkWatch = ResolvingNetworkWatch(),
) : UpdateHost {
    override val store: SetStore = SetStore(dataDir.resolve(SETS_DIR))

    override val withoutUpdates: String? = when {
        ReleaseChannel.classify(running).isSourceBuild || running.substringBefore('-') == "0.0.0" -> "this launcher was built from source"
        ReleaseKeys.trusted.isEmpty() -> "this launcher trusts no release key"
        else -> platformReason
    }

    override fun restart() = restartWith()

    companion object {
        /** Where under the data directory the sets of the launcher are kept. */
        const val SETS_DIR = "app"
    }
}
