package dev.hivens.diagnostics

import kotlin.test.Test
import kotlin.test.assertEquals

class ScrubTest {

    @Test
    fun `every home path inside a text is folded, and nothing that only shares its start`() {
        val trace = "java.nio.file.AccessDeniedException: /home/alice/.local/share/nexira/x.json\n" +
            "\tCaused by: /home/alice-backup/y (copied from /home/alice)\n" +
            "C:\\Users\\alice\\AppData\\nexira"
        assertEquals(
            "java.nio.file.AccessDeniedException: ~/.local/share/nexira/x.json\n" +
                "\tCaused by: /home/alice-backup/y (copied from ~)\n" +
                "C:\\Users\\alice\\AppData\\nexira",
            Scrub.foldHome(trace, "/home/alice/"),
        )
        assertEquals("/home/alice/x", Scrub.foldHome("/home/alice/x", ""))
        assertEquals("/home/Alice/x", Scrub.foldHome("/home/Alice/x", "/home/alice"), "elsewhere case tells two accounts apart")
    }

    @Test
    fun `a Windows home is folded in any case and however its separators are written`() {
        val home = "C:\\Users\\alice"
        assertEquals("~\\AppData\\nexira", Scrub.foldHome("C:\\Users\\alice\\AppData\\nexira", home))
        assertEquals("file:///~/AppData", Scrub.foldHome("file:///C:/Users/alice/AppData", home))
        assertEquals("{\"dir\":\"~\\\\AppData\"}", Scrub.foldHome("{\"dir\":\"C:\\\\Users\\\\alice\\\\AppData\"}", home))
        assertEquals("~\\x", Scrub.foldHome("c:\\users\\Alice\\x", home))
        assertEquals("C:\\Users\\alice2\\x", Scrub.foldHome("C:\\Users\\alice2\\x", home))
    }
}
