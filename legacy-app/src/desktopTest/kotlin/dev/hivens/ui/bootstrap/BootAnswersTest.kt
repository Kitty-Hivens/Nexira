package dev.hivens.ui.bootstrap

import dev.hivens.config.Storage
import dev.hivens.test.stopThenDelete
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.widget.api.BootAnswers
import dev.hivens.widget.api.BootValues
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import dev.hivens.services.SettingsStores
import dev.hivens.widget.api.TakenContributions
import dev.hivens.widget.api.TakenWords
import dev.hivens.services.find
import dev.hivens.widget.api.flowSource
import dev.hivens.services.get
import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * What a module compiled into the launcher answers of its app sources before the host is up, through
 * the one mechanism every such module uses, shown on a module of the test's own that is neither the
 * themes nor the language module: a volume, kept in its settings domain.
 */
class BootAnswersTest {

    private val dir: Path = Files.createTempDirectory("boot-answers")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    @Serializable
    data class VolumeSettings(val level: Int = 3)

    /** The volume, in `volume.json`, and in the former settings file as `volume` before that. */
    object VolumeDomain : SettingsDomain<VolumeSettings>("volume", VolumeSettings.serializer()) {
        override fun defaults() = VolumeSettings()

        override fun imported(legacy: JsonObject, current: VolumeSettings?): VolumeSettings? =
            (legacy["volume"] as? JsonPrimitive)?.intOrNull?.let { VolumeSettings(it) }
    }

    private val level = SourceKey<Int>("test.volume.level", ScopeLevel.App)

    private val settingsKey = SourceKey<VolumeSettings>("test.volume.settings", ScopeLevel.App)

    private val updateKey = CommandKey<SettingsChange<VolumeSettings>>("test.volume.settings.update", ScopeLevel.App)

    /** The keys of the volume module: the level, from its settings. */
    private val volumeKeys = object : KeyContribution {
        override val id = "test.volume.keys"
        override val label = "Volume"
        override fun declare(keys: ModuleKeys) {
            keys.settings(VolumeDomain, settingsKey, updateKey)
            keys.source(level, sample = { 3 }) { app ->
                val store = app.services.get<SettingsStores>().of(VolumeDomain)
                flowSource(store.value.map { it.level }.stateIn(app.coroutineScope, SharingStarted.Eagerly, store.value.value.level))
            }
        }
    }

    /**
     * The volume module: its keys answer the level from its settings, and before the boot it answers the
     * same from the same files, or [fixed] where that is given.
     */
    private inner class Volume(override val id: String = "test.volume", private val answers: Boolean = true, private val fixed: Int? = null) : CompiledModule {
        override val name: String = "volume"
        override val contributions: List<ModuleContribution> = listOf(volumeKeys)
        override val boot: BootAnswers? = if (!answers) null else BootAnswers { context ->
            BootValues.of { put(level, fixed ?: context.settings(VolumeDomain).level) }
        }
    }

    /** A module whose answer before the boot throws, as a broken one would. */
    private object Broken : CompiledModule {
        override val id = "test.broken"
        override val name = "broken"
        override val contributions: List<ModuleContribution> = emptyList()
        override val boot = BootAnswers { error("the module's files are not what it expects") }
    }

    /** What [modules] answer before the boot, with a document that names every one of them. */
    private fun boot(vararg modules: CompiledModule): BootValues = bootValues(dir, modules.toList(), named = modules.map { it.id }.toSet())

    private fun writeVolume(value: Int) {
        dir.resolve(Storage.SETTINGS_DIR).createDirectories().resolve("volume.json").writeText("""{"schema":1,"value":{"level":$value}}""")
    }

    @Test
    fun `a module answers its source before the boot as its key does once it is up, from the same files`() {
        writeVolume(7)
        val module = Volume()

        val before = boot(module)[level]
        val after = ModuleAppLevel(dir, listOf(module), scope).use { it.value(level) }

        assertEquals(7, before)
        assertEquals(before, after)
    }

