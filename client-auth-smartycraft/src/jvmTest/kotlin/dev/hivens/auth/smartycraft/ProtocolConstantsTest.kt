package dev.hivens.auth.smartycraft

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Smoke test over [Protocol], the values the SmartyCraft server requires the launcher to send. A typo or a tidy-up of
 * any of them breaks signing in with no compile-time signal at all.
 *
 * Structural assertions only, format and presence rather than literal strings: the values themselves can drift when
 * upstream changes the protocol, and locking them here would force a test edit on every drift without catching a bug.
 */
class ProtocolConstantsTest {

    @Test
    fun `the default server id is not blank`() {
        assertTrue(Protocol.DEFAULT_SERVER_ID.isNotBlank(), "DEFAULT_SERVER_ID is blank")
    }

    @Test
    fun `the default launcher hash is a lowercase 32-character hex MD5`() {
        val h = Protocol.DEFAULT_LAUNCHER_HASH
        assertEquals(32, h.length, "DEFAULT_LAUNCHER_HASH '$h' is not 32 characters long")
        assertTrue(h.all { it in '0'..'9' || it in 'a'..'f' }, "DEFAULT_LAUNCHER_HASH '$h' is not lowercase hex")
    }

    @Test
    fun `the auth salt is not blank`() {
        // Length and format are not contractual, upstream picked what it picked. Only structural sanity is testable.
        assertTrue(Protocol.AUTH_SALT.isNotBlank(), "AUTH_SALT is blank")
    }

    @Test
    fun `the default jar is not blank and names a jar`() {
        val j = Protocol.DEFAULT_JAR
        assertTrue(j.isNotBlank(), "DEFAULT_JAR is blank")
        assertTrue(j.endsWith(".jar"), "DEFAULT_JAR '$j' does not end with .jar")
    }

    @Test
    fun `the default checksum is the empty string's MD5`() {
        // d41d8cd98f00b204e9800998ecf8427e is MD5(""). The field is required by the server and its content ignored,
        // so the value is locked here: anybody "fixing" it to a real checksum has to decide they mean to.
        assertEquals(
            "d41d8cd98f00b204e9800998ecf8427e",
            Protocol.DEFAULT_CSUM,
            "DEFAULT_CSUM is no longer the empty string's MD5, which the server expects",
        )
    }
}
