package dev.hivens.loader.lwjgl3ify

import dev.hivens.http.HttpClientProvider
import dev.hivens.launch.api.loader.InstallerRunner
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.launch.runtime.loader.ChannelLoaderFetch
import dev.hivens.launch.runtime.loader.KeptLoaderSources
import dev.hivens.launch.runtime.loader.LaunchLoaderSetup
import dev.hivens.test.testTransferEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.serialization.json.Json
import java.nio.file.Path

/**
 * What the launcher opens this loader with, as a test stands it up: its upstream served by [engine], what it keeps
 * under [root], which is nowhere unless the test gives it a folder, and no installer unless the test runs one.
 *
 * The launcher's own setup rather than a stand-in, since what a loader is handed is what it has to work against.
 */
internal fun testSetup(
    engine: HttpClientEngine,
    json: Json = Json { ignoreUnknownKeys = true },
    root: Path? = null,
    keptAs: String = "lwjgl3ify",
    installer: InstallerRunner? = null,
): LoaderSetup {
    val provider = HttpClientProvider { HttpClient(engine) }
    return LaunchLoaderSetup(
        fetch = ChannelLoaderFetch(provider, testTransferEngine(provider)),
        keep = KeptLoaderSources(root, keptAs),
        json = json,
        installer = installer,
    )
}
