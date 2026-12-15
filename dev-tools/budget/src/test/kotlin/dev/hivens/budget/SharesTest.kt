package dev.hivens.budget

import kotlin.test.Test
import kotlin.test.assertEquals

class SharesTest {
    private val loaded = """
        [0.010s][info][class,load] java.lang.Object source: shared objects file
        [0.020s][info][class,load] java.sql.Date source: jrt:/java.sql
        [0.500s][info][class,load] dev.hivens.mottie.MainKt source: file:/x/launcher/modules/000-mottie.jar
        [0.510s][info][class,load] dev.hivens.mottie.Look source: file:/x/launcher/modules/000-mottie.jar
        [0.520s][info][class,load] dev.hivens.mottie.MainKt$${'$'}Lambda/0x00007f01 source: dev.hivens.mottie.MainKt
        [0.530s][info][class,load] okio.Buffer source: file:/x/launcher/modules/041-okio-jvm-3.9.jar
        [0.540s][info][class,load] jdk.proxy1.${'$'}Proxy7 source: __ClassLoader::defineClass__
    """.trimIndent().lineSequence()

    private val histogram = """
         num     #instances         #bytes  class name (module)
        -------------------------------------------------------
           1:          1000          50000  [B (java.base@25)
           2:            10           4000  [Ldev.hivens.mottie.Look;
           3:            10           2000  dev.hivens.mottie.Look
           4:             1            100  okio.Buffer
           5:             1             16  dev.hivens.mottie.MainKt$${'$'}Lambda/0x00007f01
           6:            20            480  java.lang.String (java.base@25)
        Total          1042          56596
    """.trimIndent().lineSequence()

    private val shares = shares(loaded, histogram).associateBy { it.module }

    @Test
    fun `a module has its classes, its lambdas and its arrays`() =
        assertEquals(Share("mottie.jar", classes = 3, heap = 6016), shares["mottie.jar"])

    @Test
    fun `a library is a share of its own`() = assertEquals(Share("okio-jvm-3.9.jar", 1, 100), shares["okio-jvm-3.9.jar"])

    @Test
    fun `numbers and text are nobody's`() = assertEquals(Share(PRIMITIVES, 0, 50480), shares[PRIMITIVES])

    @Test
    fun `the JDK and what was made while running are told apart`() {
        assertEquals(2, shares.getValue(JDK).classes)
        assertEquals(1, shares.getValue(GENERATED).classes)
    }
}
