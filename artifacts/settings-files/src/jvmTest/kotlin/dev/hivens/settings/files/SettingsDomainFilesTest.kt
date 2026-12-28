package dev.hivens.settings.files

import dev.hivens.stores.NewerBuildData
import dev.hivens.stores.ReadOnlyStore
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The host's side of the modules' settings: one file per domain, defaults where there is
 * nothing to read, a file of a newer build left alone for that domain only, changes applied
 * in order and written whole, and the old settings file read once and never written.
 */
class SettingsDomainFilesTest {

    @Serializable
    data class Prefs(val volume: Int = 5, val name: String = "default")

    private object PrefsDomain : SettingsDomain<Prefs>("test.prefs", Prefs.serializer()) {
        override fun defaults() = Prefs()
    }

    /** The same domain at a later schema, which this build would not write over. */
    private object OtherDomain : SettingsDomain<Prefs>("test.other", Prefs.serializer()) {
        override fun defaults() = Prefs(volume = 1)
    }

    /** A domain the former file held one field of, `volume`, and not its name. */
    private object MovedDomain : SettingsDomain<Prefs>("test.moved", Prefs.serializer()) {
        override fun defaults() = Prefs()
        override fun imported(legacy: JsonObject, current: Prefs?): Prefs? =
            (legacy["volume"] as? JsonPrimitive)?.intOrNull?.let { volume -> (current ?: defaults()).copy(volume = volume) }
        override fun mirrored(value: Prefs): Map<String, JsonElement> = mapOf("volume" to JsonPrimitive(value.volume))
    }

    private lateinit var data: Path
    private val dir get() = data.resolve("settings")
    private val legacy get() = data.resolve("settings.json")

    @BeforeTest
    fun setUp() {
        data = Files.createTempDirectory("settings-domains-")
        NewerBuildData.reset()
    }

    @AfterTest
    fun tearDown() {
        data.toFile().deleteRecursively()
        NewerBuildData.reset()
    }

    private fun files() = SettingsDomainFiles(dir, legacy)

    @Test
    fun `a domain with no file reads its defaults`() {
        val store = files().of(PrefsDomain)
        assertEquals(Prefs(), store.value.value)
        assertFalse(store.readOnly)
        assertFalse(dir.resolve("test.prefs.json").exists(), "reading writes nothing")
    }

    @Test
    fun `a change is written to the domain's own file and read back by the next start`() {
        files().of(PrefsDomain).update { it.copy(volume = 9, name = "mine") }
        val file = dir.resolve("test.prefs.json")
        val root = Json.parseToJsonElement(file.readText()).jsonObject
        assertEquals(1, root.getValue("schema").jsonPrimitive.int)
        assertEquals(Prefs(9, "mine"), files().of(PrefsDomain).value.value)
        assertEquals(Prefs(9, "mine"), files().peek(PrefsDomain))
    }

    @Test
    fun `a file that cannot be read gives the defaults, and the next change replaces it`() {
        Files.createDirectories(dir)
        dir.resolve("test.prefs.json").writeText("{ not json")
        val store = files().of(PrefsDomain)
        assertEquals(Prefs(), store.value.value)
        assertFalse(store.readOnly)
        store.update { it.copy(volume = 2) }
        assertEquals(Prefs(volume = 2), files().of(PrefsDomain).value.value)
    }

    @Test
    fun `a value of the wrong shape gives the defaults`() {
        Files.createDirectories(dir)
        dir.resolve("test.prefs.json").writeText("""{"schema":1,"value":{"volume":"loud"}}""")
        assertEquals(Prefs(), files().of(PrefsDomain).value.value)
    }

    @Test
    fun `a file of a newer build is read and never written, for that domain alone`() {
        Files.createDirectories(dir)
        val newer = """{"schema":7,"value":{"volume":3,"name":"theirs","later":true}}"""
        dir.resolve("test.prefs.json").writeText(newer)
        val files = files()
        val store = files.of(PrefsDomain)
        assertTrue(store.readOnly)
        assertEquals(Prefs(3, "theirs"), store.value.value, "what it understands is read")
        store.update { it.copy(volume = 4) }
        assertEquals(4, store.value.value.volume, "the change holds for the session")
        assertEquals(newer, dir.resolve("test.prefs.json").readText(), "and is not written")
        assertTrue(ReadOnlyStore.Settings in NewerBuildData.affected())

        val other = files.of(OtherDomain)
        assertFalse(other.readOnly, "another domain is not touched by it")
        other.update { it.copy(volume = 8) }
        assertEquals(Prefs(volume = 8), files().of(OtherDomain).value.value)
    }

