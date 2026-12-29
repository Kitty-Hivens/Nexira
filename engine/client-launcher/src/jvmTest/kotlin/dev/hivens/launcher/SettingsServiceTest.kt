package dev.hivens.launcher

import dev.hivens.core.data.ModuleId
import dev.hivens.core.data.SettingsData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.div
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * #189 -- SettingsService is read by Compose UI threads (settings screen
 * recomposition) and IO coroutines (startup load, override restore).
 * Without coordination two concurrent saves could race the file
 * write and the UI could observe a half-applied SettingsData.
 */
class SettingsServiceTest {

    private lateinit var workDir: Path
    // Mirror the production Json config (see networkModule in
    // dev.hivens.launcher.di.Modules). coerceInputValues is what protects
    // against the downgrade-after-new-enum-variant scenario covered
    // below; the test pins the behavior so a future Json refactor
    // cannot quietly strip the flag.
    private val json = Json {
        encodeDefaults    = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @BeforeTest
    fun setup() {
        workDir = Files.createTempDirectory("aura-settings-test-")
    }

    @AfterTest
    fun teardown() {
        Files.walk(workDir).use { walk ->
            walk.sorted(Comparator.reverseOrder()).forEach { entry -> Files.deleteIfExists(entry) }
        }
    }

    @Test
    fun `a file that cannot be read is kept, and only what is chosen since is written`() {
        val file = workDir / "settings.json"
        val broken = "{\"audioVolume\": 0.3,, }"
        Files.writeString(file, broken)
        val svc = SettingsService(json, file)
        assertEquals(SettingsData(), svc.getSettings())
        svc.updateSettings { it.copy(audioQueueIndex = 3) }

        val kept = Files.list(workDir).use { all -> all.filter { "unreadable" in it.fileName.toString() }.toList() }
        assertEquals(broken, Files.readString(kept.single()))
        assertEquals("{\"audioQueueIndex\":3}", Files.readString(file), "a default here would read as a choice")
        assertEquals(3, SettingsService(json, file).getSettings().audioQueueIndex)
    }

    @Test
    fun `a field the file lacks is not written as its default, at the next start or after a second broken file`() {
        val file = workDir / "settings.json"
        Files.writeString(file, "{")
        SettingsService(json, file).updateSettings { it.copy(audioQueueIndex = 3) }

        val next = SettingsService(json, file)
        next.updateSettings { it.copy(locale = "de") }
        assertEquals(setOf("locale", "audioQueueIndex"), fieldsIn(file))

        Files.writeString(file, "{")
        next.updateSettings { it.copy(offlinePlayerName = "Steve") }
        assertEquals(setOf("locale", "audioQueueIndex", "offlinePlayerName"), fieldsIn(file))

        Files.delete(file)
        SettingsService(json, file).updateSettings { it.copy(closeAfterStart = true) }
        assertEquals(setOf("closeAfterStart"), fieldsIn(file), "a deleted file is a lost one as well")
    }

    @Test
    fun `a field the file holds stays in it as it goes back to its default`() {
        val file = workDir / "settings.json"
        val svc = SettingsService(json, file)
        svc.updateSettings { it.copy(audioVolume = 0.5f) }
        svc.updateSettings { it.copy(audioVolume = 1f) }
        assertEquals("{\"audioVolume\":1.0}", Files.readString(file))
    }

    private fun fieldsIn(file: Path): Set<String> = json.parseToJsonElement(Files.readString(file)).jsonObject.keys

    @Test
    fun `an edit by hand that cannot be read costs a running launcher nothing`() {
        val file = workDir / "settings.json"
        val svc = SettingsService(json, file)
        svc.updateSettings { it.copy(audioQueueIndex = 3) }
        Files.writeString(file, "{")
        svc.updateSettings { it.copy(audioVolume = 0.5f) }
        val onDisk = json.decodeFromString<SettingsData>(Files.readString(file))
        assertEquals(3 to 0.5f, onDisk.audioQueueIndex to onDisk.audioVolume)
    }

    @Test
    fun `getSettings returns defaults on a clean install`() {
        val svc = SettingsService(json, workDir / "settings.json")
        assertEquals(SettingsData(), svc.getSettings())
    }

    /**
     * The settings are written from several places at once. Read, changed and saved
     * back, the slower of two writers put back a field the other had just changed;
     * every one of these increments survives only if each step is one.
     */
    @Test
    fun `concurrent updates each keep what the others wrote`() = runBlocking {
        val svc = SettingsService(json, workDir / "settings.json")
        svc.saveSettings(SettingsData(audioQueueIndex = 0))
        withContext(Dispatchers.Default) {
            (1..4).map {
                async { repeat(100) { svc.updateSettings { s -> s.copy(audioQueueIndex = s.audioQueueIndex + 1) } } }
            }.awaitAll()
        }
        assertEquals(400, svc.getSettings().audioQueueIndex)
    }

    @Test
    fun `saveSettings round-trips through the file`() {
        val file = workDir / "settings.json"
        val svc = SettingsService(json, file)

        svc.saveSettings(SettingsData(offlinePlayerName = "Steve", locale = "de"))

        // Fresh instance reads the persisted state.
        val reloaded = SettingsService(json, file)
        assertEquals("Steve", reloaded.getSettings().offlinePlayerName)
        assertEquals("de", reloaded.getSettings().locale)
    }

    @Test
    fun `a value of the wrong kind costs itself and no other field`() {
        // A null where this build keeps a value, which a build that made the field optional would write. Without
        // coerceInputValues it fails the whole file, and every other setting goes back to its default.
        val file = workDir / "settings.json"
        Files.writeString(file, """{"offlinePlayerName":"Steve","locale":"de","amberUpdatePolicy":null}""")

        val loaded = SettingsService(json, file).getSettings()

        assertEquals("Steve", loaded.offlinePlayerName)
        assertEquals("de", loaded.locale)
        assertEquals(SettingsData().amberUpdatePolicy, loaded.amberUpdatePolicy)
    }

    @Test
    fun `disabledModules round-trips through the file`() {
        val file = workDir / "settings.json"
        SettingsService(json, file).saveSettings(
            SettingsData(disabledModules = setOf(ModuleId.Keyring.id, ModuleId.Tray.id)),
        )
        val reloaded = SettingsService(json, file).getSettings()
        assertEquals(setOf("keyring", "tray"), reloaded.disabledModules)
    }

    @Test
    fun `an unknown module id survives decode without resetting other fields`() {
        // disabledModules is Set<String>, not Set<ModuleId>, exactly so a newer
        // build's id (or a typo) read by this build stays an inert string rather
        // than tripping the coerce-to-default reset an enum-in-collection would --
        // the same class of silent wipe the unknown-enum test above guards.
        val file = workDir / "settings.json"
        Files.writeString(
            file,
            """
            {
              "offlinePlayerName": "Steve",
              "disabledModules": ["keyring", "future-module"]
            }
            """.trimIndent(),
        )
        val loaded = SettingsService(json, file).getSettings()
        assertEquals("Steve", loaded.offlinePlayerName, "sibling fields must survive an unknown module id")
        assertEquals(setOf("keyring", "future-module"), loaded.disabledModules)
        assertEquals(ModuleId.Keyring, ModuleId.fromId("keyring"))
        assertEquals(null, ModuleId.fromId("future-module"), "unknown id maps to no module")
    }

    /**
     * The recovery surface switches a module off through the raw file while this
     * process may still hold its copy. The next ordinary change, a track ending and
     * the queue position saved, used to write that copy back and switch the module
     * on again.
     */
    @Test
    fun `a change made to the file by another writer is built on, not written over`() {
        val file = workDir / "settings.json"
        val svc = SettingsService(json, file)
        svc.updateSettings { it.copy(audioQueueIndex = 1) }

        val elsewhere = json.decodeFromString<SettingsData>(Files.readString(file)).copy(disabledModules = setOf(ModuleId.Tray.id))
        Files.writeString(file, json.encodeToString(elsewhere))

        svc.updateSettings { it.copy(audioQueueIndex = 2) }

        val onDisk = json.decodeFromString<SettingsData>(Files.readString(file))
        assertEquals(setOf("tray"), onDisk.disabledModules, "the module came back on")
        assertEquals(2, onDisk.audioQueueIndex)
    }

    /**
     * The in-process lock below serialises this launcher's own writers. It says
     * nothing about what the FILE looks like mid-write, and that is what matters
     * on a crash or a full disk: `reload` cannot tell truncated JSON from absent
     * JSON, so a half-written settings.json comes back as defaults and the user
     * loses every setting with nothing in the UI to say so.
     *
     * A reader that never holds the lock -- the next boot, a second instance, a
     * backup -- must only ever see a whole file.
     */
    @Test
    fun `a reader outside the lock never catches settings mid-write`(): Unit = runBlocking {
        val file = workDir / "settings.json"
        val svc = SettingsService(json, file)
        // Big enough that a single non-atomic write cannot land in one go, so a
        // direct write would be caught truncated rather than passing by luck.
        val bulk = (1..4000).map { "module-$it" }.toSet()
        svc.saveSettings(SettingsData(offlinePlayerName = "/j/2048", disabledModules = bulk))

        var reads = 0
        coroutineScope {
            val writer = async(Dispatchers.IO) {
                repeat(60) { i -> svc.saveSettings(SettingsData(offlinePlayerName = "/j/$i", disabledModules = bulk)) }
            }
            val reader = async(Dispatchers.IO) {
                while (writer.isActive) {
                    val text = runCatching { Files.readString(file) }.getOrNull() ?: continue
                    reads++
                    // Never empty and never partial: the file is published whole or
                    // not at all.
                    assertTrue(text.isNotEmpty(), "settings.json was observed truncated to nothing")
                    val _ = json.decodeFromString<SettingsData>(text)
                }
            }
            writer.await()
            reader.await()
        }
        assertTrue(reads > 0, "the reader never got a look in -- the test proves nothing")
    }

    @Test
    fun `concurrent reads and writes never observe a torn SettingsData`(): Unit = runBlocking {
        val svc = SettingsService(json, workDir / "settings.json")

        // Pound the cache with 200 concurrent get/save pairs across IO
        // threads. With the lock in place every getSettings() must return
        // a SettingsData that's internally consistent (every field reflects
        // the same write); without it, two concurrent saves could race to
        // write to the file leaving a partial JSON on disk that getSettings
        // would then attempt to parse on next reload.
        coroutineScope {
            (1..200).map { i ->
                async(Dispatchers.IO) {
                    svc.saveSettings(SettingsData(offlinePlayerName = "/j/${i * 16}"))
                    val read = svc.getSettings()
                    // offlinePlayerName is the only thing varied -- verify it is a value we
                    // actually wrote (not a ghost composite of two writes).
                    val written = read.offlinePlayerName?.removePrefix("/j/")?.toIntOrNull()
                    assertTrue(
                        written != null && written % 16 == 0,
                        "torn write detected: ${read.offlinePlayerName}",
                    )
                }
            }.awaitAll()
        }

        // File on disk must be valid JSON regardless of the racing.
        val finalText = withContext(Dispatchers.IO) { Files.readString(workDir / "settings.json") }
        val _ = json.decodeFromString<SettingsData>(finalText)  // throws if torn
    }
}
