package dev.hivens.update

import dev.hivens.core.update.release.KEY_ALGORITHM
import dev.hivens.core.update.release.Layer
import dev.hivens.core.update.release.LayerBlob
import dev.hivens.core.update.release.LayerFile
import dev.hivens.core.update.release.ReleaseIndex
import dev.hivens.core.update.release.SetStore
import dev.hivens.core.update.release.SignedIndex
import dev.hivens.core.update.release.TrustedKey
import dev.hivens.core.update.release.encode
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The installed launcher hands over to a newer set that checks, waits for it to be up, and falls back from one that is not. */
class SetHandOffTest {

    private val dir: Path = createTempDirectory("hand-off")
    private val store = SetStore(dir.resolve("app"))
    private val keys = KeyPairGenerator.getInstance(KEY_ALGORITHM).apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val trusted = listOf(TrustedKey("test", Base64.getEncoder().encodeToString(keys.public.encoded)))
    private val windows = System.getProperty("os.name").startsWith("Windows")

    @AfterTest
    fun cleanUp() {
        val _ = dir.toFile().deleteRecursively()
    }

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** A set of [version] whose `java` is [java], a shell script standing in for the runtime, made and switched to. */
    private fun installSet(
        version: String,
        java: String = UP,
        signWith: java.security.PrivateKey = keys.private,
        extra: Map<String, String> = emptyMap(),
    ) {
        val src = Files.createDirectories(dir.resolve("src-$version"))
        val files = mapOf("runtime/bin/java" to java, "lib/nexira.jar" to version, "launch.args" to "-Xmx64m\n") + extra
        files.forEach { (path, text) -> Files.createDirectories(src.resolve(path).parent); src.resolve(path).writeText(text) }
        val entries = files.mapValues { (path, text) -> LayerFile(text.length.toLong(), sha(text.toByteArray()), executable = path == "runtime/bin/java") }
        val probe = Layer("app", "app-$version.layer", 0, "0".repeat(64), entries)
        val blob = ByteArrayOutputStream().also { LayerBlob.write(probe, src, it) }.toByteArray()
        val index = ReleaseIndex(version = version, platform = "linux-x64", layers = listOf(probe.copy(size = blob.size.toLong(), sha256 = sha(blob))))
        val bytes = index.encode()
        val set = runBlocking { store.assemble(index, bytes, SignedIndex.sign(bytes, "test", signWith), fetch = { _, _, into -> into.writeBytes(blob) }) }
        store.switchTo(set.name)
    }

    private fun handOff(installed: String = "2.4.8") = SetHandOff(store, installed, trusted, "linux-x64")

    @Test
    fun `a newer set that checks is handed over to`() {
        installSet("2.5.0")
        val decision = assertIs<SetHandOff.Decision.Run>(handOff().decide())
        assertEquals("2.5.0", decision.set.index.version)
    }

    @Test
    fun `an installed launcher at least as new as the set runs itself`() {
        installSet("2.5.0")
        assertEquals(SetHandOff.Decision.RunHere, handOff(installed = "2.5.0").decide())
        assertEquals(SetHandOff.Decision.RunHere, handOff(installed = "2.5.1").decide())
    }

    @Test
    fun `a set whose index no trusted key signed is not run, and the one before it is`() {
        installSet("2.5.0")
        val stranger = KeyPairGenerator.getInstance(KEY_ALGORITHM).apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        installSet("2.5.1", signWith = stranger.private)
        val decision = assertIs<SetHandOff.Decision.Run>(handOff().decide())
        assertEquals("2.5.0", decision.set.index.version)
    }

    @Test
    fun `a set that says it is up is left running`() {
        if (windows) return
        installSet("2.5.0")
        val set = (handOff().decide() as SetHandOff.Decision.Run).set
        assertTrue(handOff().start(set, emptyArray(), wrapper = null, wait = 10))
        assertEquals("2.5.0", store.current()?.index?.version)
    }

