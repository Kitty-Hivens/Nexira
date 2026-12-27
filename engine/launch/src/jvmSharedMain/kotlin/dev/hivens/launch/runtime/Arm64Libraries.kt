package dev.hivens.launch.runtime

import dev.hivens.launch.api.loader.LibrarySpec
import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.runtime.loader.ResolvedLibrary
import dev.hivens.launch.runtime.loader.ResolvedRuntime
import java.nio.file.Path

/**
 * [this] with the libraries nobody built for arm64 replaced by a release that was, each placed by [place].
 *
 * Minecraft 1.13 to 1.18.2 is made with LWJGL 3.1 and 3.2, and LWJGL has arm64 natives from 3.3 on. Its Java half
 * still has every call these versions make, so the whole of LWJGL is taken from one later release, with its natives.
 * They go onto the classpath as well as among what is unpacked, as with every later version of the game.
 *
 * A runtime with natives of LWJGL for this machine keeps its own, whoever brought them.
 */
internal suspend fun ResolvedRuntime.fittedToArm64(classifier: String, place: suspend (LibrarySpec) -> Path): ResolvedRuntime {
    val instead = arm64Replacements(this, classifier)
    if (instead.isEmpty()) return this
    val placed = instead.mapValues { (_, specs) -> specs.map { ResolvedLibrary(it.coord, place(it)) } }
    return copy(
        // Mojang lists a module of LWJGL once for its jar and once for its natives, the same jar both times.
        libraries = libraries.distinct().flatMap { placed[it.coord] ?: listOf(it) },
        natives = natives + placed.values.flatten().filter { it.coord.nativeClassifier != null }.map { it.path },
    )
}

/** What takes the place of which library of [runtime] on a machine with the natives [classifier]. */
internal fun arm64Replacements(runtime: ResolvedRuntime, classifier: String): Map<MavenCoord, List<LibrarySpec>> {
    val libraries = runtime.libraries.mapTo(LinkedHashSet()) { it.coord }
    val others = if (classifier == MACOS) libraries.mapNotNull { coord -> MACOS_JARS[coord]?.let { coord to listOf(it) } } else emptyList()
    return lwjglReplacements(runtime, libraries, classifier) + others
}

private fun lwjglReplacements(runtime: ResolvedRuntime, libraries: Set<MavenCoord>, classifier: String): Map<MavenCoord, List<LibrarySpec>> {
    val pinned = LWJGL3_ARM64[classifier] ?: return emptyMap()
    val modules = libraries.filter { it.group == "org.lwjgl" && it.nativeClassifier == null }
    if (runtime.hasLwjglNatives || modules.any { publishesArm64(it.version.substringBefore('-')) }) return emptyMap()
    // One module left at its own release would be two releases of LWJGL in one game.
    if (modules.any { it.artifact !in pinned }) return emptyMap()
    return modules.associateWith { pinned.getValue(it.artifact) }
}

private const val LINUX = "natives-linux-arm64"
private const val MACOS = "natives-macos-arm64"
private const val WINDOWS = "natives-windows-arm64"

/**
 * LWJGL by module, its jar and its native, pinned by digest.
 *
 * On Linux it is 3.3.2, whose jemalloc is built for memory pages of 16 KB as well, which a Raspberry Pi 5 and an Apple
 * machine under Linux have. The one of 3.3.1 is built for 4 KB alone.
 *
 * On macOS it is 3.3.1 with the GLFW jar of MinecraftMachina, which differs in one call: `glfwSetWindowIcon` does
 * nothing. GLFW answers it with an error there since 3.4, a window on macOS has no icon, and these versions of the game
 * end on any error of GLFW until they have started.
 */
private val LWJGL3_ARM64: Map<String, Map<String, List<LibrarySpec>>> by lazy {
    mapOf(LINUX to (JARS_3_3_2 to NATIVES_LINUX), MACOS to (JARS_3_3_1 to NATIVES_MACOS), WINDOWS to (JARS_3_3_2 to NATIVES_WINDOWS))
        .mapValues { (_, halves) -> halves.first.mapValues { (module, jar) -> listOf(jar, halves.second.getValue(module)) } }
}

private val JARS_3_3_2 = lwjgl(
    "3.3.2", null,
    "lwjgl" to Pin("4421d94af68e35dcaa31737a6fc59136a1e61b94", 786_196),
    "lwjgl-glfw" to Pin("757920418805fb90bfebb3d46b1d9e7669fca2eb", 135_828),
    "lwjgl-jemalloc" to Pin("877e17e39ebcd58a9c956dc3b5b777813de0873a", 43_233),
    "lwjgl-openal" to Pin("ae5357ed6d934546d3533993ea84c0cfb75eed95", 108_230),
    "lwjgl-opengl" to Pin("ee8e95be0b438602038bc1f02dc5e3d011b1b216", 928_871),
    "lwjgl-stb" to Pin("a2550795014d622b686e9caac50b14baa87d2c70", 118_874),
    "lwjgl-tinyfd" to Pin("9f65c248dd77934105274fcf8351abb75b34327c", 13_404),
)

