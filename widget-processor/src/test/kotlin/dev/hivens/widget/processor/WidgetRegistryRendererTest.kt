package dev.hivens.widget.processor

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The registry the whole widget system resolves through. A wrong one still
 * compiles: the slot renderer gets a null descriptor and falls through to the
 * unknown-widget decorator, which draws nothing in production. So these assert
 * the shape of the emitted source, not just that something was emitted.
 */
class WidgetRegistryRendererTest {

    // Named arguments throughout: the positional form compiled until a field was
    // inserted in the middle of the model, and then failed three arguments later
    // with a type error that says nothing about the cause.
    private fun widget(
        id: String,
        displayName: String = "Display",
        removable: Boolean = true,
        drawsOwnSurface: Boolean = false,
        slots: List<String> = emptyList(),
        openSlots: Boolean = false,
        propsClassFqn: String? = null,
        functionFqn: String = "dev.hivens.ui.widgets.Sample",
        takesInstance: Boolean = true,
        surfaceJson: String? = null,
    ) = WidgetModel(
        id = id,
        displayName = displayName,
        removable = removable,
        drawsOwnSurface = drawsOwnSurface,
        slots = slots,
        openSlots = openSlots,
        propsClassFqn = propsClassFqn,
        functionFqn = functionFqn,
        takesInstance = takesInstance,
        surfaceJson = surfaceJson,
    )

    // --- slots named by the content ---

    @Test
    fun `a widget whose slots its content names says so, and only it`() {
        val open = renderRegistry(listOf(widget("host", openSlots = true)))
        assertContains(open, "override val openSlots: Boolean = true")
        val plain = renderRegistry(listOf(widget("frame", slots = listOf("body"))))
        assertFalse("override val openSlots" in plain, plain)
    }

    // --- the declared default plane ---

    @Test
    fun `a declared plane is emitted, decoded on first read`() {
        val src = renderRegistry(listOf(widget("home.card", surfaceJson = """{"fill":"panel","opacity":0.45}""")))
        assertContains(src, "import dev.hivens.widget.model.SurfaceSpec")
        assertContains(src, "override val defaultSurface: SurfaceSpec? by lazy {")
        // Escaped into a Kotlin literal, not pasted raw: an unescaped quote here
        // would not compile, and the failure would be in generated code.
        assertContains(src, """decodeFromString(SurfaceSpec.serializer(), "{\"fill\":\"panel\",\"opacity\":0.45}")""")
    }

    @Test
    fun `a widget without a plane emits neither the import nor the field`() {
        val src = renderRegistry(listOf(widget("home.card")))
        assertFalse("SurfaceSpec" in src, "an unused import warns on a build that declares no plane")
        assertFalse("defaultSurface" in src, src)
    }

    /**
     * A widget that paints its own plane says so in the descriptor, which is
     * what stops the editor offering a second one around it. The default is
     * silence, so the override appears only where it was declared.
     */
    @Test
    fun `a widget that paints its own plane emits the override`() {
        val own = renderRegistry(listOf(widget("home.music", drawsOwnSurface = true)))
        assertContains(own, "override val drawsOwnSurface: Boolean = true")

        val plain = renderRegistry(listOf(widget("home.card")))
        assertFalse("drawsOwnSurface" in plain, plain)
    }

    // --- duplicate ids ---

    @Test
    fun `a shared id is reported`() {
        val dupes = duplicateIds(
            listOf(
                widget("home.clock", functionFqn = "a.Clock"),
                widget("home.clock", functionFqn = "b.Clock"),
                widget("home.news", functionFqn = "a.News"),
            ),
        )
        assertEquals(setOf("home.clock"), dupes.keys)
        assertEquals(
            listOf("a.Clock", "b.Clock"),
            dupes.getValue("home.clock").map { it.functionFqn },
            "both declarations are carried so each gets a diagnostic",
        )
    }

    @Test
    fun `distinct ids are not reported`() {
        assertTrue(duplicateIds(listOf(widget("a"), widget("b"), widget("c"))).isEmpty())
    }

    @Test
    fun `an empty registry is not a duplicate`() {
        assertTrue(duplicateIds(emptyList()).isEmpty())
    }

    // --- rendered shape ---