    @Test
    fun `changes made while a save waits ask for no save of their own, and the save writes the last`() {
        val waiting = ArrayDeque<() -> Unit>()
        val store = SettingsDomainFiles(dir, legacy) { _, block -> waiting.addLast(block) }.of(PrefsDomain)
        repeat(1000) { store.update { it.copy(volume = it.volume + 1) } }
        assertEquals(1, waiting.size, "one save stands for every change made while it waited")

        waiting.removeFirst().invoke()
        assertEquals(1005, files().peek(PrefsDomain).volume, "and it writes the value as it is when it runs")

        store.update { it.copy(volume = 7) }
        assertEquals(1, waiting.size, "a change after the save asks for the next one")
        waiting.removeFirst().invoke()
        assertEquals(7, files().peek(PrefsDomain).volume)
    }

    @Test
    fun `changes from many threads are applied one at a time and the file holds the last`() {
        val writer = Executors.newSingleThreadExecutor()
        val files = SettingsDomainFiles(dir, legacy) { _, block -> writer.execute(block) }
        val store = files.of(PrefsDomain)
        val threads = 8
        val each = 250
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(threads)
        repeat(threads) {
            pool.execute {
                start.await()
                repeat(each) { store.update { it.copy(volume = it.volume + 1) } }
            }
        }
        start.countDown()
        pool.shutdown()
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS))
        writer.shutdown()
        assertTrue(writer.awaitTermination(30, TimeUnit.SECONDS))
        val expected = Prefs().volume + threads * each
        assertEquals(expected, store.value.value.volume, "no change was lost")
        assertEquals(expected, files().peek(PrefsDomain).volume, "the file holds the last value")
    }

    @Test
    fun `a change an older build made is laid over the domain's own value, so what the old file never held is kept`() {
        legacy.writeText("""{"volume":5}""")
        files().of(MovedDomain).update { Prefs(volume = 6, name = "mine") }
        // A build from before the domain changes the one field it knows.
        legacy.writeText("""{"volume":2}""")
        assertEquals(Prefs(volume = 2, name = "mine"), files().of(MovedDomain).value.value)
        assertEquals(Prefs(volume = 2, name = "mine"), files().peek(MovedDomain), "and is written so")
    }

    @Test
    fun `a lost former file is given back what was written there, and costs the domain nothing`() {
        SettingsDomainFiles(dir, legacy).of(MovedDomain).update { it.copy(volume = 2, name = "mine") }
        for (left in listOf(null, "{\"other\": 1}")) {
            if (left == null) Files.delete(legacy) else legacy.writeText(left)
            assertEquals(Prefs(2, "mine"), SettingsDomainFiles(dir, legacy).of(MovedDomain).value.value)
            val back = Json.parseToJsonElement(legacy.readText()).jsonObject
            assertEquals(2, back.getValue("volume").jsonPrimitive.int)
            if (left != null) assertEquals(1, back.getValue("other").jsonPrimitive.int)
        }
    }

    @Test
    fun `a field a domain takes over once it has a file is asked of the former file, and the rest is kept`() {
        Files.createDirectories(dir)
        dir.resolve("test.moved.json").writeText("""{"schema":1,"value":{"name":"mine"}}""")
        legacy.writeText("""{"volume":2}""")
        assertEquals(Prefs(2, "mine"), files().of(MovedDomain).value.value)

        // Written with a record then, so what the former file held is not asked again.
        files().of(MovedDomain).update { it.copy(volume = 8) }
        assertEquals(Prefs(8, "mine"), files().of(MovedDomain).value.value)
    }

    @Test
    fun `a file that has every field and no record stays as it is`() {
        Files.createDirectories(dir)
        dir.resolve("test.moved.json").writeText("""{"schema":1,"value":{"volume":7,"name":"mine"}}""")
        legacy.writeText("""{"volume":2}""")
        assertEquals(Prefs(7, "mine"), files().of(MovedDomain).value.value)
    }

    @Test
    fun `a module loaded again with an older schema over a newer build's file writes nothing`() {
        val newer = object : SettingsDomain<Prefs>("test.prefs", Prefs.serializer()) {
            override fun defaults() = Prefs()
            override val schema = 2
        }
        val files = files()
        files.of(newer).update { it.copy(volume = 7) }
        val written = dir.resolve("test.prefs.json").readText()
        val older = files.of(PrefsDomain)
        assertTrue(older.readOnly, "the file is the newer schema's, as a start would find")
        assertEquals(7, older.value.value.volume)
        older.update { it.copy(volume = 1) }
        assertEquals(written, dir.resolve("test.prefs.json").readText())
    }

    @Test
    fun `one store per domain while the same declaration is asked for, and a module loaded again keeps its value`() {
        val files = files()
        val first = files.of(PrefsDomain)
        assertSame(first, files.of(PrefsDomain))
        first.update { it.copy(name = "kept") }
        val again = object : SettingsDomain<Prefs>("test.prefs", Prefs.serializer()) {
            override fun defaults() = Prefs()
        }
        val reloaded = files.of(again)
        assertNotSame<Any>(first, reloaded)
        assertEquals("kept", reloaded.value.value.name)
    }

    @Test
    fun `a change that changes nothing writes nothing`() {
        val store = files().of(PrefsDomain)
        store.update(SettingsChange { it })
        assertFalse(dir.resolve("test.prefs.json").exists())
    }
}
