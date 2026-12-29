package dev.hivens.update.sets
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.spec.ECGenParameterSpec
import java.time.Duration
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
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
        val files = mapOf("runtime/bin/java" to java, "lib/nexira.jar" to version, "launch.args" to "-Xmx64m\n") + extra
        val entries = files.mapValues { (path, text) -> LayerFile(text.length.toLong(), sha(text.toByteArray()), executable = path == "runtime/bin/java") }
        val blob = files.keys.sorted().joinToString("") { files.getValue(it) }.toByteArray()
        val index = ReleaseIndex(version = version, platform = "linux-x64", layers = listOf(Layer("app", "app-$version.layer", blob.size.toLong(), sha(blob), entries)))
        val bytes = index.encode()
        val set = runBlocking { store.assemble(index, bytes, SignedIndex.sign(bytes, "test", signWith), fetch = { _, into -> into.writeBytes(blob) }) }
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
        assertEquals(GivenUp.Cause.Refused, store.givenUp("2.5.1")?.cause)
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
        assertEquals(GivenUp(GivenUp.Cause.Exited, "1"), store.givenUp("2.5.1"), "the launcher that runs instead can tell why")
        assertNull(store.givenUp("2.5.0"))
    }

    @Test
    fun `an installed launcher that keeps no cause still leaves a set that reads as given up`() {
        installSet("2.5.0")
        val dir = store.current()!!.dir
        assertNull(store.givenUp("2.5.0"), "a set just made was not tried yet")

        Files.writeString(dir.resolve(STARTING), "1")
        assertNull(store.givenUp("2.5.0"), "one start with no answer is tried again")

        for (mark in listOf(MAX_TRIES.toString(), "2026-12-13T10:15:30Z")) {
            Files.writeString(dir.resolve(STARTING), mark)
            assertEquals(GivenUp(GivenUp.Cause.Unknown), store.givenUp("2.5.0"), mark)
        }

        Files.writeString(dir.resolve(HEALTHY), "up")
        assertNull(store.givenUp("2.5.0"), "a set that came up runs")
    }

    @Test
    fun `a cause a newer installed launcher keeps reads as unknown`() {
        installSet("2.5.0")
        Files.writeString(store.current()!!.dir.resolve(".given-up"), "Melted\n99")

        assertEquals(GivenUp.Cause.Unknown, store.givenUp("2.5.0")?.cause)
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

    /**
     * Ctrl+C, a closed terminal or the end of a session reach the set as a signal, and the set takes its mark back on
     * the way out. That stop is no failure of the set, which stays, and the wrapper goes with it.
     */
    @Test
    fun `a set stopped from outside before it is up is kept`() {
        if (windows) return
        installSet("2.5.0")
        installSet("2.5.1", java = STOPPED)
        val set = (handOff().decide() as SetHandOff.Decision.Run).set

        assertTrue(handOff().start(set, emptyArray(), wrapper = null, wait = 10), "the wrapper goes as the set went")

        assertEquals("2.5.1", store.current()?.index?.version, "the pointer stayed")
        assertEquals("2.5.1", (handOff().decide() as SetHandOff.Decision.Run).set.index.version)
    }

    /**
     * A start nobody saw end: the wrapper went down with the set, Ctrl+C on a group the set had no time to answer, or
     * a kill nothing can catch. One such start is no reason to give the update up, two in a row are.
     */
    @Test
    fun `a set that went with no answer is tried again once, and given up after a second time`() {
        installSet("2.5.0")
        installSet("2.5.1")
        val set = (handOff().decide() as SetHandOff.Decision.Run).set
        val starting = set.dir.resolve(STARTING)

        Files.writeString(starting, "1")
        assertEquals("2.5.1", (handOff().decide() as SetHandOff.Decision.Run).set.index.version, "one start with no answer")

        Files.writeString(starting, MAX_TRIES.toString())
        assertEquals("2.5.0", (handOff().decide() as SetHandOff.Decision.Run).set.index.version, "two in a row")
    }

    @Test
    fun `a mark an older build left as a time counts as one start`() {
        installSet("2.5.0")
        installSet("2.5.1")
        val set = (handOff().decide() as SetHandOff.Decision.Run).set
        Files.writeString(set.dir.resolve(STARTING), "2026-12-13T10:15:30Z")

        assertEquals("2.5.1", (handOff().decide() as SetHandOff.Decision.Run).set.index.version)
    }

    /** What the set's signal handler does: the mark goes while the set is not up, and stays once it is. */
    @Test
    fun `a stop takes the mark back only before the set is up`() {
        val healthy = dir.resolve(HEALTHY)
        val starting = dir.resolve(STARTING)

        Files.writeString(starting, "1")
        SetHandOff.takeBackStart(healthy)
        assertFalse(Files.exists(starting), "a stop before the set was up is no failure of it")

        Files.writeString(starting, "1")
        Files.writeString(healthy, "up")
        SetHandOff.takeBackStart(healthy)
        assertTrue(Files.exists(starting), "a set that is up has nothing to take back")
    }

    /**
     * The handler in a real runtime: a launcher that notes stops from outside and is sent SIGTERM before it is up
     * takes its mark back and still ends the way SIGTERM ends a process.
     */
    @Test
    fun `a launcher sent SIGTERM before it is up takes its mark back and ends`() {
        if (windows) return
        val healthy = dir.resolve(HEALTHY)
        val starting = dir.resolve(STARTING)
        val ready = dir.resolve("ready")
        Files.writeString(starting, "1")
        val runtime = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        val child = ProcessBuilder(
            runtime, "-D${SetHandOff.HEALTH_PROPERTY}=$healthy", "-cp", System.getProperty("java.class.path"),
            StopsNotedMain::class.java.name, ready.toString(),
        ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        try {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
            while (!Files.exists(ready) && System.nanoTime() < deadline) Thread.sleep(50)
            assertTrue(Files.exists(ready), "the launcher stand-in never came up")

            child.destroy()
            assertTrue(child.waitFor(20, TimeUnit.SECONDS), "the stop did not end it")
            assertEquals(143, child.exitValue(), "SIGTERM's own handling went on after the mark")
            assertFalse(Files.exists(starting), "the mark stayed, so the stop reads as a failure")
        } finally {
            child.destroyForcibly()
        }
    }

    /** The installed 2.5.2 waits 90 seconds and never tries again a set it gave up. */
    @Test
    fun `a slow start that moves answers inside the ninety seconds, and one that stands still does not`() {
        fun answers(age: Long, still: Long) = SetHandOff.answersNow(Duration.ofSeconds(age), Duration.ofSeconds(still))

        assertFalse(answers(age = 40, still = 1), "the first frame may still come in time")
        assertTrue(answers(age = 79, still = 0), "the launcher's first line came after 79 seconds")
        assertTrue(answers(age = 83, still = 5))
        assertFalse(answers(age = 80, still = 70), "a start that hangs is given up")
    }

    @Test
    fun `a set that stays silent past the wait is given up`() {
        if (windows) return
        installSet("2.5.0")
        installSet("2.5.1", java = SILENT)
        val set = (handOff().decide() as SetHandOff.Decision.Run).set
        assertFalse(handOff().start(set, emptyArray(), wrapper = null, wait = 1))
        assertEquals("2.5.0", store.current()?.index?.version)
        assertEquals(GivenUp(GivenUp.Cause.Silent, "1"), store.givenUp("2.5.1"))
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
                "launch.args" to "# the heap\n-Xmx64m\n-XX:SharedArchiveFile=\$SETDIR/../app.jsa\n",
            ),
        )
        val set = (handOff().decide() as SetHandOff.Decision.Run).set
        assertTrue(handOff().start(set, arrayOf("--flag"), wrapper = Path.of("/opt/Nexira.AppImage"), wait = 10))

        val argv = Files.readAllLines(seen)
        val files = set.files.toString()
        assertEquals("-Xmx64m", argv[0])
        assertEquals("-XX:SharedArchiveFile=$files/../app.jsa", argv[1])
        assertEquals("-Dnexira.wrapper=/opt/Nexira.AppImage", argv[3])
        assertEquals(listOf("-cp", "$files/lib/nexira.jar:$files/lib/b.jar", "dev.hivens.ui.MainKt", "--flag"), argv.drop(4))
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

        /** Takes its start mark back and ends as SIGTERM ends a process, the way the launcher answers a stop. */
        const val STOPPED = """#!/bin/sh
for a in "${'$'}@"; do case "${'$'}a" in -Dnexira.set.health=*) f="${'$'}{a#-Dnexira.set.health=}";; esac; done
rm -f "${'$'}(dirname "${'$'}f")/.starting"
exit 143
"""

        /** Says something on each stream and then dies, the way a runtime that will not come up does. */
        const val COMPLAIN = "#!/bin/sh\necho 'no shared archive here'\necho 'and on standard error too' >&2\nexit 141\n"
        const val QUIT = "#!/bin/sh\nexit 0\n"
        const val SILENT = "#!/bin/sh\nsleep 5\n"
    }
}

/** A launcher that notes stops from outside, says it is ready in the file its argument names, and waits. */
internal object StopsNotedMain {
    @JvmStatic
    fun main(args: Array<String>) {
        SetHandOff.noteStopsFromOutside()
        Files.writeString(Path.of(args[0]), "ready")
        Thread.sleep(60_000)
    }
}