    @Test
    fun `before the boot the settings are read as the host opens them, from the former file too, and nothing is written`() {
        dir.resolve(Storage.SETTINGS_FILE).writeText("""{"volume":9}""")
        val module = Volume()

        assertEquals(9, boot(module)[level])
        assertFalse(dir.resolve(Storage.SETTINGS_DIR).resolve("volume.json").exists(), "reading before the boot writes nothing")
        assertEquals(9, ModuleAppLevel(dir, listOf(module), scope).use { it.value(level) })
    }

    @Test
    fun `a module the document leaves out answers nothing before the boot, as its keys answer nothing after`() {
        writeVolume(7)
        val module = Volume()

        ModuleAppLevel.writeDocument(dir, listOf("someone.else"))
        assertNull(bootValues(dir, listOf(module))[level])
        assertNull(ModuleAppLevel(dir, listOf(module), scope, named = documentModules(dir)).use { it.app.find(level) })

        ModuleAppLevel.writeDocument(dir, listOf(module.id))
        assertEquals(7, bootValues(dir, listOf(module))[level], "named, it answers")
    }

    @Test
    fun `a module whose answer fails costs only its own values`() {
        writeVolume(5)

        val boot = boot(Broken, Volume())

        assertEquals(5, boot[level], "the module after the broken one still answers")
        assertEquals(setOf(level.id), boot.ids)
    }

    @Test
    fun `a module whose words or whose answers cannot even be read costs only its own values`() {
        writeVolume(5)
        val wordless = object : CompiledModule {
            override val id = "test.wordless"
            override val name = "wordless"
            override val strings: ModuleStrings get() = error("strings could not be read")
            override val contributions: List<ModuleContribution> = emptyList()
        }
        val unreadable = object : CompiledModule {
            override val id = "test.unreadable"
            override val name = "unreadable"
            override val contributions: List<ModuleContribution> = emptyList()
            override val boot: BootAnswers get() = error("the answers could not be read")
        }

        val boot = boot(wordless, unreadable, Volume())

        assertEquals(5, boot[level])
    }

    @Test
    fun `a module answers only the app sources it declares, and one that answers another's answers nothing`() {
        writeVolume(4)
        val squatter = object : CompiledModule {
            override val id = "test.squatter"
            override val name = "squatter"
            override val contributions: List<ModuleContribution> = emptyList()
            override val boot = BootAnswers { BootValues.of { put(level, 1) } }
        }

        assertEquals(4, boot(squatter, Volume())[level], "the module that declares the key answers it, whatever comes first")
        assertNull(boot(squatter)[level])
    }

    @Test
    fun `a module reads only the settings domains it declares`() {
        writeVolume(4)
        val reader = object : CompiledModule {
            override val id = "test.reader"
            override val name = "reader"
            override val contributions: List<ModuleContribution> = listOf(
                object : KeyContribution {
                    override val id = "test.reader.keys"
                    override val label = "Reader"
                    override fun declare(keys: ModuleKeys) {
                        keys.source(level) { error("never read here") }
                    }
                },
            )
            override val boot = BootAnswers { context -> BootValues.of { put(level, context.settings(VolumeDomain).level) } }
        }

        assertNull(boot(reader)[level], "another module's domain is not its to read")
    }

    @Test
    fun `of two modules that declare a key, the first the build carries keeps its answer`() {
        writeVolume(4)

        assertEquals(1, boot(Volume("test.first", fixed = 1), Volume())[level])
        assertEquals(4, boot(Volume(), Volume("test.first", fixed = 1))[level])
    }

    @Test
    fun `a module answers nothing but app sources, and one that tries answers nothing`() {
        val page = SourceKey<Int>("test.volume.page", ScopeLevel.Page)
        val wrong = object : CompiledModule {
            override val id = "test.wrong"
            override val name = "wrong"
            override val contributions: List<ModuleContribution> = listOf(volumeKeys)
            override val boot = BootAnswers { BootValues.of { put(level, 2); put(page, 2) } }
        }

        val boot = boot(wrong)

        assertNull(boot[level])
        assertNull(boot[page])
    }

