package dev.hivens.launcher.mrpack

import java.io.IOException
import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.runtime.loader.LoadersBrought
import dev.hivens.pack.content.InstanceState
import dev.hivens.pack.content.PackFileRecord
import dev.hivens.pack.content.ResourcePackChoice
import dev.hivens.test.testTransferEngine
import dev.hivens.http.HttpClientProvider
import dev.hivens.launch.IJavaManager
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.launcher.sources.EngineSources
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.readText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MrpackInstallerTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val tempDirs = mutableListOf<Path>()

    @AfterTest
    fun cleanup() {
        tempDirs.forEach { it.toFile().deleteRecursively() }
    }

    private fun tempDir(prefix: String): Path = Files.createTempDirectory(prefix).also { tempDirs.add(it) }

    private fun sha1(b: ByteArray) = MessageDigest.getInstance("SHA-1").digest(b).joinToString("") { "%02x".format(it) }

    private class FakeRepository : PackRepository {
        val stored = mutableListOf<PackInstance>()
        override fun observe(): StateFlow<List<PackInstance>> = MutableStateFlow(stored)
        override suspend fun list(): List<PackInstance> = stored
        override suspend fun get(id: String): PackInstance? = stored.firstOrNull { it.id == id }
        override suspend fun put(instance: PackInstance) { stored.add(instance) }
        override suspend fun delete(id: String) { stored.removeAll { it.id == id } }
    }

    private val fakeJava = object : IJavaManager {
        override suspend fun getJavaPathForMajor(javaMajor: Int, onProgress: (String) -> Unit): Path = Path.of("/bin/java")
    }

    // -- pure helpers ---------------------------------------------------------

    /** Two loaders as modules bring them, one of which the format calls by another name. */
    private val brought = object : LoadersBrought {
        override fun resolver(loader: String, mcVersion: String): LoaderResolver? = null
        override fun choices(mcVersion: String): List<LoaderChoice> = all()
        override fun all(): List<LoaderChoice> = listOf(
            LoaderChoice("neoforge", "NeoForge", "test"),
            LoaderChoice("unheard", "Unheard", "test", alsoCalled = setOf("unheard-loader")),
        )
    }

    private fun bareInstaller(): MrpackInstaller {
        val dead = HttpClientProvider { HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }) }
        val provisioner = RuntimeProvisioner(tempDir("libs"), tempDir("assets"), dead, testTransferEngine(dead), json, loaderRegistry = LoaderRegistry(brought))
        return MrpackInstaller(testTransferEngine(dead), json, fakeJava, provisioner, FakeRepository(), tempDir("data"))
    }

    @Test
    fun `resolveLoader asks the loaders brought in which of them a dependency names`() {
        val it = bareInstaller()
        assertEquals("neoforge" to "21.1.1", it.resolveLoader(mapOf("minecraft" to "1.21.1", "neoforge" to "21.1.1")))
        assertEquals("unheard" to "0.16.0", it.resolveLoader(mapOf("minecraft" to "1.21.1", "unheard-loader" to "0.16.0")))
        assertEquals("absent-loader" to "1.0", it.resolveLoader(mapOf("minecraft" to "1.21.1", "absent-loader" to "1.0")), "refused by name, never taken for vanilla")
        assertEquals(null to "", it.resolveLoader(mapOf("minecraft" to "1.20.1")))
    }

    @Test
    fun `safeResolve rejects path traversal`() {
        val installer = bareInstaller()
        val base = tempDir("base")
        assertFailsWith<SecurityException> { installer.safeResolve(base, "../escape.txt") }
        assertFailsWith<SecurityException> { installer.safeResolve(base, "mods/../../escape.txt") }
        assertTrue(installer.safeResolve(base, "mods/ok.jar").startsWith(base))
    }

    // -- offline end-to-end install -------------------------------------------

    private val modBytes = "COOL-MOD".toByteArray()
    private val clientBytes = "VANILLA-CLIENT".toByteArray()

    private fun buildMrpack(planted: Boolean = false): Path {
        val file = Files.createTempFile("test", ".mrpack").also { tempDirs.add(it) }
        val index = """
            {"formatVersion":1,"game":"minecraft","versionId":"1.0.0","name":"Test Pack",
             "dependencies":{"minecraft":"1.20.1"},
             "files":[
               {"path":"mods/cool.jar","hashes":{"sha1":"${sha1(modBytes)}"},"downloads":["$MOD_URL"],"fileSize":${modBytes.size}},
               {"path":"mods/server-only.jar","hashes":{"sha1":"deadbeef"},"env":{"client":"unsupported","server":"required"},"downloads":["$BAD_URL"]}
             ]}
        """.trimIndent()
        ZipOutputStream(Files.newOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("modrinth.index.json")); zos.write(index.toByteArray()); zos.closeEntry()
            zos.putNextEntry(ZipEntry("overrides/config/foo.txt")); zos.write("FOO".toByteArray()); zos.closeEntry()
            zos.putNextEntry(ZipEntry("client-overrides/options.txt")); zos.write("OPT".toByteArray()); zos.closeEntry()
            zos.putNextEntry(ZipEntry("server-overrides/server.properties")); zos.write("SRV".toByteArray()); zos.closeEntry()
            if (planted) {
                zos.putNextEntry(ZipEntry("overrides/mods/planted.jar")); zos.write("PLANTED".toByteArray()); zos.closeEntry()
            }
        }
        return file
    }

    private fun engine() = MockEngine { req ->
        val jsonH = headersOf(HttpHeaders.ContentType, "application/json")
        val emptyIndex = """{"objects":{}}"""
        val versionJson = """
            {"assetIndex":{"id":"8","sha1":"${sha1(emptyIndex.toByteArray())}","size":${emptyIndex.length},"url":"$ASSET_INDEX_URL"},
             "downloads":{"client":{"sha1":"${sha1(clientBytes)}","size":${clientBytes.size},"url":"$CLIENT_URL"}},
             "libraries":[]}
        """.trimIndent()
        when (req.url.toString()) {
            MANIFEST_URL -> respond("""{"versions":[{"id":"1.20.1","url":"$VERSION_URL"}]}""", HttpStatusCode.OK, jsonH)
            VERSION_URL -> respond(versionJson, HttpStatusCode.OK, jsonH)
            ASSET_INDEX_URL -> respond(emptyIndex, HttpStatusCode.OK, jsonH)
            CLIENT_URL -> respond(ByteReadChannel(clientBytes), HttpStatusCode.OK)
            MOD_URL -> respond(ByteReadChannel(modBytes), HttpStatusCode.OK)
            else -> respond("missing ${req.url}", HttpStatusCode.NotFound)
        }
    }

    @Test
    fun `install downloads files, copies overrides, skips unsupported, registers instance`() = runTest {
        val provider = HttpClientProvider { HttpClient(engine()) }
        val libs = tempDir("libs")
        val assets = tempDir("assets")
        val dataDir = tempDir("data")
        val provisioner = RuntimeProvisioner(
            librariesDir = libs, assetsDir = assets, clientProvider = provider,
            transfers = testTransferEngine(provider), json = json,
            loaderRegistry = LoaderRegistry(), osName = "Linux",
            versionManifestUrl = MANIFEST_URL, resourcesBaseUrl = RES_BASE,
        )
        val repo = FakeRepository()
        val installer = MrpackInstaller(testTransferEngine(provider), json, fakeJava, provisioner, repo, dataDir)

        val steps = mutableListOf<Triple<Int, Int, String>>()
        val instance = installer.install(buildMrpack(), progress = { current, total, name -> steps += Triple(current, total, name) })

        assertEquals(
            setOf("config/foo.txt", "options.txt"),
            steps.filter { it.second == 2 }.map { it.third }.toSet() intersect setOf("config/foo.txt", "options.txt"),
            "the files the archive carries are counted as they are written",
        )
        assertEquals(PackOrigin.Local, instance.packRef.origin)
        assertEquals("Test Pack", instance.displayName)
        assertEquals("1.20.1", instance.cachedManifest?.minecraftVersion)
        assertEquals("vanilla", instance.cachedManifest?.loaderName)
        assertTrue(repo.stored.any { it.id == instance.id }, "instance registered")

        val clientDir = dataDir.resolve("instances").resolve(instance.instanceDirName)
        assertEquals("COOL-MOD", clientDir.resolve("mods/cool.jar").readText())
        assertFalse(Files.exists(clientDir.resolve("mods/server-only.jar")), "client-unsupported file skipped")
        assertEquals("FOO", clientDir.resolve("config/foo.txt").readText())
        assertEquals("OPT", clientDir.resolve("options.txt").readText())
        assertFalse(Files.exists(clientDir.resolve("server.properties")), "server-overrides not copied to a client instance")
        assertTrue(Files.exists(libs.resolve("net/minecraft/minecraft/1.20.1/minecraft-1.20.1.jar")), "vanilla client provisioned")
    }

    @Test
    fun `install stamps Modrinth origin, project id and version from the source`() = runTest {
        val provider = HttpClientProvider { HttpClient(engine()) }
        val provisioner = RuntimeProvisioner(
            librariesDir = tempDir("libs"), assetsDir = tempDir("assets"), clientProvider = provider,
            transfers = testTransferEngine(provider), json = json,
            loaderRegistry = LoaderRegistry(), osName = "Linux",
            versionManifestUrl = MANIFEST_URL, resourcesBaseUrl = RES_BASE,
        )
        val installer = MrpackInstaller(testTransferEngine(provider), json, fakeJava, provisioner, FakeRepository(), tempDir("data"))

        val instance = installer.install(
            buildMrpack(),
            source = MrpackSource(EngineSources.Modrinth, id = "AABBCCDD", version = "1.5.0"),
            title = "Simply Optimized",
        )

        assertEquals("Simply Optimized", instance.displayName, "by its project, and not by what the archive calls the build")
        assertTrue(instance.instanceDirName.startsWith("Simply Optimized-"), instance.instanceDirName)
        assertEquals(EngineSources.Modrinth, instance.packRef.origin, "Modrinth install is tracked, not Local")
        assertEquals("AABBCCDD", instance.packRef.id, "pack id is the Modrinth project id")
        assertEquals("1.5.0", instance.packRef.version)
        assertEquals("1.5.0", instance.pinnedPackVersion, "pinned to the installed Modrinth version")
    }


    @Test
    fun `install records what the pack placed, and only that`() = runTest {
        val provider = HttpClientProvider { HttpClient(engine()) }
        val dataDir = tempDir("data")
        val provisioner = RuntimeProvisioner(
            librariesDir = tempDir("libs"), assetsDir = tempDir("assets"), clientProvider = provider,
            transfers = testTransferEngine(provider), json = json,
            loaderRegistry = LoaderRegistry(), osName = "Linux",
            versionManifestUrl = MANIFEST_URL, resourcesBaseUrl = RES_BASE,
        )
        val installer = MrpackInstaller(testTransferEngine(provider), json, fakeJava, provisioner, FakeRepository(), dataDir)

        val instance = installer.install(buildMrpack())
        val clientDir = dataDir.resolve("instances").resolve(instance.instanceDirName)
        val record = PackFileRecord.read(clientDir)

        assertEquals(
            setOf("mods/cool.jar", "config/foo.txt", "options.txt"),
            record.keys,
            "the record is exactly what landed: not the skipped client-unsupported file, " +
                "not the server override, and not the record itself",
        )
        assertEquals(sha1(modBytes), record.getValue("mods/cool.jar").sha1, "the index's own hash is kept")
        assertNull(record.getValue("mods/cool.jar").crc32, "a file fetched by URL has no archive entry")
        assertNotNull(record.getValue("config/foo.txt").crc32, "an override carries the archive's CRC")
        assertNotNull(record.getValue("options.txt").crc32, "a client override carries it too")
        assertEquals(modBytes.size.toLong(), record.getValue("mods/cool.jar").size)
    }


    // -- update ---------------------------------------------------------------

    private val modV2Bytes = "COOL-MOD-V2".toByteArray()
    private val stableBytes = "NEVER-CHANGES".toByteArray()
    // A mod whose FILENAME carries its version, which is how packs actually ship
    // them: the update has to retire the old file, not just add the new one.
    private val libV1Bytes = "LIB-1".toByteArray()
    private val libV2Bytes = "LIB-2".toByteArray()

    /**
     * Requests the mock actually served, so a test can assert what was NOT
     * fetched. Concurrent because fetchAll downloads in parallel: a plain
     * ArrayList here threw from inside the mock engine under load.
     */
    private val served = java.util.concurrent.CopyOnWriteArrayList<String>()

    private fun updateEngine() = MockEngine { req ->
        val jsonH = headersOf(HttpHeaders.ContentType, "application/json")
        val emptyIndex = """{"objects":{}}"""
        val versionJson = """
            {"assetIndex":{"id":"8","sha1":"${sha1(emptyIndex.toByteArray())}","size":${emptyIndex.length},"url":"$ASSET_INDEX_URL"},
             "downloads":{"client":{"sha1":"${sha1(clientBytes)}","size":${clientBytes.size},"url":"$CLIENT_URL"}},
             "libraries":[]}
        """.trimIndent()
        val url = req.url.toString()
        served += url
        when (url) {
            MANIFEST_URL -> respond("""{"versions":[{"id":"1.20.1","url":"$VERSION_URL"}]}""", HttpStatusCode.OK, jsonH)
            VERSION_URL -> respond(versionJson, HttpStatusCode.OK, jsonH)
            ASSET_INDEX_URL -> respond(emptyIndex, HttpStatusCode.OK, jsonH)
            CLIENT_URL -> respond(ByteReadChannel(clientBytes), HttpStatusCode.OK)
            MOD_URL -> respond(ByteReadChannel(modBytes), HttpStatusCode.OK)
            MOD_V2_URL -> respond(ByteReadChannel(modV2Bytes), HttpStatusCode.OK)
            STABLE_URL -> respond(ByteReadChannel(stableBytes), HttpStatusCode.OK)
            LIB_V1_URL -> respond(ByteReadChannel(libV1Bytes), HttpStatusCode.OK)
            LIB_V2_URL -> respond(ByteReadChannel(libV2Bytes), HttpStatusCode.OK)
            else -> respond("missing $url", HttpStatusCode.NotFound)
        }
    }

    /** Builds a pack whose contents differ between versions, so an update has work to do. */
    private fun buildVersionedPack(second: Boolean, minecraft: String = "1.20.1"): Path {
        val file = Files.createTempFile("test-v", ".mrpack").also { tempDirs.add(it) }
        val cool = if (second) modV2Bytes to MOD_V2_URL else modBytes to MOD_URL
        val lib = if (second) Triple("mods/lib-2.0.jar", libV2Bytes, LIB_V2_URL) else Triple("mods/lib-1.0.jar", libV1Bytes, LIB_V1_URL)
        val index = """
            {"formatVersion":1,"game":"minecraft","versionId":"${if (second) "2.0.0" else "1.0.0"}","name":"Test Pack",
             "dependencies":{"minecraft":"$minecraft"},
             "files":[
               {"path":"mods/cool.jar","hashes":{"sha1":"${sha1(cool.first)}"},"downloads":["${cool.second}"],"fileSize":${cool.first.size}},
               {"path":"mods/stable.jar","hashes":{"sha1":"${sha1(stableBytes)}"},"downloads":["$STABLE_URL"],"fileSize":${stableBytes.size}},
               {"path":"${lib.first}","hashes":{"sha1":"${sha1(lib.second)}"},"downloads":["${lib.third}"],"fileSize":${lib.second.size}}
             ]}
        """.trimIndent()
        ZipOutputStream(Files.newOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("modrinth.index.json")); zos.write(index.toByteArray()); zos.closeEntry()
            zos.putNextEntry(ZipEntry("overrides/config/foo.txt")); zos.write((if (second) "FOO-V2" else "FOO").toByteArray()); zos.closeEntry()
            zos.putNextEntry(ZipEntry("overrides/config/keep.txt")); zos.write("KEEP".toByteArray()); zos.closeEntry()
            if (!second) {
                zos.putNextEntry(ZipEntry("overrides/config/gone.txt")); zos.write("GONE".toByteArray()); zos.closeEntry()
            }
        }
        return file
    }

    private fun updatableInstaller(dataDir: Path): MrpackInstaller {
        val provider = HttpClientProvider { HttpClient(updateEngine()) }
        val provisioner = RuntimeProvisioner(
            librariesDir = tempDir("libs"), assetsDir = tempDir("assets"), clientProvider = provider,
            transfers = testTransferEngine(provider), json = json,
            loaderRegistry = LoaderRegistry(), osName = "Linux",
            versionManifestUrl = MANIFEST_URL, resourcesBaseUrl = RES_BASE,
        )
        return MrpackInstaller(testTransferEngine(provider), json, fakeJava, provisioner, FakeRepository(), dataDir)
    }

    @Test
    fun `update moves the pack forward without touching what the player added`() = runTest {
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val instance = installer.install(buildVersionedPack(second = false))
        val clientDir = dataDir.resolve("instances").resolve(instance.instanceDirName)

        // The player makes the instance theirs.
        Files.writeString(clientDir.resolve("mods/mine.jar"), "MY-MOD")
        Files.createDirectories(clientDir.resolve("saves/world"))
        Files.writeString(clientDir.resolve("saves/world/level.dat"), "WORLD")

        served.clear()
        installer.update(instance, buildVersionedPack(second = true))

        assertEquals("MY-MOD", clientDir.resolve("mods/mine.jar").readText(), "the player's mod survives")
        assertEquals("WORLD", clientDir.resolve("saves/world/level.dat").readText(), "the player's world survives")
        assertEquals("COOL-MOD-V2", clientDir.resolve("mods/cool.jar").readText(), "the changed mod is fetched")
        assertEquals("FOO-V2", clientDir.resolve("config/foo.txt").readText(), "the changed override is written")
        assertFalse(Files.exists(clientDir.resolve("config/gone.txt")), "what this version stopped shipping is retired")
    }

    @Test
    fun `update does not re-fetch a mod the new version did not change`() = runTest {
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val instance = installer.install(buildVersionedPack(second = false))

        served.clear()
        installer.update(instance, buildVersionedPack(second = true))

        assertTrue(MOD_V2_URL in served, "the changed mod is fetched")
        assertFalse(STABLE_URL in served, "the unchanged mod is not fetched again -- this is the whole point")
    }

    @Test
    fun `an override this version leaves alone keeps the player's edit`() = runTest {
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val instance = installer.install(buildVersionedPack(second = false))
        val clientDir = dataDir.resolve("instances").resolve(instance.instanceDirName)

        Files.writeString(clientDir.resolve("config/keep.txt"), "PLAYER-TUNED")
        Files.writeString(clientDir.resolve("config/foo.txt"), "PLAYER-ALSO-TUNED-THIS")

        installer.update(instance, buildVersionedPack(second = true))

        assertEquals("PLAYER-TUNED", clientDir.resolve("config/keep.txt").readText(),
            "the pack did not move this file, so neither do we")
        assertEquals("FOO-V2", clientDir.resolve("config/foo.txt").readText(),
            "the pack did move this one, so the pack wins and the log says so")
    }

    @Test
    fun `the new record holds the pack's files and not the player's`() = runTest {
        // The trap: taking stock by walking the directory is right at install and
        // wrong here. Recording the player's mod would claim it as the pack's,
        // and the update after this one would retire it.
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val instance = installer.install(buildVersionedPack(second = false))
        val clientDir = dataDir.resolve("instances").resolve(instance.instanceDirName)
        Files.writeString(clientDir.resolve("mods/mine.jar"), "MY-MOD")

        installer.update(instance, buildVersionedPack(second = true))

        assertEquals(
            setOf("mods/cool.jar", "mods/stable.jar", "mods/lib-2.0.jar", "config/foo.txt", "config/keep.txt"),
            PackFileRecord.read(clientDir).keys,
        )
    }

    @Test
    fun `an instance with no record deletes nothing`() = runTest {
        // Instances installed before records existed. Not knowing what was ours,
        // the safe reading is that none of it was.
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val instance = installer.install(buildVersionedPack(second = false))
        val clientDir = dataDir.resolve("instances").resolve(instance.instanceDirName)
        Files.delete(clientDir.resolve(PackFileRecord.FILE_NAME))

        installer.update(instance, buildVersionedPack(second = true))

        assertTrue(Files.exists(clientDir.resolve("config/gone.txt")),
            "with no record we cannot claim this file, so it stays")
        assertEquals("FOO-V2", clientDir.resolve("config/foo.txt").readText(), "content is still brought up to date")
    }

    @Test
    fun `update pins the instance to the new version`() = runTest {
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val instance = installer.install(buildVersionedPack(second = false))

        val updated = installer.update(
            instance,
            buildVersionedPack(second = true),
            source = MrpackSource(EngineSources.Modrinth, id = "AABBCCDD", version = "2.0.0"),
        )

        assertEquals("2.0.0", updated.pinnedPackVersion)
        assertEquals("2.0.0", updated.packRef.version)
    }


    @Test
    fun `an instance with no record retires the old files once given the version it has`() = runTest {
        // The shape that reached a real launcher: instances installed before
        // records existed updated without retiring anything, so a mod whose
        // filename carries its version ended up on disk twice and the game
        // would not start. The installed version's own archive is the baseline.
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val v1 = buildVersionedPack(second = false)
        val instance = installer.install(v1)
        val clientDir = dataDir.resolve("instances").resolve(instance.instanceDirName)
        Files.delete(clientDir.resolve(PackFileRecord.FILE_NAME))

        installer.update(instance, buildVersionedPack(second = true), installedArchive = v1)

        assertTrue(Files.exists(clientDir.resolve("mods/lib-2.0.jar")), "the new file arrived")
        assertFalse(Files.exists(clientDir.resolve("mods/lib-1.0.jar")), "the old file was retired, not left beside it")
    }

    @Test
    fun `without a baseline the old file survives, which is why one is fetched`() = runTest {
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val instance = installer.install(buildVersionedPack(second = false))
        val clientDir = dataDir.resolve("instances").resolve(instance.instanceDirName)
        Files.delete(clientDir.resolve(PackFileRecord.FILE_NAME))

        installer.update(instance, buildVersionedPack(second = true))

        assertTrue(Files.exists(clientDir.resolve("mods/lib-1.0.jar")), "nothing knew this file was the pack's")
    }

    /**
     * A pre-update snapshot holds each file by a hardlink, which only keeps the old
     * bytes while a changed file arrives as a new inode. Overrides were written into
     * the existing one, so a Modrinth rollback restored the content it was undoing.
     */
    @Test
    fun `a changed override arrives as a new file, leaving a hardlink to the old one intact`() = runTest {
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val instance = installer.install(buildVersionedPack(second = false))
        val clientDir = dataDir.resolve("instances").resolve(instance.instanceDirName)
        val held = tempDir("held").resolve("foo.txt")
        Files.createLink(held, clientDir.resolve("config/foo.txt"))

        installer.update(instance, buildVersionedPack(second = true))

        assertEquals("FOO-V2", clientDir.resolve("config/foo.txt").readText())
        assertEquals("FOO", held.readText(), "the old inode is untouched, so a snapshot of it still holds the old bytes")
        assertFalse(
            Files.list(clientDir.resolve("config")).use { s -> s.anyMatch { it.fileName.toString().endsWith(".nexira-staged") } },
            "no staging file is left behind",
        )
    }

    /**
     * The runtime used to be provisioned after the overrides were written and the
     * retired files dropped. A failure there left the directory on the new version
     * under a registry entry still naming the old Minecraft and loader.
     */
    @Test
    fun `an update whose runtime cannot be provisioned leaves the instance as it was`() = runTest {
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val instance = installer.install(buildVersionedPack(second = false))
        val clientDir = dataDir.resolve("instances").resolve(instance.instanceDirName)
        val recordBefore = clientDir.resolve(PackFileRecord.FILE_NAME).readText()

        // The version manifest lists 1.20.1 only, so provisioning 1.20.2 fails.
        runCatching { installer.update(instance, buildVersionedPack(second = true, minecraft = "1.20.2")) }
            .onSuccess { error("provisioning an unknown version must fail") }

        assertEquals("COOL-MOD", clientDir.resolve("mods/cool.jar").readText())
        assertEquals("FOO", clientDir.resolve("config/foo.txt").readText())
        assertTrue(Files.exists(clientDir.resolve("config/gone.txt")))
        assertTrue(Files.exists(clientDir.resolve("mods/lib-1.0.jar")))
        assertEquals(recordBefore, clientDir.resolve(PackFileRecord.FILE_NAME).readText())
    }

    /** A version that ships [packs] among its overrides, and the game's options where [options] is given. */
    private fun buildPackOfPacks(packs: Map<String, String>, options: String?): Path {
        val file = Files.createTempFile("test-rp", ".mrpack").also { tempDirs.add(it) }
        ZipOutputStream(Files.newOutputStream(file)).use { zos ->
            fun entry(name: String, text: String) {
                zos.putNextEntry(ZipEntry(name)); zos.write(text.toByteArray()); zos.closeEntry()
            }
            entry("modrinth.index.json", """{"formatVersion":1,"game":"minecraft","versionId":"1","name":"Test Pack","dependencies":{"minecraft":"1.20.1"},"files":[]}""")
            packs.forEach { (name, text) -> entry("overrides/resourcepacks/$name", text) }
            options?.let { entry("overrides/options.txt", it) }
        }
        return file
    }

    private val bothOn = "fov:0.0\nresourcePacks:[\"vanilla\",\"file/a.zip\",\"file/b.zip\"]\n"

    /** Updates from a version that selects both to one with [options], over what the player selected, and gives what is there after. */
    private suspend fun optionsAfter(options: String?): String {
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val packs = mapOf("a.zip" to "A", "b.zip" to "B")
        val instance = installer.install(buildPackOfPacks(packs, bothOn))
        val clientDir = dataDir.resolve("instances").resolve(instance.instanceDirName)
        Files.writeString(clientDir.resolve("options.txt"), "fov:0.5\nresourcePacks:[\"vanilla\"]\n")
        // Twice, since the second goes by what the first one wrote down.
        installer.update(instance, buildPackOfPacks(packs, bothOn))
        installer.update(instance, buildPackOfPacks(packs, options))
        return clientDir.resolve("options.txt").readText()
    }

    @Test
    fun `a version that changes other options leaves the player's selection`() = runTest {
        assertEquals("fov:1.0\nresourcePacks:[\"vanilla\"]\n", optionsAfter(bothOn.replace("fov:0.0", "fov:1.0")))
    }

    @Test
    fun `a version that selects other packs has its own selection`() = runTest {
        val onlyA = "fov:0.0\nresourcePacks:[\"vanilla\",\"file/a.zip\"]\n"
        assertEquals(onlyA, optionsAfter(onlyA))
    }

    /** An author who moves the options into a mod of defaults ships the file no longer. It was deleted with the player's keys in it. */
    @Test
    fun `a version that ships no options any more leaves the player's`() = runTest {
        assertEquals("fov:0.5\nresourcePacks:[\"vanilla\"]\n", optionsAfter(null))
    }

    @Test
    fun `an instance from before the selection was kept keeps the player's and records the version's`() = runTest {
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val instance = installer.install(buildPackOfPacks(mapOf("a.zip" to "A"), "fov:0.0\n"))
        val clientDir = dataDir.resolve("instances").resolve(instance.instanceDirName)
        Files.delete(clientDir.resolve(InstanceState.RESOURCE_PACKS))
        Files.writeString(clientDir.resolve("options.txt"), "resourcePacks:[]\n")

        installer.update(instance, buildPackOfPacks(mapOf("a.zip" to "A"), bothOn))

        assertEquals("fov:0.0\nresourcePacks:[]\n", clientDir.resolve("options.txt").readText())
        assertEquals(listOf("vanilla", "a.zip", "b.zip"), ResourcePackChoice.ofBuild(clientDir))
    }

    /** An installer whose engine serves [archive] at [ARCHIVE_URL], beside the vanilla runtime. */
    private fun urlInstaller(archive: ByteArray, repo: FakeRepository, dataDir: Path): MrpackInstaller {
        val base = engine()
        val provider = HttpClientProvider {
            HttpClient(MockEngine { req ->
                if (req.url.toString() == ARCHIVE_URL) respond(ByteReadChannel(archive), HttpStatusCode.OK)
                else base.config.requestHandlers.first()(this, req)
            })
        }
        val provisioner = RuntimeProvisioner(
            librariesDir = tempDir("libs"), assetsDir = tempDir("assets"), clientProvider = provider,
            transfers = testTransferEngine(provider), json = json,
            loaderRegistry = LoaderRegistry(), osName = "Linux",
            versionManifestUrl = MANIFEST_URL, resourcesBaseUrl = RES_BASE,
        )
        return MrpackInstaller(testTransferEngine(provider), json, fakeJava, provisioner, repo, dataDir)
    }

    /**
     * The index that pins every file's hash travels inside the archive, so an
     * archive taken on trust lets whoever served it pick the files and the hashes
     * they are checked against together.
     */
    @Test
    fun `an archive that does not match its published digest installs nothing`() = runTest {
        val published = Files.readAllBytes(buildMrpack())
        // Installable on its own, so only the digest can stop it.
        val served = Files.readAllBytes(buildMrpack(planted = true))
        val repo = FakeRepository()
        val dataDir = tempDir("data")

        runCatching {
            urlInstaller(served, repo, dataDir).installFromUrl(
                url = ARCHIVE_URL,
                sha1 = sha1(published),
                source = MrpackSource(EngineSources.Modrinth, id = "AABBCCDD", version = "1.0.0"),
            )
        }.onSuccess { error("an archive with the wrong bytes must not install") }

        assertTrue(repo.stored.isEmpty(), "nothing registered")
        assertFalse(Files.exists(dataDir.resolve("instances")), "no instance directory was made")
    }

    @Test
    fun `an archive that matches its published digest installs`() = runTest {
        val bytes = Files.readAllBytes(buildMrpack())
        val repo = FakeRepository()

        val instance = urlInstaller(bytes, repo, tempDir("data")).installFromUrl(
            url = ARCHIVE_URL,
            sha1 = sha1(bytes),
            size = bytes.size.toLong(),
            source = MrpackSource(EngineSources.Modrinth, id = "AABBCCDD", version = "1.0.0"),
        )

        assertEquals("Test Pack", instance.displayName)
        assertTrue(repo.stored.any { it.id == instance.id })
    }

    @Test
    fun `archivePaths names what a version places, and not what it skips`() {
        assertEquals(
            setOf("mods/cool.jar", "config/foo.txt", "options.txt"),
            bareInstaller().archivePaths(buildMrpack()),
            "not the client-unsupported file and not the server override",
        )
    }

    // -- what is the player's ------------------------------------------------

    /** An archive of overrides alone. */
    private fun overridesPack(version: String, vararg entries: Pair<String, String>, files: String = ""): Path {
        val file = Files.createTempFile("test-o", ".mrpack").also { tempDirs.add(it) }
        ZipOutputStream(Files.newOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("modrinth.index.json"))
            zos.write("""{"formatVersion":1,"game":"minecraft","versionId":"$version","name":"Test Pack","dependencies":{"minecraft":"1.20.1"},"files":[$files]}""".toByteArray())
            zos.closeEntry()
            entries.forEach { (path, text) ->
                zos.putNextEntry(ZipEntry("overrides/$path")); zos.write(text.toByteArray()); zos.closeEntry()
            }
        }
        return file
    }

    @Test
    fun `an update leaves the worlds and the servers of the player`() = runTest {
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val installed = installer.install(overridesPack("1", "saves/Hub/level.dat" to "WORLD", "saves/Old/level.dat" to "OLD", "servers.dat" to "S1"))
        val clientDir = dataDir.resolve("instances").resolve(installed.instanceDirName)
        Files.writeString(clientDir.resolve("saves/Hub/level.dat"), "played a while")
        Files.writeString(clientDir.resolve("servers.dat"), "mine and theirs")

        val second = installer.update(installed, overridesPack("2", "saves/Hub/level.dat" to "WORLD 2", "saves/New/level.dat" to "NEW", "servers.dat" to "S2"))

        assertEquals("played a while", clientDir.resolve("saves/Hub/level.dat").readText())
        assertEquals("OLD", clientDir.resolve("saves/Old/level.dat").readText(), "a world the pack stopped shipping stays")
        assertEquals("NEW", clientDir.resolve("saves/New/level.dat").readText())
        assertEquals("mine and theirs", clientDir.resolve("servers.dat").readText())
        assertEquals(setOf("saves/New/level.dat"), PackFileRecord.read(clientDir).keys, "what is the player's is not on record as placed")

        installer.update(second, overridesPack("3", "config/a.txt" to "A"))
        assertEquals("mine and theirs", clientDir.resolve("servers.dat").readText())
        assertEquals("NEW", clientDir.resolve("saves/New/level.dat").readText())
    }

    @Test
    fun `a list of servers nobody touched is brought up to date`() = runTest {
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val installed = installer.install(overridesPack("1", "servers.dat" to "S1"))

        installer.update(installed, overridesPack("2", "servers.dat" to "S2"))

        assertEquals("S2", dataDir.resolve("instances").resolve(installed.instanceDirName).resolve("servers.dat").readText())
    }

    /** A link stands in for a disk that takes two spellings of a name for one file, where this one does not. */
    @Test
    fun `a file renamed by its letters alone is not retired after it was placed`() = runTest {
        val dataDir = tempDir("data")
        val installer = updatableInstaller(dataDir)
        val installed = installer.install(overridesPack("1", "config/a.txt" to "OLD"))
        val clientDir = dataDir.resolve("instances").resolve(installed.instanceDirName)
        if (!Files.exists(clientDir.resolve("Config"))) Files.createSymbolicLink(clientDir.resolve("Config"), clientDir.resolve("config"))

        installer.update(installed, overridesPack("2", "Config/a.txt" to "NEW"))

        assertEquals("NEW", clientDir.resolve("Config/a.txt").readText())
    }

    @Test
    fun `an address that is not https is never asked`() = runTest {
        val entry = """{"path":"mods/cool.jar","hashes":{"sha1":"${sha1(modBytes)}"},"downloads":["http://192.168.0.1/cool.jar"],"fileSize":${modBytes.size}}"""
        served.clear()
        val refused = assertFailsWith<IOException> { updatableInstaller(tempDir("data")).install(overridesPack("1", files = entry)) }
        assertTrue("https" in refused.message.orEmpty(), refused.message)
        assertTrue(served.none { it.startsWith("http://") }, "$served")
    }

    private companion object {
        const val MANIFEST_URL = "https://piston-meta.test/manifest.json"
        const val VERSION_URL = "https://piston-meta.test/1.20.1.json"
        const val ASSET_INDEX_URL = "https://piston-meta.test/assets/8.json"
        const val CLIENT_URL = "https://piston-data.test/client.jar"
        const val RES_BASE = "https://resources.test"
        const val MOD_URL = "https://cdn.test/cool.jar"
        const val BAD_URL = "https://cdn.test/nope.jar"
        const val MOD_V2_URL = "https://cdn.test/cool-v2.jar"
        const val STABLE_URL = "https://cdn.test/stable.jar"
        const val LIB_V1_URL = "https://cdn.test/lib-1.0.jar"
        const val LIB_V2_URL = "https://cdn.test/lib-2.0.jar"
        const val ARCHIVE_URL = "https://cdn.test/pack.mrpack"
    }
}
