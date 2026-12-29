package dev.hivens.launch.runtime

import dev.hivens.http.HttpClientProvider
import dev.hivens.launch.api.loader.LoaderProfile
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.launch.runtime.loader.ResolvedRuntime
import dev.hivens.launch.runtime.loader.registryOf
import dev.hivens.test.testTransferEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a game is started through and called with, out of the file Mojang has for its version. */
class VersionFileStartTest {

    private val tmp: Path = Files.createTempDirectory("nexira-version-test")

    @AfterTest
    fun cleanup() {
        val _ = tmp.toFile().deleteRecursively()
    }

    private fun versionFile(more: String): String =
        """{"assetIndex":{"id":"i","sha1":"${sha1(INDEX)}","url":"$INDEX_URL"},"downloads":{"client":{"sha1":"${sha1("C")}","size":1,"url":"$CLIENT_URL"}}$more}"""

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private suspend fun runtimeOf(more: String, loader: LoaderResolver? = null): ResolvedRuntime {
        val provider = HttpClientProvider {
            HttpClient(MockEngine { req ->
                when (req.url.toString()) {
                    MANIFEST_URL -> respond("""{"versions":[{"id":"x","url":"$VERSION_URL"}]}""", HttpStatusCode.OK)
                    VERSION_URL -> respond(versionFile(more), HttpStatusCode.OK)
                    INDEX_URL -> respond(INDEX, HttpStatusCode.OK)
                    CLIENT_URL -> respond("C", HttpStatusCode.OK)
                    else -> respond("missing", HttpStatusCode.NotFound)
                }
            })
        }
        return RuntimeProvisioner(
            librariesDir = Files.createTempDirectory(tmp, "libraries"),
            assetsDir = tmp.resolve("assets"),
            clientProvider = provider,
            transfers = testTransferEngine(provider),
            json = Json { ignoreUnknownKeys = true },
            loaderRegistry = loader?.let(::registryOf) ?: LoaderRegistry(),
            osName = "Linux",
            osArch = "amd64",
            versionManifestUrl = MANIFEST_URL,
        ).ensureRuntime("x", if (loader == null) null else "any", "")
    }

    /** 1.5.2 and older were started through a class they do not have, and ended at once. */
    @Test
    fun `the game is started through the class its version file names`() = runTest {
        assertEquals("net.minecraft.launchwrapper.Launch", runtimeOf(""","mainClass":"net.minecraft.launchwrapper.Launch","minecraftArguments":"$BEFORE_1_6"""").mainClass)
        assertEquals("com.mojang.rubydung.RubyDung", runtimeOf(""","mainClass":"com.mojang.rubydung.RubyDung"""").mainClass)
        assertEquals("net.minecraft.client.main.Main", runtimeOf(""","mainClass":"net.minecraft.client.main.Main"""").mainClass)
    }

    @Test
    fun `it is called as its file says where it takes its session in one piece, and the way of every later version otherwise`() = runTest {
        suspend fun template(arguments: String) = runtimeOf(""","mainClass":"m","minecraftArguments":"$arguments"""").gameTemplate.joinToString(" ")

        for (own in listOf(BEFORE_1_6, OF_1_6, OF_A_SNAPSHOT)) assertEquals(own, template(own))
        for (named in listOf(OF_1_7_2, OF_1_12_2)) assertEquals("", template(named))
        assertEquals(emptyList(), runtimeOf($$""","mainClass":"m","arguments":{"game":["--username","${auth_player_name}"],"jvm":[]}""").gameTemplate)
    }

    /** A loader of these versions wraps the game's own arguments, and says nothing of them but what it adds. */
    @Test
    fun `under a loader the class is the loader's and the call still the game's`() = runTest {
        val tweaker = object : LoaderResolver {
            override suspend fun resolve(mcVersion: String, loaderVersion: String) =
                LoaderProfile(version = "1", libraries = emptyList(), mainClass = "the.Loader", gameArgs = listOf("--tweakClass", "the.Tweaker"))
        }
        val runtime = runtimeOf(""","mainClass":"net.minecraft.client.Minecraft","minecraftArguments":"$BEFORE_1_6"""", tweaker)

        assertEquals("the.Loader", runtime.mainClass)
        assertEquals(BEFORE_1_6.split(' '), runtime.gameTemplate)
        assertEquals(listOf("--tweakClass", "the.Tweaker"), runtime.gameArgs)
    }

    private companion object {
        const val MANIFEST_URL = "https://test.invalid/manifest.json"
        const val VERSION_URL = "https://test.invalid/x.json"
        const val INDEX_URL = "https://test.invalid/index.json"
        const val CLIENT_URL = "https://test.invalid/client.jar"
        const val INDEX = """{"objects":{}}"""

        const val BEFORE_1_6 = $$"${auth_player_name} ${auth_session} --gameDir ${game_directory} --assetsDir ${game_assets}"
        const val OF_1_6 = $$"--username ${auth_player_name} --session ${auth_session} --version ${version_name} --gameDir ${game_directory} --assetsDir ${game_assets}"

        /** 13w16a, before the game had the names it kept. */
        const val OF_A_SNAPSHOT = $$"--username ${auth_player_name} --session ${auth_session} --workDir ${game_directory}"
        const val OF_1_7_2 = $$"--username ${auth_player_name} --version ${version_name} --gameDir ${game_directory} --assetsDir ${game_assets} --uuid ${auth_uuid} --accessToken ${auth_access_token}"
        const val OF_1_12_2 = $$"--username ${auth_player_name} --version ${version_name} --gameDir ${game_directory} --assetsDir ${assets_root} --assetIndex ${assets_index_name} --uuid ${auth_uuid} --accessToken ${auth_access_token} --userType ${user_type} --versionType ${version_type}"
    }
}