    @Test
    fun `a module that answers nothing before the boot is left to the fallbacks, its keys working as ever`() {
        writeVolume(6)
        val quiet = Volume(answers = false)

        assertNull(boot(quiet)[level])
        assertEquals(6, ModuleAppLevel(dir, listOf(quiet), scope).use { it.value(level) })
    }

    @Test
    fun `a module is handed the words the launcher and every compiled module ship, and nothing of a jar's`() {
        var handed: Map<String, ModuleStrings>? = null
        val reader = object : CompiledModule {
            override val id = "test.reader"
            override val name = "reader"
            override val strings = ModuleStrings(mapOf("en" to mapOf("reader" to "Reader")))
            override val contributions: List<ModuleContribution> = emptyList()
            override val boot = BootAnswers { context ->
                handed = context.services.find<TakenWords>()?.all?.value
                BootValues.NONE
            }
        }

        boot(reader, Volume())

        assertEquals(listOf(NexiraStrings.NAMESPACE, "test.reader", "test.volume"), handed?.keys?.toList(), "the launcher's own first, then the build's order")
        assertEquals("Reader", handed?.get("test.reader")?.tables?.get("en")?.get("reader"))
    }

    /** A settings domain of a module that runs another module's code before the boot. */
    object AskerDomain : SettingsDomain<VolumeSettings>("asker", VolumeSettings.serializer()) {
        override fun defaults() = VolumeSettings(level = 1)
    }

    /** A kind of contribution the asker takes, which the volume module brings. */
    interface Lent : ModuleContribution

    @Test
    fun `a contribution carries the boot context of the module that brought it, which reads that module's settings and no other`() {
        writeVolume(8)
        val askerLevel = SourceKey<Int>("test.asker.level", ScopeLevel.App)
        val tried = HashMap<String, Any?>()
        val lent = object : Lent {
            override val id = "test.lent"
            override val label = "Lent"
        }
        val volume = object : CompiledModule by Volume() {
            override val contributions: List<ModuleContribution> = listOf(volumeKeys, lent)
        }
        val asker = object : CompiledModule {
            override val id = "test.asker"
            override val name = "asker"
            override val contributionKinds: List<Class<out ModuleContribution>> = listOf(Lent::class.java)
            override val contributions: List<ModuleContribution> = listOf(
                object : KeyContribution {
                    override val id = "test.asker.keys"
                    override val label = "Asker"
                    override fun declare(keys: ModuleKeys) {
                        keys.settings(AskerDomain, SourceKey("test.asker.settings", ScopeLevel.App), CommandKey("test.asker.settings.update", ScopeLevel.App))
                        keys.source(askerLevel) { error("never read here") }
                    }
                },
            )
            override val boot = BootAnswers { context ->
                val taken = requireNotNull(context.services.find<TakenContributions>())
                tried["kinds"] = taken.compiledIn.map { it.item.id }
                val own = requireNotNull(taken.compiledIn.single().boot)
                tried["asker's own through the volume's"] = runCatching { own.settings(AskerDomain) }.isSuccess
                tried["services"] = own.services.find<TakenWords>() != null
                BootValues.of { put(askerLevel, own.settings(VolumeDomain).level) }
            }
        }

        val boot = bootValues(dir, listOf(asker, volume), named = setOf(asker.id))

        assertEquals(8, boot[askerLevel], "the volume module's settings, read through its context, though the document does not name it")
        assertNull(boot[level], "the volume module itself is not asked, as the document does not name it")
        assertEquals<Map<String, Any?>>(mapOf("kinds" to listOf("test.lent"), "asker's own through the volume's" to false, "services" to true), tried)
    }

    @Test
    fun `what is answered later holds nothing rather than failing, so the boot window still opens`() {
        val later = answeredLater { error("nothing could be read") }

        assertSame(BootValues.NONE, later.get(5, TimeUnit.SECONDS))
        assertTrue(later.isDone && !later.isCompletedExceptionally)
    }
}