    @Test
    fun `a set that fails before it is up is given up for the one before it, and not tried again`() {
        if (windows) return
        installSet("2.5.0")
        installSet("2.5.1", java = CRASH)
        val set = (handOff().decide() as SetHandOff.Decision.Run).set
        assertEquals("2.5.1", set.index.version)

        assertFalse(handOff().start(set, emptyArray(), wrapper = null, wait = 10))

        assertEquals("2.5.0", store.current()?.index?.version, "the pointer went back")
        assertEquals("2.5.0", (handOff().decide() as SetHandOff.Decision.Run).set.index.version)
    }

    /**
     * The FIRST set an installation ever makes has nothing behind it, and no other test here is in that position:
     * every one of them installs a second set over a first, so there is always somewhere to fall back to. The case
     * matters because it is the one everybody updating from a freshly installed launcher is in.
     *
     * What happens is worth pinning down rather than assuming, and it is not a rollback. `switchTo` records a
     * previous set only where one was running, so there is none, and `rollback` answers that it could not. The
     * pointer therefore keeps naming the set that would not start. The person is not stuck: the installed launcher
     * carries on as itself here, and from the next start the set is refused outright on the marker its failed
     * attempt left, so nobody waits out the timeout twice. What they do not get is another attempt at the update,
     * or any sign that there was one.
     */
    @Test
    fun `a first set that fails has nothing to fall back to, and the installed launcher carries on as itself`() {
        if (windows) return
        installSet("2.5.0", java = CRASH)
        val set = (handOff().decide() as SetHandOff.Decision.Run).set

        assertFalse(handOff().start(set, emptyArray(), wrapper = null, wait = 10))

        assertEquals("2.5.0", store.current()?.index?.version, "there was nowhere to go back to, so the pointer stayed")
        assertEquals(SetHandOff.Decision.RunHere, handOff().decide(), "the set is refused from here on and the installed launcher runs")
    }

    /**
     * The reason a set would not start is the one thing the launcher used to throw away. A nightly died with 141
     * before it was up, said why on a stream nobody read, and left a number and nothing else.
     */
    @Test
    fun `what a set said before it failed is kept and reported`() {
        if (windows) return
        installSet("2.5.0")
        installSet("2.5.1", java = COMPLAIN)
        val set = (handOff().decide() as SetHandOff.Decision.Run).set

        assertFalse(handOff().start(set, emptyArray(), wrapper = null, wait = 10))

        val said = Files.readString(set.dir.resolve(SetHandOff.OUTPUT))
        assertTrue("no shared archive here" in said, "what it printed was lost: $said")
        assertTrue("and on standard error too" in said, "its error stream was lost: $said")
    }

    /** Each start describes itself: what the last one said must not be read as what this one did. */
    @Test
    fun `each start truncates what the one before it said`() {
        if (windows) return
        installSet("2.5.0")
        installSet("2.5.1", java = COMPLAIN)
        val set = (handOff().decide() as SetHandOff.Decision.Run).set
        Files.writeString(set.dir.resolve(SetHandOff.OUTPUT), "a line from an older start" + System.lineSeparator())

        assertFalse(handOff().start(set, emptyArray(), wrapper = null, wait = 10))

        val said = Files.readString(set.dir.resolve(SetHandOff.OUTPUT))
        assertFalse("older start" in said, "the last start's output was carried into this one: $said")
    }

    @Test
    fun `a clean exit before it is up is a quit and keeps the set`() {
        if (windows) return
        installSet("2.5.0", java = QUIT)
        val set = (handOff().decide() as SetHandOff.Decision.Run).set
        assertTrue(handOff().start(set, emptyArray(), wrapper = null, wait = 10))
        assertEquals("2.5.0", store.current()?.index?.version)
    }

    @Test
    fun `a set that stays silent past the wait is given up`() {
        if (windows) return
        installSet("2.5.0")
        installSet("2.5.1", java = SILENT)
        val set = (handOff().decide() as SetHandOff.Decision.Run).set
        assertFalse(handOff().start(set, emptyArray(), wrapper = null, wait = 1))
        assertEquals("2.5.0", store.current()?.index?.version)
    }

