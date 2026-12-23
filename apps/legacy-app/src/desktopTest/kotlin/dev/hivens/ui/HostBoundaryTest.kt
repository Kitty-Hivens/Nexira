package dev.hivens.ui

import dev.hivens.ui.theme.NxColor
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The host joins the themes module, the language module and the look manager through their keys and
 * their APIs, and names nothing of how any is made: no class of theirs, no file in their packages, and
 * no engine of the launcher's own words of its own. Of the look it names the manager's API and nothing
 * else, no axis and no provider, which are the manager's business. The one place each module is named,
 * the look's axes and packs among them, is where the build lists the modules compiled into it, by its
 * CompiledModule, the way every compiled module is listed there. The launcher's own words are made into an engine
 * only on the floors below, the surfaces that have to speak when no module answers. No window is drawn with the themes module's keys: what of them the host
 * still names is listed file by file, with what takes it out.
 *
 * Read as text, since an import the compiler drops leaves no trace in what it builds. The text is read
 * the way the compiler would join it: names in backticks without them, dots spaced or not, and string
 * literals put together with a plus as one string, so a name spelled out for reflection is seen too.
 */
class HostBoundaryTest {

    private val roots = listOf("commonMain", "jvmSharedMain", "desktopMain", "androidMain").map { File("src/$it/kotlin") }

    /** Where the build lists the modules compiled into it. */
    private val listing = "dev/hivens/ui/widgets/modules/CompiledModules.kt"

    /** What the listing may name of these modules: each one's CompiledModule, and nothing else of any. */
    private val registrations = setOf(
        "import dev.hivens.themes.ThemesModule",
        "import dev.hivens.i18n.I18nModule",
        "import dev.hivens.look.manager.LookManagerModule",
        "import dev.hivens.look.colour.ColourModule",
        "import dev.hivens.look.packs.LookPacksModule",
        "import dev.hivens.look.colour.nx.controls.ColourNxControls",
        "import dev.hivens.look.motion.MotionModule",
        "import dev.hivens.look.motion.nx.MotionNxModule",
        "import dev.hivens.look.motion.nx.controls.MotionNxControls",
        "import dev.hivens.look.shape.ShapeModule",
        "import dev.hivens.look.shape.nx.ShapeNxModule",
        "import dev.hivens.look.shape.rounded.ShapeRoundedModule",
        "import dev.hivens.look.stroke.StrokeModule",
        "import dev.hivens.look.stroke.nx.StrokeNxModule",
        "import dev.hivens.look.surface.SurfaceModule",
        "import dev.hivens.look.surface.nx.SurfaceNxModule",
        "import dev.hivens.look.timing.TimingModule",
        "import dev.hivens.look.timing.nx.TimingNxModule",
        "import dev.hivens.look.feedback.FeedbackModule",
        "import dev.hivens.look.feedback.nx.FeedbackNxModule",
        "import dev.hivens.look.type.TypeModule",
        "import dev.hivens.look.type.nx.TypeNxModule",
        "import dev.hivens.look.icon.IconModule",
        "import dev.hivens.look.icon.google.rounded.IconGoogleRoundedModule",
        "import dev.hivens.look.cursor.CursorModule",
        "import dev.hivens.look.cursor.system.CursorSystemModule",
        "import dev.hivens.look.cursor.nx.CursorNxModule",
        "import dev.hivens.look.sound.SoundModule",
        "import dev.hivens.look.sound.pixel.SoundPixelModule",
    )

    /**
     * The surfaces that may make an engine of the launcher's own words themselves, each with the one expression
     * it may make it by.
     *
     * Both are floors in the same sense: they are drawn where the modules are not there to be asked. Recovery is
     * under every module, and the crash notice runs when the windowing system itself would not start, so there is
     * no language module to answer and no service to ask. Everything else reads its words through the key.
     */
    private val floors: Map<String, String> = mapOf(
        "dev/hivens/ui/RecoveryScreen.kt" to "NexiraStrings.translator(Locale.getDefault().language)",
        "dev/hivens/ui/diag/CrashNotice.kt" to "NexiraStrings.translator(language(dataDir))",
    )

