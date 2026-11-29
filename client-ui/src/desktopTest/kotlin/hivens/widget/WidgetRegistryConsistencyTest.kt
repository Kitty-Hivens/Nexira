package hivens.widget

import hivens.widget.model.widgets
import hivens.widget.model.StandardDocument
import hivens.ui.widgets.modules.CompiledModules
import hivens.widget.generated.GeneratedWidgetRegistry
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

    // The launcher's own screens, each the one widget of its config. Not removable, which keeps
    // a whole screen out of the palette.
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
    fun `registry exposes the kernel-3 + editor sample widget kinds`() {
        val expected = setOf(
            // kernel-3 surface widgets
            "home.new.welcome",
            "home.new.recent",
            "home.new.quicklaunch",
            "home.new.hero",
            // what moved since you last looked: a launcher build, a pack's waiting build
            "home.new.whatsnew",
            // the type-led Home: the pack to go back to set large, and the library as a list
            "home.new.continue",
            "home.new.packlist",
            // the library as spines on a shelf, one opened out
            "home.new.spines",
            // the time as the largest thing on the surface
            "home.new.time",
            // decor: a field of particles, for the backdrop under the content pane
            "decor.particles",
            "library.header",
            "library.body",
            "appshell.rightrail.compactnews",
            // shell-as-surface region widgets
            "appshell.region.left",
            "appshell.region.center",
            "appshell.region.right",
            // custom title bar (top region + body wrapper + breadcrumb)
            "appshell.region.top",
            "appshell.region.body",
            "appshell.topbar.breadcrumb",
            // the running games, for a title bar lane
            "appshell.topbar.sessions",
            // floating activity account over the content column
            "appshell.activity.pill",
            // editor-2 sample widgets
            "home.new.clock",
            "home.new.spacer",
            "home.new.progress",
            "home.new.launchbutton",
            // the cover-led player, first of the new player kinds
            "home.new.player.cover",
            // the same artwork leading a differently: the card takes the cover's colour
            "home.new.player.seeded",
            // no artwork at all: the time is the hero, for a corpus with no covers
            "home.new.player.readout",
            // no bar at all: the filled part of the card IS the position
            "home.new.player.timeline",
            // no artwork either: the track's own envelope is the picture and the measure
            "home.new.player.wave",
            // both of the file's own pictures at once: the cover blurred into a ground, the envelope on it
            "home.new.player.ground",
            // one square and no words: the cover is a disc and the envelope rings it
            "home.new.player.record",
            // portrait, for the rail every landscape card was wrong in
            "home.new.player.column",
            // nothing but the artwork until the pointer arrives
            "home.new.player.tile",
            // the smallest presence that still plays: a ring, a glyph, a tooltip
            "home.new.player.token",
            // inline video player (URL prop, expand-to-full)
            "home.new.video",
            // unified configurable nav rail item
            "nav.entry",
            "nav.screen",
            // what the person's keys, buttons and the system's back fire, a resident drawing nothing
            "input.bindings",
            // the editor, a resident that publishes its arrangement while somebody arranges
            "editor.arrange",
            // the wallpaper on the composition's first plane, and the layout the rest stands in over it
            "backdrop.wallpaper",
            "container.fill",
            // what the person switched on to look through, drawn over what stands in it
            "effects.screen",
            // what stands over the whole window: notices, the questions asked of the person, the launcher's update
            "notifications.stack",
            "account.signout.prompt",
            "account.twofactor.prompt",
            "net.certificate.prompt",
            "update.manager",
            "legacy.retired.clients",
            // Phase A.3 container sample
            "container.group",
            // tab container
            "container.tabs",
            // Phase D service-consumer sample
            "home.new.playback.mini",
            // Phase B.1 widgetized screens (incremental landing)
            "about.logo",
            "about.credits",
            "about.update.panel",
            "about.system.card",
            "about.links.card",
            "bg.enable.toggle",
            "bg.image.picker",
            "bg.scale.mode",
            "bg.position.x",
            "bg.position.y",
            "bg.fx.blur",
            "bg.fx.darken",
            "bg.fx.opacity",
            "bg.fx.saturation",
            "bg.fx.parallax",
            "bg.fx.vignette",
            "bg.fx.animspeed",
            "bg.loop.mode",
            "bg.audio",
            "bg.tint",
            "bg.reset",
            "profile.nav",
            "profile.skin.section",
            "profile.account.section",
            "profile.signin",
            // persistent notification history
            "notifications.history",
            // per-instance persisted state widgets
            "notes.scratch",
            "checklist",
            // The project page's metadata blocks, which live in the right rail's
            // project-view family rather than in the page.
            "mod.compatibility",
            "mod.links",
            "mod.tags",
            "mod.creators",
            "mod.details",
            "browse.search",
            "browse.results",
            "browse.scope",
            "browse.installing",
            "browse.chips",
            "browse.filter.installed",
            "browse.filter.builtBy",
            "project.header",
            "project.tabs",
            "project.body",
            "catalogue.pack.header",
            "catalogue.pack.tabs",
            "catalogue.pack.body",
            "browse.filter.version",
            "browse.filter.loader",
            "browse.filter.categories",
            "browse.filter.features",
            "browse.filter.resolutions",
            "browse.filter.performance",
            "browse.filter.environment",
            "browse.filter.license",
            "browse.filter.exclusions",
        ) + SCREENS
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
        GeneratedWidgetRegistry.all().values.forEach { d ->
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
        val nonRemovable = GeneratedWidgetRegistry.all().values
            .filterNot { it.removable }
            .map { it.kind.value }
            .toSet()
        assertEquals(
            setOf(
                "profile.signin",                // sign-in form: a user must not strand themselves logged-out
                "appshell.region.left",          // shell regions: the frame must stay whole
                "appshell.region.center",
                "appshell.region.right",
                "appshell.region.top",           // title bar: hosts window controls + breadcrumb
                "appshell.region.body",          // carries the whole app body
                "editor.arrange",                // the editor: arranging must not take away the way to arrange
            ) + SCREENS,
            nonRemovable,
            "non-removable set keeps the shell frame and sign-in panel intact; nav items " +
                "are removable and restored via the editor's leftrail surface reset",
        )
    }

    @Test
    fun `widgets exposing props match the Phase 5 audited set`() {
        val propful = GeneratedWidgetRegistry.all().values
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
        )
        assertEquals(
            expected,
            propful,
            "prop-exposing widget set drifted -- a @Widget(propsClass=...) was added or dropped",
        )
    }
}
