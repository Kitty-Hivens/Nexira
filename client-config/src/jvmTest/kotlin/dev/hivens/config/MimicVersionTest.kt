package dev.hivens.config

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [MimicVersion], which the server requires the launcher to send and which a person may override.
 *
 * Structural assertions only, no literal values: the version drifts legitimately when upstream bumps, and pinning the
 * string here would force a test edit on every bump without catching anything.
 */
class MimicVersionTest {

    @Test
    fun `the shipped default is a non-blank semantic-versionish string`() {
        val v = MimicVersion.DEFAULT
        assertTrue(v.isNotBlank(), "the default is blank")
        assertTrue(
            v.matches(Regex("""\d+\.\d+(\.\d+)?(-.+)?""")),
            "the default '$v' does not look like a semver-ish string",
        )
    }

    @Test
    @OptIn(ExperimentalProtocolOverride::class)
    fun `a runtime override switches what is presented`() {
        val original = System.getProperty(MimicVersion.SYSTEM_PROPERTY)
        try {
            System.clearProperty(MimicVersion.SYSTEM_PROPERTY)
            assertEquals(MimicVersion.DEFAULT, MimicVersion.CURRENT, "without an override it is the shipped default")
            System.setProperty(MimicVersion.SYSTEM_PROPERTY, "9.9.9-test")
            assertEquals("9.9.9-test", MimicVersion.CURRENT, "the system property takes precedence")
        } finally {
            if (original != null) System.setProperty(MimicVersion.SYSTEM_PROPERTY, original)
            else System.clearProperty(MimicVersion.SYSTEM_PROPERTY)
        }
    }

    // The override reaches a User-Agent header (RFC 7230 token chars), a JVM system property and the spawned game's
    // argv. The setter rejects a value holding anything outside ALLOWED_CHARS by clearing the override, which is what
    // protects a cold start from a hand-edited persistence file feeding non-ASCII into the network stack.
    //
    // The report that produced the rule:
    //   "Ошибка авторизации (оффлайн?): Network Error: Unexpected char 0x44b
    //    at 15 in User-Agent value: SMARTYlauncher/ывф"

    @OptIn(ExperimentalProtocolOverride::class)
    @Test
    fun `setting a Cyrillic version clears the override`() {
        val original = System.getProperty(MimicVersion.SYSTEM_PROPERTY)
        try {
            System.setProperty(MimicVersion.SYSTEM_PROPERTY, "placeholder-cleared")

            MimicVersion.set("ывф")

            assertEquals(
                null,
                System.getProperty(MimicVersion.SYSTEM_PROPERTY),
                "Cyrillic input must clear the override, a User-Agent and a JVM property would both reject it",
            )
            assertEquals(MimicVersion.DEFAULT, MimicVersion.CURRENT, "and the read falls back to the shipped default")
        } finally {
            if (original != null) System.setProperty(MimicVersion.SYSTEM_PROPERTY, original)
            else System.clearProperty(MimicVersion.SYSTEM_PROPERTY)
        }
    }

    @OptIn(ExperimentalProtocolOverride::class)
    @Test
    fun `an ordinary version string is taken verbatim`() {
        val original = System.getProperty(MimicVersion.SYSTEM_PROPERTY)
        try {
            for (candidate in listOf("3.6.5", "2.4.10b", "1.0.0-rc1", "9.9.9-test", "100", "a.b.c")) {
                MimicVersion.set(candidate)
                assertEquals(
                    candidate,
                    System.getProperty(MimicVersion.SYSTEM_PROPERTY),
                    "the ASCII version '$candidate' should pass through unchanged",
                )
            }
        } finally {
            if (original != null) System.setProperty(MimicVersion.SYSTEM_PROPERTY, original)
            else System.clearProperty(MimicVersion.SYSTEM_PROPERTY)
        }
    }

    @OptIn(ExperimentalProtocolOverride::class)
    @Test
    fun `one bad character rejects the whole string`() {
        val original = System.getProperty(MimicVersion.SYSTEM_PROPERTY)
        try {
            System.setProperty(MimicVersion.SYSTEM_PROPERTY, "placeholder-cleared")

            MimicVersion.set("3.6.5ы")

            assertEquals(
                null,
                System.getProperty(MimicVersion.SYSTEM_PROPERTY),
                "a single non-ASCII character anywhere must reject the whole value",
            )
        } finally {
            if (original != null) System.setProperty(MimicVersion.SYSTEM_PROPERTY, original)
            else System.clearProperty(MimicVersion.SYSTEM_PROPERTY)
        }
    }

    @OptIn(ExperimentalProtocolOverride::class)
    @Test
    fun `null or blank clears the override`() {
        val original = System.getProperty(MimicVersion.SYSTEM_PROPERTY)
        try {
            for (candidate in listOf<String?>(null, "", "   ", "\t")) {
                System.setProperty(MimicVersion.SYSTEM_PROPERTY, "placeholder-cleared")
                MimicVersion.set(candidate)
                assertEquals(
                    null,
                    System.getProperty(MimicVersion.SYSTEM_PROPERTY),
                    "null or blank input '$candidate' must clear the override",
                )
            }
        } finally {
            if (original != null) System.setProperty(MimicVersion.SYSTEM_PROPERTY, original)
            else System.clearProperty(MimicVersion.SYSTEM_PROPERTY)
        }
    }

    @OptIn(ExperimentalProtocolOverride::class)
    @Test
    fun `the allowed set covers ASCII letters, digits and version separators`() {
        val chars = MimicVersion.ALLOWED_CHARS
        assertTrue(('A'..'Z').all { it in chars }, "uppercase A-Z missing from the allowed set")
        assertTrue(('a'..'z').all { it in chars }, "lowercase a-z missing from the allowed set")
        assertTrue(('0'..'9').all { it in chars }, "digits 0-9 missing from the allowed set")
        for (sep in listOf('.', '-', '_')) {
            assertTrue(sep in chars, "the version separator '$sep' is missing from the allowed set")
        }
        for (rejected in listOf('ы', ' ', '\t', '\n', '/', '\\', '"', '​' /* zero-width space */)) {
            assertTrue(rejected !in chars, "the character '$rejected' must NOT be in the allowed set")
        }
    }
}
