package dev.hivens.source.mirror.wire

import dev.hivens.packs.api.PackBuild
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A build as the mirror's listing writes it, as this client stores it back, and as any source's build reads. */
class SmrtBuildWireTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = false }

    @Test
    fun `the listing's runtime fields are read, the loader out of its object`() {
        val listing = json.decodeFromString<SmrtManifestVersions>(
            """
            {"latest":"0.2.1","builds":[{"version_number":"0.2.1","version_type":"beta",
              "date_published":"2026-10-01T10:00:00Z","minecraft_version":"1.21.1",
              "loader":{"name":"neoforge","version":"21.1.200"},"size_bytes":734003200,
              "mods_count":212,"assets_count":4}]}
            """.trimIndent(),
        )
        val b = listing.builds.single()
        assertEquals("1.21.1", b.minecraftVersion)
        assertEquals("neoforge", b.loaderName)
        assertEquals(734003200L, b.sizeBytes)
        assertEquals(212, b.modsCount)
    }

    @Test
    fun `a stored copy round-trips through the bare name`() {
        val b = SmrtBuild(versionNumber = "1", minecraftVersion = "1.12.2", loaderName = "cleanroom", sizeBytes = 10)
        assertEquals(b, json.decodeFromString<SmrtBuild>(json.encodeToString(SmrtBuild.serializer(), b)))
    }

    @Test
    fun `a build that names no runtime reads as unknown`() {
        val b = json.decodeFromString<SmrtBuild>("""{"version_number":"1","loader":{}}""")
        assertNull(b.loaderName)
        assertNull(b.minecraftVersion)
    }

    @Test
    fun `a mirror build reads as a build of any source, its label the identity and its notes in the reader's language`() {
        val wire = SmrtBuild(
            versionNumber = "0.2.1",
            versionType = "beta",
            datePublished = "2026-10-01T10:00:00Z",
            fingerprint = "f",
            changelog = "ru notes",
            changelogI18n = mapOf("en" to "en notes"),
            modsCount = 212,
            assetsCount = 4,
            minecraftVersion = "1.21.1",
            loaderName = "neoforge",
            sizeBytes = 10,
        )
        assertEquals(
            PackBuild(
                versionNumber = "0.2.1",
                versionType = "beta",
                datePublished = "2026-10-01T10:00:00Z",
                fingerprint = "f",
                changelog = "en notes",
                modsCount = 212,
                assetsCount = 4,
                minecraftVersion = "1.21.1",
                loaderName = "neoforge",
                sizeBytes = 10,
            ),
            wire.toPackBuild(listOf("en")),
        )
        assertEquals("0.2.1", wire.toPackBuild().key)
    }
}
