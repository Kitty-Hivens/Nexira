package dev.hivens.launch.runtime.loader

import dev.hivens.http.HttpClientProvider
import dev.hivens.launch.api.loader.InstallerRunner
import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.test.testTransferEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.Path

/**
 * What a loader is opened with in a test: its upstream served by [engine], what it keeps under [root], which is
 * nowhere unless the test gives it a folder, and no installer unless the test runs one.
 */
internal fun testSetup(
    engine: HttpClientEngine,
    json: Json = Json { ignoreUnknownKeys = true },
    root: Path? = null,
    keptAs: String = "test-loader",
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

/** For tests that never reach the installer: running it would be a mistake in the test. */
internal object NoInstallerRunner : InstallerRunner {
    override suspend fun installClient(javaMajor: Int?, mcVersion: String, installer: Path, dotMinecraft: Path, loaderId: String) {
        error("this test must not run an installer")
    }
}

/** Records the Java each install asked for, then stops before anything runs. */
internal class RecordingRunner : InstallerRunner {
    val asked = ArrayList<Int?>()

    override suspend fun installClient(javaMajor: Int?, mcVersion: String, installer: Path, dotMinecraft: Path, loaderId: String) {
        asked.add(javaMajor)
        throw IOException("stop before running anything")
    }
}

/** A registry answering with [resolver] for whatever loader and Minecraft version is asked, and no choices. */
internal fun registryOf(resolver: LoaderResolver): LoaderRegistry = LoaderRegistry(
    object : LoadersBrought {
        override fun resolver(loader: String, mcVersion: String): LoaderResolver = resolver

        override fun choices(mcVersion: String): List<LoaderChoice> = emptyList()
    },
)