    @Test
    fun `every widget gets an entry keyed by its id`() {
        val src = renderRegistry(listOf(widget("home.clock"), widget("home.news")))
        assertContains(src, "put(WidgetKind(\"home.clock\")")
        assertContains(src, "put(WidgetKind(\"home.news\")")
        assertEquals(2, Regex("""^\s{8}put\(""", RegexOption.MULTILINE).findAll(src).count())
    }

    @Test
    fun `the render call targets the annotated function`() {
        val src = renderRegistry(listOf(widget("x", functionFqn = "dev.hivens.ui.widgets.bgsettings.BgTintWidget")))
        assertContains(src, "dev.hivens.ui.widgets.bgsettings.BgTintWidget(instance)")
    }

    @Test
    fun `a widget that takes no instance is called with no argument`() {
        // Passing one to a `fun Name()` would not compile, and the whole point of
        // allowing the shorter signature is that the author never writes a
        // parameter they cannot read.
        val src = renderRegistry(
            listOf(widget("x", functionFqn = "dev.hivens.ui.widgets.bgsettings.BgTintWidget", takesInstance = false)),
        )
        assertContains(src, "dev.hivens.ui.widgets.bgsettings.BgTintWidget()")
        assertFalse(src.contains("BgTintWidget(instance)"))
    }

    @Test
    fun `the descriptor still receives the instance either way`() {
        // Only the call inside Render changes. The override's own signature is
        // the registry's contract with the slot renderer and does not move.
        val bare = renderRegistry(listOf(widget("x", takesInstance = false)))
        val full = renderRegistry(listOf(widget("x", takesInstance = true)))
        val signature = "@Composable override fun Render(instance: WidgetInstance) {"
        assertContains(bare, signature)
        assertContains(full, signature)
    }

    @Test
    fun `both signatures coexist in one registry`() {
        val src = renderRegistry(
            listOf(
                widget("a", functionFqn = "p.Bare", takesInstance = false),
                widget("b", functionFqn = "p.Full", propsClassFqn = "p.Props"),
            ),
        )
        assertContains(src, "p.Bare()")
        assertContains(src, "p.Full(instance)")
    }

    @Test
    fun `removable is carried through verbatim`() {
        assertContains(renderRegistry(listOf(widget("x", removable = false))), "override val removable: Boolean = false")
        assertContains(renderRegistry(listOf(widget("x", removable = true))), "override val removable: Boolean = true")
    }

    @Test
    fun `slots render as SlotId literals, or an empty list`() {
        assertContains(
            renderRegistry(listOf(widget("x", slots = listOf("left", "right")))),
            "listOf(SlotId(\"left\"), SlotId(\"right\"))",
        )
        assertContains(
            renderRegistry(listOf(widget("x", slots = emptyList()))),
            "override val slots: List<SlotId> = emptyList()",
        )
    }

    // --- props branch ---

    @Test
    fun `a propless registry emits no serialization imports`() {
        val src = renderRegistry(listOf(widget("x")))
        assertFalse(src.contains("kotlinx.serialization"), "unused imports would warn on a props-free build")
        assertFalse(src.contains("propsJson"))
        assertFalse(src.contains("propsSerializer"))
    }

    @Test
    fun `a props class contributes its serializer and default baseline`() {
        val src = renderRegistry(listOf(widget("x", propsClassFqn = "dev.hivens.ui.widgets.ClockProps")))
        assertContains(src, "import kotlinx.serialization.KSerializer")
        // Lazy: the palette lists a kind without needing its serializer, and building
        // one loads the props class. A launcher pays for the widgets it draws.
        assertContains(src, "override val propsSerializer: KSerializer<*>? by lazy { dev.hivens.ui.widgets.ClockProps.serializer() }")
        assertContains(src, "override val defaultPropsJson: JsonObject by lazy {")
        assertContains(src, "dev.hivens.ui.widgets.ClockProps.serializer(), dev.hivens.ui.widgets.ClockProps()")
        // encodeDefaults is what makes the baseline carry every field rather
        // than only the ones that differ from their defaults.
        assertContains(src, "encodeDefaults = true")
    }

    @Test
    fun `one props class among many pulls the imports in once`() {
        val src = renderRegistry(
            listOf(widget("a"), widget("b", propsClassFqn = "p.Props"), widget("c")),
        )
        assertEquals(1, Regex("import kotlinx\\.serialization\\.KSerializer").findAll(src).count())
        assertEquals(1, Regex("private val propsJson").findAll(src).count())
    }

    // --- escaping ---