    /**
     * The host sources that still name the themes module's keys or inputs, each with what it names and
     * what takes it out. Nothing here is read to draw: every window draws in the look the manager
     * answers, the module reads the system's colour scheme itself, and a first start's values are each
     * settings domain's own. What is left is the one input the host feeds it. The controls of the nx
     * colour provider are a module of their own, which the host draws by widget kind in the slots it
     * leaves for them.
     */
    private val themesAllowances: Map<String, Set<String>> = mapOf(
        // The tone of the wallpaper, told by the backdrop widget until the background is a widget module of its own.
        "dev/hivens/ui/widgets/backdrop/WallpaperBackdropWidget.kt" to setOf("ThemesKeys.TellWallpaper"),
    )

    /** Every name of the themes module's keys and inputs [line] holds, a key by its member where it names one. */
    private fun themesNames(line: String): Set<String> =
        if (line.trimStart().startsWith("*") || line.trimStart().startsWith("//") || line.trimStart().startsWith("import ")) {
            emptySet()
        } else {
            THEMES.findAll(line).map { it.value }.toSet()
        }

    /** Every line of [text] that names what the host may not, with why, as `path:line: why: text`. */
    private fun findings(path: String, text: String): List<String> = text.lines().mapIndexedNotNull { index, raw ->
        val line = joined(raw)
        val why = when {
            PACKAGE.containsMatchIn(line) -> "a file in a module's own package"
            (IMPLEMENTATION.containsMatchIn(line) || LOOK.containsMatchIn(line)) && !(path == listing && line.trim() in registrations) ->
                "a name of a module that is not in its API"
            OWN_ENGINE.containsMatchIn(line) && floors[path]?.let { it in line } != true -> "an engine of the launcher's own words"
            OWN_WORDS_SCOPE.containsMatchIn(line) -> "the launcher's own words as a scope, where an engine is made unseen"
            (themesNames(line) - themesAllowances[path].orEmpty()).isNotEmpty() -> "a key or an input of the themes module, which the host does not draw with"
            else -> return@mapIndexedNotNull null
        }
        "$path:${index + 1}: $why: ${raw.trim()}"
    }

