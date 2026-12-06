package dev.hivens.widget

import dev.hivens.widget.api.widgets
import dev.hivens.widget.model.widgets
import dev.hivens.widget.model.StandardDocument
import dev.hivens.ui.widgets.modules.CompiledModules
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

// Pins the kernel-3 contract: every widget kind referenced from the
// bundled default layout must exist in the KSP-generated registry.
// If a refactor renames a widget but forgets the layout JSON (or
// vice versa), SlotRenderer would silently skip the missing kind in
// production -- this catches it at compile time of the test.
class WidgetRegistryConsistencyTest {

    // The launcher's own screens, each the one widget of its config, the host's and its page modules'. Not removable,
    // which keeps a whole screen out of the palette.
    private val SCREENS = setOf(
        "screen.home",
        "screen.library",
        "screen.browse",
        "screen.profile",
        "screen.wardrobe",
        "screen.settings",
        "screen.theme.picker",
        "screen.about",
        "screen.background",
        "screen.pack",
        "screen.pack.versions",
        "screen.catalogue.pack",
        "screen.project",
        "screen.project.build",
        "screen.console",
    )

    // Every widget the build carries: the host's own and those of every module compiled in, the ones cut out of the
    // host among them, which are held to the same proofs as before the cut.
    private val everyWidget = GeneratedWidgetRegistry.all().values + CompiledModules.flatMap { it.widgets.all().values }

    @Test
    fun `every widget kind the standard document names exists in the generated registry or a compiled module's`() {
        // Every widget of every composition, nested ones and the singles' records included.
        val referenced = StandardDocument.load().compositions.values.flatMap { it.widgets().map { w -> w.kind }.toList() }.toSet()
        val available = GeneratedWidgetRegistry.all().keys + CompiledModules.flatMap { it.widgets.all().keys }

        val missing = referenced - available
        assertEquals(
            emptySet(),
            missing,
            "the standard document names widget kinds that the registry does not know about: $missing",
        )
    }

    @Test
    fun `the host's own registry holds exactly these widget kinds`() {
        val expected = setOf(
            // shell-as-surface region widgets
            "appshell.region.left",
            "appshell.region.center",
            "appshell.region.right",
            // custom title bar (top region + body wrapper + breadcrumb)
            "appshell.region.top",
            "appshell.region.body",
            "appshell.topbar.breadcrumb",
            // floating activity account over the content column
            "appshell.activity.pill",
            // editor-2 sample widgets
            "home.new.clock",
            "home.new.progress",
            // unified configurable nav rail item
            "nav.entry",
            "nav.screen",
            // the wallpaper on the composition's first plane, and what the background puts in front
            "backdrop.wallpaper",
            "backdrop.front",
            // what the person switched on to look through, drawn over what stands in it
            "effects.screen",
            // what stands over the whole window: notices, the questions asked of the person, the launcher's update
            "account.signout.prompt",
            "account.twofactor.prompt",
            "net.certificate.prompt",
            "update.manager",
            "legacy.retired.clients",
            // Phase B.1 widgetized screens (incremental landing)
            "about.logo",
            "about.credits",
            "about.update.panel",
            // the wallpaper's sound, which reads what the host decodes, and the modules' screen effects, which the
            // host's module list holds, both in the appearance page's slots
            "bg.audio",
            "bg.module.effects",
            // persistent notification history
            // per-instance persisted state widgets
            "notes.scratch",
            "checklist",
            "screen.pack",
        )
        val actual = GeneratedWidgetRegistry.all().keys.map { it.value }.toSet()
        assertEquals(expected, actual, "registry drift -- expected exactly these widgets")
    }

    @Test
    fun `every injected service contract has a provider in the build`() {
        val descriptors = GeneratedWidgetRegistry.all().values
        val provided = descriptors.flatMapTo(HashSet()) { it.provides }
        val unmet = descriptors
            .associate { it.kind.value to it.injects.filterNot { contract -> contract in provided } }
            .filterValues { it.isNotEmpty() }

        assertEquals(
            emptyMap(),
            unmet,
            "these widgets read a service contract no widget provides, so the registry hands them " +
                "null on every frame -- indistinguishable from a widget that does nothing",
        )
    }

    /**
     * Every lazy member of every descriptor, forced.
     *
     * These used to be computed in the registry's class initializer, so any test
     * that touched the registry proved they could be computed at all: a props
     * class whose default cannot be encoded, or a surface literal that no longer
     * parses, failed the build. Deferring them to first read bought a launcher
     * startup and took that proof away -- the failure moved to the first time
     * someone opened that widget's properties, inside a composition, where it
     * unwinds the shell. A lazy that throws does not reset either, so every retry
     * throws again and the crash guard walks the shell into safe mode.
     *
     * This is where that proof lives now.
     */
    @Test
    fun `every descriptor can build its plane, serializer and default props`() {
        everyWidget.forEach { d ->
            runCatching { d.defaultSurface }
                .onFailure { fail("${'$'}{d.kind.value}: its declared plane does not decode -- ${'$'}{it.message}") }
            runCatching { d.propsSerializer }
                .onFailure { fail("${'$'}{d.kind.value}: its props serializer does not build -- ${'$'}{it.message}") }
            runCatching { d.defaultPropsJson }
                .onFailure { fail("${'$'}{d.kind.value}: its default props do not encode -- ${'$'}{it.message}") }
        }
    }