    @Test
    fun `a set is started on its own runtime with its options and its classpath in the order it names`() {
        if (windows) return
        val seen = dir.resolve("argv")
        installSet(
            "2.5.0",
            java = RECORD.replace("@OUT@", seen.toString()),
            extra = mapOf(
                "lib/b.jar" to "b",
                "classpath" to "lib/nexira.jar\nlib/b.jar\n",
                "launch.args" to "# the heap\n-Xmx64m\n-XX:ErrorFile=\$SETDIR/../hs_err.log\n",
            ),
        )
        val set = (handOff().decide() as SetHandOff.Decision.Run).set
        assertTrue(handOff().start(set, arrayOf("--flag"), wrapper = Path.of("/opt/Nexira.AppImage"), wait = 10))

        val argv = Files.readAllLines(seen)
        val files = set.files.toString()
        assertEquals("-Xmx64m", argv[0])
        assertEquals("-XX:ErrorFile=$files/../hs_err.log", argv[1])
        assertEquals("-Dnexira.wrapper=/opt/Nexira.AppImage", argv[3])
        assertEquals(listOf("-cp", "$files/lib/nexira.jar:$files/lib/b.jar", "dev.hivens.ui.MainKt", "--flag"), argv.drop(4))
    }

    /**
     * The one decision about the AOT cache the JVM cannot make for itself. A line naming both the cache and the file to
     * write it to is refused before the VM starts, and nothing re-creates a cache that is simply absent, so the run that
     * finds none has to ask for it to be written instead of asking to run on it.
     */
    @Test
    fun `the run that finds no AOT cache asks for one to be written, and the next runs on it`() {
        if (windows) return
        val seen = dir.resolve("argv")
        installSet(
            "2.5.0",
            java = RECORD.replace("@OUT@", seen.toString()),
            extra = mapOf("launch.args" to "-XX:AOTCache=\$SETDIR/../app.aot\n"),
        )
        val set = (handOff().decide() as SetHandOff.Decision.Run).set
        val cache = set.files.resolve("..").resolve("app.aot").normalize()

        assertTrue(handOff().start(set, emptyArray(), wrapper = null, wait = 10))
        assertEquals("-XX:AOTCacheOutput=${set.files}/../app.aot", Files.readAllLines(seen).first(), "nothing to run on yet")

        Files.writeString(cache, "a cache the run before it wrote")
        assertTrue(handOff().start(set, emptyArray(), wrapper = null, wait = 10))
        assertEquals("-XX:AOTCache=${set.files}/../app.aot", Files.readAllLines(seen).first(), "there is one now")
    }

    private companion object {
        /** Writes its arguments one per line to @OUT@, then says it is up. */
        const val RECORD = """#!/bin/sh
for a in "${'$'}@"; do echo "${'$'}a"; done > @OUT@
for a in "${'$'}@"; do case "${'$'}a" in -Dnexira.set.health=*) f="${'$'}{a#-Dnexira.set.health=}";; esac; done
echo up > "${'$'}f"
"""

        /** Finds the health file in its arguments and writes it, the way the launcher does once it is up. */
        const val UP = """#!/bin/sh
for a in "${'$'}@"; do case "${'$'}a" in -Dnexira.set.health=*) f="${'$'}{a#-Dnexira.set.health=}";; esac; done
echo up > "${'$'}f"
sleep 1
"""
        const val CRASH = "#!/bin/sh\nexit 1\n"

        /** Says something on each stream and then dies, the way a runtime that will not come up does. */
        const val COMPLAIN = "#!/bin/sh\necho 'no shared archive here'\necho 'and on standard error too' >&2\nexit 141\n"
        const val QUIT = "#!/bin/sh\nexit 0\n"
        const val SILENT = "#!/bin/sh\nsleep 5\n"
    }
}
