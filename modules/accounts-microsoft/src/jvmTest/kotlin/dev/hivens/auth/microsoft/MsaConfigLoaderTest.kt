package dev.hivens.auth.microsoft

import dev.hivens.auth.microsoft.MsaConfig.Companion.SYSTEM_PROP_CLIENT_ID
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MsaConfigLoaderTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private lateinit var dataDir: Path
    private val file get() = dataDir.resolve(MicrosoftModule.CONFIG_FILE)
    private lateinit var loader: MsaConfigLoader

    @BeforeTest
    fun setup() {
        dataDir = Files.createTempDirectory("nexira-msa-conf-test-")
        loader = MsaConfigLoader(json)
        System.clearProperty(SYSTEM_PROP_CLIENT_ID)
    }

    @AfterTest
    fun teardown() {
        Files.walk(dataDir).use { walk ->
            walk.sorted(Comparator.reverseOrder()).forEach { entry -> Files.deleteIfExists(entry) }
        }
        System.clearProperty(SYSTEM_PROP_CLIENT_ID)
    }

    @Test
    fun `with no file the sign-in goes out as the launcher of Minecraft`() {
        val cfg = loader.load(file)
        assertEquals(MsaConfig.MINECRAFT_CLIENT_ID, cfg.clientId)
        assertTrue(cfg.enabled)
    }

    @Test
    fun `a blank id in the file switches Microsoft off`() {
        Files.writeString(file, """{"clientId": ""}""")
        assertFalse(loader.load(file).enabled)
    }

    @Test
    fun `client id from msa-config json takes the place of the usual one`() {
        Files.writeString(
            file,
            """{"clientId": "00000000-0000-0000-0000-000000000000"}""",
        )
        val cfg = loader.load(file)
        assertEquals("00000000-0000-0000-0000-000000000000", cfg.clientId)
        assertTrue(cfg.enabled)
    }

    @Test
    fun `an id alone in the file is the id`() {
        Files.writeString(file, "00000000-0000-0000-0000-00000000000a\n")
        assertEquals("00000000-0000-0000-0000-00000000000a", loader.load(file).clientId)
        Files.writeString(file, "000000000000000a\n")
        assertEquals("000000000000000a", loader.load(file).clientId, "one from before Azure has no dashes")
    }

    @Test
    fun `malformed file leaves the usual id`() {
        Files.writeString(file, "{not json")
        assertEquals(MsaConfig.MINECRAFT_CLIENT_ID, loader.load(file).clientId)
    }

    @Test
    fun `system property overrides the file client id`() {
        Files.writeString(
            file,
            """{"clientId": "from-file"}""",
        )
        System.setProperty(SYSTEM_PROP_CLIENT_ID, "from-prop")
        val cfg = loader.load(file)
        assertEquals("from-prop", cfg.clientId)
        assertTrue(cfg.enabled)
    }

    @Test
    fun `unknown extra fields are tolerated`() {
        Files.writeString(
            file,
            """{"clientId": "x", "futureField": "ignored"}""",
        )
        assertEquals("x", loader.load(file).clientId)
    }
}
