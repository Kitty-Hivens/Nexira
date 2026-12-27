package dev.hivens.launch.runtime

import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.launch.GameCommandBuilder
import dev.hivens.launch.runtime.loader.ResolvedRuntime
import dev.hivens.packs.api.LaunchTarget
import dev.hivens.packs.api.LaunchTargets
import dev.hivens.server.address.ServerAddress
import java.nio.file.Path
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What each age of the game is called with to go to a server or into a world, read from the part of its version file that says so. */
class TargetArgumentsTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun version(mainClass: String, more: String): MojangVersion = json.decodeFromString(
        MojangVersion.serializer(),
        """{"assetIndex":{"id":"a","sha1":"x","url":"u"},"downloads":{"client":{"sha1":"c","size":9,"url":"u"}},"mainClass":"$mainClass",$more}""",
    )

    private val main = "net.minecraft.client.main.Main"

    /** The conditional arguments of the game as 1.13 to 1.19.4 have them, then the ones 1.20 brought and 26.4.1 still has. */
    private val plain = $$"""
        "--username", "${auth_player_name}", "--gameDir", "${game_directory}",
        {"rules": [{"action": "allow", "features": {"is_demo_user": true}}], "value": "--demo"},
        {"rules": [{"action": "allow", "features": {"has_custom_resolution": true}}], "value": ["--width", "${resolution_width}", "--height", "${resolution_height}"]}
    """
    private val quickPlay = $$"""
        {"rules": [{"action": "allow", "features": {"has_quick_plays_support": true}}], "value": ["--quickPlayPath", "${quickPlayPath}"]},
        {"rules": [{"action": "allow", "features": {"is_quick_play_singleplayer": true}}], "value": ["--quickPlaySingleplayer", "${quickPlaySingleplayer}"]},
        {"rules": [{"action": "allow", "features": {"is_quick_play_multiplayer": true}}], "value": ["--quickPlayMultiplayer", "${quickPlayMultiplayer}"]},
        {"rules": [{"action": "allow", "features": {"is_quick_play_realms": true}}], "value": ["--quickPlayRealms", "${quickPlayRealms}"]}
    """
    private val flat = version(main, $$""""minecraftArguments":"--username ${auth_player_name} --gameDir ${game_directory}"""")
    private val featured = version(main, """"arguments":{"game":[$plain]}""")
    private val quick = version(main, """"arguments":{"game":[$plain,$quickPlay]}""")

    private val versions = mapOf("1.7.10" to flat, "1.12.2" to flat, "1.16.5" to featured, "1.20.1" to quick, "1.21.1" to quick, "26.4.1" to quick)
    private val old = setOf("1.7.10", "1.12.2", "1.16.5")

    /** A domain that keeps a record of a server elsewhere, and every other with none. */
    private fun recorded(address: ServerAddress): ServerAddress = if (address.host == "play.example.org" && address.port == null) ServerAddress("node.example.org", 25571) else address

    private fun MojangVersion.server(address: String): List<String> = TargetArguments.of(this).to(LaunchTarget.Server(address), ::recorded)

    @Test
    fun `a version is started into what its file names, and an older one into a server alone`() {
        for ((id, version) in versions) assertEquals(LaunchTargets(server = true, world = id !in old), TargetArguments.of(version).targets, id)
        val launchwrapper = version("net.minecraft.launchwrapper.Launch", $$""""minecraftArguments":"${auth_player_name} ${auth_session}"""")
        assertEquals(LaunchTargets(), TargetArguments.of(launchwrapper).targets, "1.5.2 has a main class of its own that takes neither")
        assertEquals(emptyList(), launchwrapper.server("play.example.org"))
    }

    @Test
    fun `a world is told by its folder, and to a version with no argument for one not at all`() {
        for ((id, version) in versions) {
            val expected = if (id in old) emptyList() else listOf("--quickPlaySingleplayer", "New World (1)")
            assertEquals(expected, TargetArguments.of(version).to(LaunchTarget.World("New World (1)")), id)
        }
    }

    /** The newer game looks its list up by the text it is given, and puts a hidden second entry in where it finds none. */
    @Test
    fun `a newer game is told the address as the list has it, and an older one where its server stands`() {
        for (address in listOf("play.example.org", "play.example.org:25565", "Play.Example.net:25570", "[::1]:25570", "fe80::1", "пример.рф")) {
            assertEquals(listOf("--quickPlayMultiplayer", address), quick.server(address))
        }
        fun older(address: String) = flat.server(address).also { assertEquals(it, featured.server(address)) }
        assertEquals(listOf("--server", "node.example.org", "--port", "25571"), older("play.example.org"))
        assertEquals(listOf("--server", "node.example.org", "--port", "25571"), older("play.example.org:25565"), "the game's own port typed out is no port of its own")
        assertEquals(listOf("--server", "play.example.org", "--port", "25570"), older("play.example.org:25570"))
        assertEquals(listOf("--server", "10.0.0.7", "--port", "25565"), older("10.0.0.7"))
        assertEquals(listOf("--server", "[::1]", "--port", "25570"), older("[::1]:25570"))
        assertEquals(listOf("--server", "[fe80::1]", "--port", "25565"), older("fe80::1"))
        assertEquals(listOf("--server", "xn--e1afmkfd.xn--p1ai", "--port", "25565"), older("пример.рф"))
    }

    @Test
    fun `an address that is none is told to no version`() {
        for (version in listOf(flat, quick)) for (address in listOf("", "host:port", "[::1")) assertEquals(emptyList(), version.server(address), address)
    }

    // -- the command, with every loader that brings a main class and arguments of its own --

    private class Shape(val versions: List<String>, val mainClass: String, val gameArgs: List<String> = emptyList(), val jvmArgs: List<String> = emptyList())

    private fun tweak(of: String) = listOf("--tweakClass", of)
    private val modulePath = listOf("-p", $$"${library_directory}/cpw/mods/bootstraplauncher/2.0.2/bootstraplauncher-2.0.2.jar", $$"-DlibraryDirectory=${library_directory}")

    private val loaders = mapOf(
        "vanilla" to Shape(versions.keys.toList(), main),
        "forge of 1.7.10" to Shape(listOf("1.7.10"), "net.minecraft.launchwrapper.Launch", tweak("cpw.mods.fml.common.launcher.FMLTweaker")),
        "forge of 1.12.2" to Shape(listOf("1.12.2"), "net.minecraft.launchwrapper.Launch", tweak("net.minecraftforge.fml.common.launcher.FMLTweaker")),
        "liteloader" to Shape(listOf("1.7.10", "1.12.2"), "net.minecraft.launchwrapper.Launch", tweak("com.mumfrey.liteloader.launch.LiteLoaderTweaker")),
        "cleanroom" to Shape(listOf("1.12.2"), "top.outlands.foundation.boot.Foundation", tweak("net.minecraftforge.fml.common.launcher.FMLTweaker")),
        "lwjgl3ify" to Shape(listOf("1.7.10"), "com.gtnewhorizons.retrofuturabootstrap.MainStartOnFirstThread", tweak("cpw.mods.fml.common.launcher.FMLTweaker")),
        "fabric" to Shape(versions.keys.toList(), "net.fabricmc.loader.impl.launch.knot.KnotClient"),
        "quilt" to Shape(listOf("1.16.5", "1.20.1", "1.21.1"), "org.quiltmc.loader.impl.launch.knot.KnotClient"),
        "forge of 1.16.5" to Shape(listOf("1.16.5"), "cpw.mods.modlauncher.Launcher", listOf("--launchTarget", "fmlclient", "--fml.forgeVersion", "36.2.42"), listOf($$"-DlibraryDirectory=${library_directory}")),
        "forge of 1.20.1" to Shape(listOf("1.20.1"), "cpw.mods.bootstraplauncher.BootstrapLauncher", listOf("--launchTarget", "forgeclient", "--fml.forgeVersion", "47.4.0"), modulePath),
        "neoforge" to Shape(listOf("1.21.1", "26.4.1"), "cpw.mods.bootstraplauncher.BootstrapLauncher", listOf("--fml.neoForgeVersion", "21.1.186", "--launchTarget", "forgeclient"), modulePath),
    )

    @Test
    fun `the place stands behind the arguments of the loader, whole and once, and nothing stands there without one`() {
        for ((loader, shape) in loaders) for (id in shape.versions) {
            fun gameArgs(targetArgs: List<String>): List<String> = GameCommandBuilder().buildPackLaunch(
                memoryMB = 2048,
                gameDir = Path.of("/tmp/instances/pack"),
                sharedAssetsDir = Path.of("/tmp/assets"),
                sharedLibrariesDir = Path.of("/tmp/libraries"),
                nativesDirName = "bin/natives-$id",
                versionLabel = id,
                javaMajor = 21,
                runtime = ResolvedRuntime(emptyList(), Path.of("/tmp/client.jar"), shape.mainClass, "1", jvmArgs = shape.jvmArgs, gameArgs = shape.gameArgs),
                session = SessionData(playerName = "Steve"),
                jvmArgsOverride = null,
                targetArgs = targetArgs,
            ).also { assertEquals(shape.mainClass, it.mainClass) }.gameArgs

            val menu = gameArgs(emptyList())
            assertEquals(shape.gameArgs, menu.takeLast(shape.gameArgs.size), "$loader $id")
            for (target in listOf(LaunchTarget.Server("10.0.0.7:25570"), LaunchTarget.World("New World"))) {
                val into = TargetArguments.of(versions.getValue(id)).to(target)
                assertEquals(menu + into, gameArgs(into), "$loader $id $target")
                assertTrue(into.isNotEmpty() || (id in old && target is LaunchTarget.World), "$loader $id $target")
            }
        }
    }
}