    /** [raw] as the compiler joins it: no backticks, no space around a dot, adjacent string literals as one. */
    private fun joined(raw: String): String = raw
        .replace("`", "")
        .replace(Regex("""\s*\.\s*"""), ".")
        .replace(Regex(""""\s*\+\s*""""), "")

    private fun sources(): List<Pair<String, String>> = roots.filter { it.isDirectory }.flatMap { root ->
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.map { it.relativeTo(root).invariantSeparatorsPath to it.readText() }.toList()
    }

    @Test
    fun `the host's sources are where this test reads them`() {
        assertTrue(File("src/jvmSharedMain/kotlin", listing).isFile, "expected the shared sources under ${File("src").absolutePath}: this test reads them as text")
    }

    @Test
    fun `no host source names a class of the themes or the language module or of the look, or makes the launcher's words itself`() {
        val found = sources().flatMap { (path, text) -> findings(path, text) }
        assertEquals(emptyList(), found, "the host reaches these modules through their keys and APIs only")
    }

    @Test
    fun `the build lists the modules where it lists every compiled module, and the floors keep theirs`() {
        val all = sources().toMap()
        val listed = all.getValue(listing).lines().map { it.trim() }.toSet()
        assertEquals(registrations, registrations.filter { it in listed }.toSet(), "the exception above names registrations that are gone")
        floors.forEach { (path, engine) ->
            val text = assertNotNull(all[path], "the floors name $path, which is gone")
            assertTrue(engine in text, "the floor for $path names an expression that is gone")
        }
    }

    @Test
    fun `the themes module's keys and inputs are named only where the plan still has them, and no window draws with them`() {
        val all = sources().toMap()
        themesAllowances.forEach { (path, names) ->
            val text = assertNotNull(all[path], "the allowance names $path, which is gone")
            val named = text.lines().flatMap(::themesNames).toSet()
            assertEquals(names, named, "the allowance for $path names what it no longer uses, or misses what it does")
        }
        val layout = assertNotNull(all["dev/hivens/ui/AppLayout.kt"], "AppLayout is gone")
        assertTrue(layout.lines().flatMap(::themesNames).isEmpty(), "AppLayout names a key of the themes module, whose controls are a module of their own")
        val drawing = listOf("ThemesKeys.Active", "ThemesKeys.Dark", "ThemesKeys.ACTIVE_ID", "ThemesKeys.DARK_ID")
        val shells = listOf("dev/hivens/ui/AppShell.kt", "dev/hivens/ui/AndroidShell.kt", "dev/hivens/ui/ShellHost.kt", "dev/hivens/ui/ShellLook.kt", "dev/hivens/ui/host/OpenedWindows.kt", "dev/hivens/ui/LookValues.kt")
        shells.forEach { path ->
            val text = assertNotNull(all[path], "$path is gone")
            drawing.forEach { name -> assertTrue(name !in text, "$path names $name, which the windows no longer draw with") }
        }
        assertEquals(1, findings("dev/hivens/ui/Somewhere.kt", "val dark = app.read(ThemesKeys.Dark)").size)
        assertEquals(1, findings("dev/hivens/ui/AppShell.kt", "val dark = app.read(ThemesKeys.Dark)").size, "a shell may not read the dark flag")
        assertEquals(1, findings("dev/hivens/ui/AppShell.kt", "val mode = app.readOrNull(ThemesKeys.Mode)").size, "nor the mode, which the module follows the system by itself")
        assertEquals(1, findings("dev/hivens/ui/AndroidShell.kt", "inputs?.systemScheme(SystemScheme(readable = true, dark = dark))").size, "nor tell the module the system's scheme")
        assertEquals(1, findings("dev/hivens/ui/bootstrap/FirstRunDefaults.kt", "themeMode = ThemeMode.Manual.name").size, "nor name a first start's mode")
        assertEquals(emptyList(), findings("dev/hivens/ui/widgets/backdrop/WallpaperBackdropWidget.kt", "val tell = rememberScopedCommand(ThemesKeys.TellWallpaper)"))
        assertEquals(emptyList(), findings("dev/hivens/ui/Somewhere.kt", " * the keys are in `dev.hivens.themes.api.ThemesKeys`"), "a comment naming the keys is not a read")
    }

    @Test
    fun `no host source reads the person's reduce motion, which is the motion provider's own setting`() {
        val found = sources().flatMap { (path, text) ->
            text.lines().mapIndexedNotNull { index, line -> "$path:${index + 1}: ${line.trim()}".takeIf { REDUCE_MOTION.containsMatchIn(line) } }
        }
        assertEquals(emptyList(), found, "the host draws movement as the look answers it")
    }

    @Test
    fun `every way of naming a module's insides is seen`() {
        val holes = mapOf(
            "a wildcard import" to "import dev.hivens.themes.*",
            "an import of a class" to "import dev.hivens.i18n.I18nEngine",
            "an import under another name" to "import dev.hivens.themes.ThemeManager as Manager",
            "a name in backticks" to "val m = `hivens`.`themes`.`ThemeManager`::class",
            "a name spaced around its dots" to "val m = hivens . themes . ThemeManager::class",
            "a name put together for reflection" to """Class.forName("dev.hivens." + "themes.ThemeManager")""",
            "a name put together on more pluses" to """Class.forName("dev.hivens.i18n" + "." + "I18nEngine")""",
            "a file in the module's package" to "package dev.hivens.themes",
            "a file in its API's package" to "package dev.hivens.i18n.api",
            "an engine taken by reference" to "val make = NexiraStrings::engine",
            "an engine called" to "NexiraStrings.engine(dir, \"en\")",
            "an engine member imported" to "import dev.hivens.ui.i18n.NexiraStrings.translator",
            "the words object as a scope" to "with(NexiraStrings) { engine(dir, \"en\") }",
            "the words object run as a receiver" to "NexiraStrings.run { shipped(\"en\") }",
            "the words object imported under another name" to "import dev.hivens.ui.i18n.NexiraStrings as Words",
            "the look manager's class" to "import dev.hivens.look.manager.LookManager",
            "a look provider's package" to "import dev.hivens.look.colour.nx.NxColourProvider",
            "an axis contract the host does not read" to "import dev.hivens.look.colour.api.Colour",
            "a wildcard over the look" to "import dev.hivens.look.*",
            "a look name put together for reflection" to """Class.forName("dev.hivens.look." + "manager.LookManager")""",
            "a file in the look manager's API package" to "package dev.hivens.look.manager.api",
            "a class of the colour provider's controls" to "import dev.hivens.look.colour.nx.controls.DayNightWidgetKt",
            "a widget of the controls called by name" to "dev.hivens.look.colour.nx.controls.ThemePickerGridWidget()",
        )
        holes.forEach { (what, line) ->
            assertEquals(1, findings("dev/hivens/ui/Somewhere.kt", line).size, "$what is not seen: $line")
        }
        val allowed = listOf(
            "import dev.hivens.themes.api.ThemesKeys",
            "val dark = NxColor.dark",
            "import dev.hivens.i18n.api.I18nKeys",
            "val s = nexiraStrings()",
            "val n = NexiraStrings.NAMESPACE",
            "import dev.hivens.ui.i18n.NexiraStrings",
            "import dev.hivens.look.manager.api.LookKeys",
            "val p = dev.hivens.look.manager.api.LookProvision.NONE",
        )
        allowed.forEach { line -> assertEquals(emptyList(), findings("dev/hivens/ui/Somewhere.kt", line), "$line is the API, and not refused") }
        assertEquals(emptyList(), findings(listing, "import dev.hivens.themes.ThemesModule"))
        assertEquals(1, findings(listing, "import dev.hivens.themes.ThemeManager").size, "the listing names the CompiledModule only")
        assertEquals(emptyList(), findings(listing, "import dev.hivens.look.manager.LookManagerModule"))
        assertEquals(1, findings(listing, "import dev.hivens.look.manager.LookManager").size, "the listing names the manager's CompiledModule only")
        assertEquals(emptyList(), findings(listing, "import dev.hivens.look.colour.ColourModule"))
        assertEquals(1, findings(listing, "import dev.hivens.look.colour.api.Colour").size, "the listing names the colour axis's CompiledModule only, not the axis")
        assertEquals(emptyList(), findings(listing, "import dev.hivens.look.colour.nx.controls.ColourNxControls"))
        assertEquals(1, findings(listing, "import dev.hivens.look.colour.nx.controls.ThemePickerGridWidget").size, "the listing names the controls' CompiledModule only")
        floors.forEach { (path, engine) -> assertEquals(emptyList(), findings(path, "    boot[I18nKeys.Words] ?: $engine")) }
        assertEquals(
            1, findings("dev/hivens/ui/ShellHost.kt", floors.getValue("dev/hivens/ui/RecoveryScreen.kt")).size,
            "a floor's own expression is refused anywhere but on that floor",
        )
    }

    private companion object {
        /** A file whose package is one of the modules', their API's among them. */
        val PACKAGE = Regex("""^\s*package\s+dev\.hivens\.(themes|i18n|look)\b""")

        /** A name in the themes or the language module that is not in its API, a wildcard among them. */
        val IMPLEMENTATION = Regex("""\bhivens\.(themes|i18n)\.(?!api\b)(\w|\*)""")

        /**
         * A name of the look that is not the manager's API: the manager itself, an axis, a provider, a pack,
         * a wildcard. The host reads the look through the manager's one key and draws on whatever it answers.
         */
        val LOOK = Regex("""\bhivens\.look\.(?!manager\.api\b)(\w|\*)""")

        /** A key of the themes module, by its member where it names one, or one of the inputs the host feeds it. */
        val THEMES = Regex("""\bThemesKeys(\.[A-Za-z_]+)?|\bThemeInputs\b|\bSystemScheme\b|\bThemeMode\b""")

        /** The person's reduce motion, by any of the names it went by. */
        val REDUCE_MOTION = Regex("""\breduce[dD]?Motion\b|\bReduceMotion\b""")

        /** An engine of the launcher's own words, called, taken by reference or imported. */
        val OWN_ENGINE = Regex("""\bNexiraStrings(\.|::)(engine|translator|shipped)\b""")

        /** The launcher's own words used as a scope or under another name, where an engine can be made without its name. */
        val OWN_WORDS_SCOPE = Regex("""\b(with|run|apply|also|let)\(\s*NexiraStrings\b|\bNexiraStrings\.(run|apply|also|let)\b|import dev\.hivens\.ui\.i18n\.NexiraStrings as\b""")
    }
}