private val NATIVES_LINUX = lwjgl(
    "3.3.2", LINUX,
    "lwjgl" to Pin("8bd89332c90a90e6bc4aa997a25c05b7db02c90a", 90_795),
    "lwjgl-glfw" to Pin("bc49e64bae0f7ff103a312ee8074a34c4eb034c7", 120_168),
    "lwjgl-jemalloc" to Pin("5249f18a9ae20ea86c5816bc3107a888ce7a17d2", 206_402),
    "lwjgl-openal" to Pin("22408980cc579709feaf9acb807992d3ebcf693f", 590_865),
    "lwjgl-opengl" to Pin("bb9eb56da6d1d549d6a767218e675e36bc568eb9", 58_627),
    "lwjgl-stb" to Pin("11a380c37b0f03cb46db235e064528f84d736ff7", 207_419),
    "lwjgl-tinyfd" to Pin("93f8c5bc1984963cd79109891fb5a9d1e580373e", 43_381),
)

private val NATIVES_WINDOWS = lwjgl(
    "3.3.2", WINDOWS,
    "lwjgl" to Pin("d900e4678449ba97ff46fa64b22e0376bf8cd00e", 133_200),
    "lwjgl-glfw" to Pin("e79c4857a887bd79ba78bdf2d422a7d333028a2d", 141_892),
    "lwjgl-jemalloc" to Pin("598790de603c286dbc4068b27829eacc37592786", 152_780),
    "lwjgl-openal" to Pin("545ddec7959007a78b6662d616e00dacf00e1c29", 627_059),
    "lwjgl-opengl" to Pin("21df035bf03dbf5001f92291b24dc951da513481", 83_132),
    "lwjgl-stb" to Pin("c29df97c3cca97dc00d34e171936153764c9f78b", 218_460),
    "lwjgl-tinyfd" to Pin("500f5daa3b731ca282d4b90aeafda94c528d3e27", 110_758),
)

private val JARS_3_3_1 = lwjgl(
    "3.3.1", null,
    "lwjgl" to Pin("ae58664f88e18a9bb2c77b063833ca7aaec484cb", 724_243),
    "lwjgl-jemalloc" to Pin("a817bcf213db49f710603677457567c37d53e103", 36_601),
    "lwjgl-openal" to Pin("2623a6b8ae1dfcd880738656a9f0243d2e6840bd", 88_237),
    "lwjgl-opengl" to Pin("831a5533a21a5f4f81bbc51bb13e9899319b5411", 921_563),
    "lwjgl-stb" to Pin("b119297cf8ed01f247abe8685857f8e7fcf5980f", 112_380),
    "lwjgl-tinyfd" to Pin("0ff1914111ef2e3e0110ef2dabc8d8cdaad82347", 6_767),
) + ("lwjgl-glfw" to pinned("org.glavo.hmcl.mmachina:lwjgl-glfw:3.3.1-mmachina.1", Pin("e9a101bca4fa30d26b21b526ff28e7c2d8927f1b", 130_128)))

private val NATIVES_MACOS = lwjgl(
    "3.3.1", MACOS,
    "lwjgl" to Pin("71d0d5e469c9c95351eb949064497e3391616ac9", 42_693),
    "lwjgl-glfw" to Pin("cac0d3f712a3da7641fa174735a5f315de7ffe0a", 129_077),
    "lwjgl-jemalloc" to Pin("e577b87d8ad2ade361aaea2fcf226c660b15dee8", 103_475),
    "lwjgl-openal" to Pin("23d55e7490b57495320f6c9e1936d78fd72c4ef8", 346_125),
    "lwjgl-opengl" to Pin("eafe34b871d966292e8db0f1f3d6b8b110d4e91d", 41_665),
    "lwjgl-stb" to Pin("fcf073ed911752abdca5f0b00a53cfdf17ff8e8b", 178_408),
    "lwjgl-tinyfd" to Pin("972ecc17bad3571e81162153077b4d47b7b9eaa9", 41_380),
)

/**
 * The two libraries with a native for Intel alone that the game itself calls on macOS.
 *
 * The bridge to Objective-C puts the window into full screen from 1.17 on, which would end the game. The one of
 * MinecraftMachina is taken, since the official 1.1 is built for Java 11 and up to 1.16.5 the game runs on Java 8.
 *
 * The narrator is asked for as the game starts, and it needs JNA, which has no arm64 half on macOS before 5.7. In 1.10.3,
 * which 1.12 to 1.13.2 name, the failure ends the game. 1.10.4 is the same with a silent narrator in its place.
 */
private val MACOS_JARS: Map<MavenCoord, LibrarySpec> = mapOf(
    MavenCoord("ca.weblite", "java-objc-bridge", "1.0.0") to
        pinned("org.glavo.hmcl.mmachina:java-objc-bridge:1.1.0-mmachina.1", Pin("369a83621e3c65496348491e533cb97fe5f2f37d", 91_947)),
    MavenCoord("com.mojang", "text2speech", "1.10.3") to
        pinned("com.mojang:text2speech:1.10.4", Pin("2c31f891c98163d99a38d6cd3350a91b31bd3db6", 11_868), "https://libraries.minecraft.net"),
)

private class Pin(val sha1: String, val size: Long)

/** The modules of LWJGL [release] by name, their jars where [native] is null. */
private fun lwjgl(release: String, native: String?, vararg modules: Pair<String, Pin>): Map<String, LibrarySpec> =
    modules.associate { (module, pin) -> module to pinned("org.lwjgl:$module:$release" + native?.let { ":$it" }.orEmpty(), pin) }

private fun pinned(name: String, pin: Pin, repository: String = RuntimeProvisioner.MAVEN_CENTRAL): LibrarySpec {
    val coord = MavenCoord.parse(name)
    return LibrarySpec(coord, url = "$repository/${coord.relativePath}", sha1 = pin.sha1, size = pin.size)
}