    @Test
    fun `quotes and backslashes in an id survive as literals`() {
        val src = renderRegistry(listOf(widget("""we"ird\id""", displayName = """say "hi"""")))
        assertContains(src, """WidgetKind("we\"ird\\id")""")
        assertContains(src, """override val displayName: String = "say \"hi\""""")
    }

    // --- file frame ---

    @Test
    fun `the file declares the generated package and the registry object`() {
        val src = renderRegistry(listOf(widget("x")))
        assertContains(src, "package $DEFAULT_GENERATED_PACKAGE")
        assertContains(src, "object $DEFAULT_GENERATED_NAME : WidgetRegistry {")
        assertContains(src, "override fun all(): Map<WidgetKind, WidgetDescriptor> = map")
        assertContains(src, "override fun get(kind: WidgetKind): WidgetDescriptor? = map[kind]")
    }

    @Test
    fun `an empty registry still renders a usable object`() {
        val src = renderRegistry(emptyList())
        assertContains(src, "object $DEFAULT_GENERATED_NAME : WidgetRegistry {")
        assertContains(src, "buildMap {")
        assertFalse(src.contains("put("), "nothing to register")
    }

    @Test
    fun `rendering is deterministic for a fixed order`() {
        val widgets = listOf(widget("a"), widget("b", propsClassFqn = "p.P"))
        assertEquals(renderRegistry(widgets), renderRegistry(widgets))
    }

    @Test
    fun `a module can emit its own registry object`() {
        // Two modules both running the processor would otherwise produce the
        // same fully-qualified object; whichever lost the classpath race would
        // take its widgets with it and say nothing.
        val src = renderRegistry(
            listOf(widget("theme.swatch")),
            packageName = "dev.hivens.theme.generated",
            objectName = "ThemeWidgetRegistry",
        )
        assertContains(src, "package dev.hivens.theme.generated")
        assertContains(src, "object ThemeWidgetRegistry : WidgetRegistry {")
    }

    @Test
    fun `the default identity is unchanged`() {
        // The existing module's output has to stay byte-identical: this is a new
        // capability, not a migration.
        val src = renderRegistry(listOf(widget("home.new.clock")))
        assertContains(src, "package dev.hivens.widget.generated")
        assertContains(src, "object GeneratedWidgetRegistry : WidgetRegistry {")
    }

    // ── Declared size ────────────────────────────────────────────────

    @Test
    fun `a widget that says nothing about its size emits nothing about it`() {
        val out = renderRegistry(listOf(widget("a.b")))
        assertFalse(out.contains("WidgetSizing"), "six zeroes is what the interface already defaults to")
        assertFalse(out.contains("import dev.hivens.widget.model.WidgetSizing"))
    }

    @Test
    fun `a declared size is emitted, naming only the axes that were named`() {
        val out = renderRegistry(
            listOf(widget("a.b").copy(sizing = SizingArgs(prefWidth = 200, prefHeight = 230))),
        )
        assertTrue(out.contains("import dev.hivens.widget.model.WidgetSizing"))
        assertTrue(
            out.contains("override val sizing: WidgetSizing = WidgetSizing(prefWidth = 200, prefHeight = 230)"),
            out,
        )
    }

    @Test
    fun `one axis declared leaves the other silent rather than zeroed`() {
        val out = renderRegistry(listOf(widget("a.b").copy(sizing = SizingArgs(minWidth = 96, maxWidth = 420))))
        assertTrue(out.contains("WidgetSizing(minWidth = 96, maxWidth = 420)"), out)
    }

    @Test
    fun `the import appears once for a build where only some widgets declare`() {
        val out = renderRegistry(
            listOf(widget("a.b"), widget("c.d").copy(sizing = SizingArgs(prefWidth = 10))),
        )
        assertEquals(1, out.lines().count { it == "import dev.hivens.widget.model.WidgetSizing" })
    }

    // ── What the processor refuses ───────────────────────────────────

    @Test
    fun `a size in order passes`() {
        assertNull(WidgetValidator.sizingFault(SizingArgs()))
        assertNull(
            WidgetValidator.sizingFault(
                SizingArgs(
                    minWidth = 80, prefWidth = 200, maxWidth = 800,
                    minHeight = 92, prefHeight = 230, maxHeight = 920,
                ),
            ),
        )
        assertNull(
            WidgetValidator.sizingFault(SizingArgs(minHeight = 92, maxHeight = 920)),
            "bounds on one axis alone are in order, because a bound is per axis",
        )
    }

    @Test
    fun `a size out of order is named, because the author is right here`() {
        assertNotNull(WidgetValidator.sizingFault(SizingArgs(minWidth = 400, maxWidth = 100)))
        assertNotNull(WidgetValidator.sizingFault(SizingArgs(minWidth = 200, prefWidth = 100)))
        assertNotNull(WidgetValidator.sizingFault(SizingArgs(prefWidth = 900, maxWidth = 800)))
        assertNotNull(WidgetValidator.sizingFault(SizingArgs(minHeight = -1)))
    }

    @Test
    fun `a bound with nothing on the other side is not a contradiction`() {
        // Declaring only a floor, or only a ceiling, is the common case.
        assertNull(WidgetValidator.sizingFault(SizingArgs(minWidth = 400)))
        assertNull(WidgetValidator.sizingFault(SizingArgs(maxWidth = 400)))
    }

    @Test
    fun `a preferred size is a shape, so half of one is refused`() {
        // Three readers ask for both axes before they will use it, and on an
        // AdaptiveWidget half of one is worse than none: the widget falls through
        // to filling whatever slot it lands in.
        assertNotNull(WidgetValidator.sizingFault(SizingArgs(prefWidth = 400)))
        assertNotNull(WidgetValidator.sizingFault(SizingArgs(prefHeight = 400)))
        assertNull(WidgetValidator.sizingFault(SizingArgs(prefWidth = 400, prefHeight = 300)))
    }
}

/** A declared arrival reaches the descriptor, and a mistyped one never builds. */
class WidgetEntranceDeclarationTest {

    private fun widget(id: String, enter: String?) = WidgetModel(
        id = id,
        displayName = "Display",
        removable = true,
        drawsOwnSurface = false,
        slots = emptyList(),
        propsClassFqn = null,
        functionFqn = "dev.hivens.ui.widgets.Sample",
        enter = enter,
    )

    @Test
    fun `a declared arrival is emitted as the constant it names`() {
        val src = renderRegistry(listOf(widget("home.card", enter = "Rise")))
        assertContains(src, "import dev.hivens.widget.model.Entrance")
        assertContains(src, "override val defaultEntrance: Entrance? = Entrance.Rise")
    }

    @Test
    fun `a widget that declares none emits neither the import nor the field`() {
        val src = renderRegistry(listOf(widget("home.card", enter = null)))
        assertFalse("Entrance" in src, src)
    }

    @Test
    fun `an unknown character is a build error that lists the known ones`() {
        assertNull(WidgetValidator.entranceFault(""))
        assertNull(WidgetValidator.entranceFault("settle"))
        val fault = assertNotNull(WidgetValidator.entranceFault("spiral"))
        assertContains(fault, "spiral")
        assertContains(fault, "none, fade, rise, settle")
    }

    @Test
    fun `an annotation value with a dollar or a line break stays inside its literal`() {
        assertEquals("a\\${'$'}b\\nc\\\"d\\\\e", "a${'$'}b\nc\"d\\e".kotlinEscape())
    }
}

/** What a widget reads reaches the descriptor, and a malformed list never builds. */
class WidgetNeedsDeclarationTest {

    private fun widget(id: String, needs: List<String>) = WidgetModel(
        id = id,
        displayName = "Display",
        removable = true,
        drawsOwnSurface = false,
        slots = emptyList(),
        propsClassFqn = null,
        functionFqn = "dev.hivens.ui.widgets.Sample",
        needs = needs,
    )

    @Test
    fun `declared needs are emitted in their order`() {
        val src = renderRegistry(listOf(widget("nav.entry", needs = listOf("nav.state", "nav.switch"))))
        assertContains(src, """override val needs: List<String> = listOf("nav.state", "nav.switch")""")
    }

    @Test
    fun `a widget that needs nothing emits nothing about it`() {
        val src = renderRegistry(listOf(widget("home.clock", needs = emptyList())))
        assertFalse("needs" in src, src)
    }

    @Test
    fun `an id is escaped into its literal`() {
        val src = renderRegistry(listOf(widget("x", needs = listOf("a\"b"))))
        assertContains(src, """listOf("a\"b")""")
    }

    @Test
    fun `distinct non-blank ids pass`() {
        assertNull(WidgetValidator.needsFault(emptyList()))
        assertNull(WidgetValidator.needsFault(listOf("nav.state", "app.state", "nav.open")))
    }

    @Test
    fun `a blank id is refused, because it names no key and keeps the widget off every surface`() {
        assertNotNull(WidgetValidator.needsFault(listOf("nav.state", "")))
        assertNotNull(WidgetValidator.needsFault(listOf("  ")))
    }

    @Test
    fun `an id listed twice is refused and named`() {
        val fault = assertNotNull(WidgetValidator.needsFault(listOf("nav.state", "app.state", "nav.state")))
        assertContains(fault, "'nav.state'")
        assertFalse("app.state" in fault, fault)
    }
}

/** The source a widget is shown under reaches the descriptor, and a malformed one never builds. */
class WidgetShownWhenDeclarationTest {

    private fun widget(id: String, shownWhen: String?) = WidgetModel(
        id = id,
        displayName = "Display",
        removable = true,
        drawsOwnSurface = false,
        slots = emptyList(),
        propsClassFqn = null,
        functionFqn = "dev.hivens.ui.widgets.Sample",
        shownWhen = shownWhen,
    )

    @Test
    fun `a declared condition is emitted as the id it names`() {
        val src = renderRegistry(listOf(widget("theme.daynight", shownWhen = "theme.nx.drawing")))
        assertContains(src, """override val shownWhen: String? = "theme.nx.drawing"""")
    }

    @Test
    fun `a widget shown everywhere emits nothing about it`() {
        val src = renderRegistry(listOf(widget("home.clock", shownWhen = null)))
        assertFalse("shownWhen" in src, src)
    }

    @Test
    fun `the id is escaped into its literal`() {
        val src = renderRegistry(listOf(widget("x", shownWhen = "a\"b${'$'}c")))
        assertContains(src, """override val shownWhen: String? = "a\"b\${'$'}c"""")
    }

    @Test
    fun `no condition and a named one pass`() {
        assertNull(WidgetValidator.shownWhenFault("", emptyList()))
        assertNull(WidgetValidator.shownWhenFault("theme.nx.drawing", listOf("theme.active")))
    }

    @Test
    fun `a blank condition is refused, because it names no key and hides the widget everywhere`() {
        assertNotNull(WidgetValidator.shownWhenFault("  ", emptyList()))
    }

    @Test
    fun `a condition also listed as a need is refused and named`() {
        val fault = assertNotNull(WidgetValidator.shownWhenFault("theme.nx.drawing", listOf("theme.active", "theme.nx.drawing")))
        assertContains(fault, "'theme.nx.drawing'")
    }
}

/** The page keys a container hands reach the descriptor, and a list that cannot hold never builds. */
class WidgetHandsDeclarationTest {

    private fun widget(id: String, hands: List<String>) = WidgetModel(
        id = id,
        displayName = "Display",
        removable = true,
        drawsOwnSurface = false,
        slots = listOf("body"),
        propsClassFqn = null,
        functionFqn = "dev.hivens.ui.widgets.Sample",
        hands = hands,
    )

    @Test
    fun `the handed keys are emitted in their order`() {
        val src = renderRegistry(listOf(widget("screen.about", hands = listOf("about.update", "about.update.open"))))
        assertContains(src, """override val hands: List<String> = listOf("about.update", "about.update.open")""")
    }

    @Test
    fun `a container that hands nothing emits nothing about it`() {
        val src = renderRegistry(listOf(widget("screen.home", hands = emptyList())))
        assertFalse("hands" in src, src)
    }

    @Test
    fun `distinct non-blank keys on a container pass`() {
        assertNull(WidgetValidator.handsFault(emptyList(), emptyList()))
        assertNull(WidgetValidator.handsFault(listOf("project.page"), listOf("body")))
    }

    @Test
    fun `a widget with no slots has nowhere to hand a key`() {
        assertContains(assertNotNull(WidgetValidator.handsFault(listOf("project.page"), emptyList())), "no slots")
    }

    @Test
    fun `a widget whose slots its content names hands keys to them`() {
        assertNull(WidgetValidator.handsFault(listOf("project.page"), emptyList(), openSlots = true))
    }

    @Test
    fun `a blank key and a repeated one are refused`() {
        assertNotNull(WidgetValidator.handsFault(listOf(" "), listOf("body")))
        assertContains(assertNotNull(WidgetValidator.handsFault(listOf("a", "a"), listOf("body"))), "'a'")
    }
}