    /**
     * Nothing declares a service contract, and that is the state rather than a
     * regression.
     *
     * The registry's one real contract was the music player: ten widgets provided
     * it, one read it, and that reader fell back to the same engine every provider
     * wrapped. It is app-provided through the container now, so no widget reads it
     * out of the registry and none provides it, which leaves the check above with
     * nothing to check.
     *
     * That vacuity is what this says out loud, and it is a tripwire rather than a
     * headstone. It fails the moment a declaration appears, because the pair is
     * live again at that point and somebody has to decide whether the registry is
     * where the new contract belongs or whether it follows the player into the
     * container.
     */
    @Test
    fun `no widget declares a service contract, so the check above is vacuous`() {
        val declaring = GeneratedWidgetRegistry.all().values
            .filter { it.provides.isNotEmpty() || it.injects.isNotEmpty() }
            .map { it.kind.value }
        assertEquals(
            emptyList(),
            declaring,
            "a widget declares a service contract again, so the unmet-contract check above is live once " +
                "more. Decide whether the registry is the right home for it before relying on that check.",
        )
    }

    @Test
    fun `non-removable widgets cover the bundled-rail safety set`() {
        val nonRemovable = everyWidget
            .filterNot { it.removable }
            .map { it.kind.value }
            .toSet()
        assertEquals(
            setOf(
                "appshell.region.left",          // shell regions: the frame must stay whole
                "appshell.region.center",
                "appshell.region.right",
                "appshell.region.top",           // title bar: hosts window controls + breadcrumb
                "appshell.region.body",          // carries the whole app body
                "profile.signin",                // sign-in form: a user must not strand themselves logged-out
                "pages.host",                    // the pages module's frame, which every screen is drawn in
                "editor.arrange",                // the editor, without which nothing can be arranged back
                "places.host",                   // the places module's frame over the composition
                "theme.picker.header",           // the colour controls' apply bar of the theme picker
                "media.fullscreen",              // the window's video, without which no video opens over the window
            ) + SCREENS,
            nonRemovable,
            "non-removable set keeps the shell frame and sign-in panel intact; nav items " +
                "are removable and restored via the editor's leftrail surface reset",
        )
    }

    @Test
    fun `widgets exposing props match the Phase 5 audited set`() {
        val propful = everyWidget
            .filter { it.propsSerializer != null }
            .map { it.kind.value }
            .toSet()
        val expected = setOf(
            // display widgets
            "home.new.clock",
            "home.new.spacer",
            "home.new.progress",
            "home.new.welcome",
            "home.new.launchbutton",
            "home.new.player.cover",
            "home.new.player.seeded",
            "home.new.player.readout",
            "home.new.player.timeline",
            "home.new.player.wave",
            "home.new.player.ground",
            "home.new.player.record",
            "home.new.player.column",
            "home.new.player.tile",
            "home.new.player.token",
            "home.new.video",
            "home.new.recent",
            "home.new.quicklaunch",
            "home.new.hero",
            "home.new.continue",
            "home.new.packlist",
            "decor.particles",
            "home.new.time",
            // About surface (title overrides)
            "about.logo",
            "about.system.card",
            "about.credits",
            "about.links.card",
            "about.update.panel",
            // Library
            "library.header",
            "library.body",
            // right-rail compact news (show-title prop)
            "appshell.rightrail.compactnews",
            // expressive knobs on otherwise data-driven sections
            "profile.skin.section",
            // tab container (tabCount + labels)
            "container.tabs",
            // shell regions (width / opacity / blur / divider / collapse frame props)
            "appshell.region.left",
            "appshell.region.center",
            "appshell.region.right",
            // title bar (height / corner / group / opacity / blur / controls props)
            "appshell.region.top",
            // unified nav rail item (target prop)
            "nav.entry",
            "nav.screen",
            // the input bindings, kept by hand in the document
            "input.bindings",
            // persistent notification history (expand-direction + clock props)
            "notifications.history",
            // per-instance state widgets (props alongside their runtime state)
            "notes.scratch",
            "checklist",
            // floating activity account (measure / anchor / height props)
            "appshell.activity.pill",
            // the pages module's frame
            "pages.host",
            // the media module's video in place (address, poster, loop, sound, controls, fill)
            "media.video",
        )
        assertEquals(
            expected,
            propful,
            "prop-exposing widget set drifted -- a @Widget(propsClass=...) was added or dropped",
        )
    }
}
