package dev.hivens.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.history.api.History
import dev.hivens.home.page.api.HomePage
import dev.hivens.profile.page.api.ProfilePage
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.pages.PagesHostWidget
import dev.hivens.pages.api.HistoryEntry
import dev.hivens.pages.api.PageKeys
import dev.hivens.pages.api.PagesHost
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.ScreenView
import dev.hivens.pages.api.Show
import dev.hivens.pages.api.read
import dev.hivens.ui.widgets.ChildLevel
import dev.hivens.scope.LocalScope
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.scope.ProvideScoped
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.scope.SourceRegistry
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Composition
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.Config
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.ConfigLayout
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.LayoutId
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.model.SlotContent
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonElement
import org.junit.jupiter.api.Tag

/**
 * The pages host inside the one config of a composition: the frame around it is one node whatever screen shows, each
 * screen's content is made for its page, on its page's level and with its page's saved state, kept while the history
 * can bring the page back, a widget of the frame follows the screen shown by the places it names, and a screen the host
 * holds nothing for draws what its module brought.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class PagesHostTest {

    /** An app level the composition's level stands under, reading a page's entry and the pack page's note. */
    private val app: LevelScope = testGraph { graph ->
        val data = SourceRegistry().apply {
            declare(PageKeys.Entry)
            registerFactory(PackPage.Settings.key) { page -> page.read(PackPage.Settings) }
        }
        single { LevelScope.app(data, graph.app, Dispatchers.Unconfined) }
    }.get()

    /** How many times each widget was made, by name. */
    private val made = HashMap<String, Int>()

    /** Whether each widget, by name, was drawn on a page's level, on every pass it was drawn on. */
    private val onPage = HashMap<String, MutableSet<Boolean>>()

    /** What the pack's page read of its own entry and of its note, on each pass it was drawn on. */
    private val seen = ArrayList<Pair<HistoryEntry?, String?>>()

    /** The widgets in the composition now, by name. */
    private val alive = HashSet<String>()

    /** The screen shown once each move had settled, and the widgets in the composition then. */
    private val settled = ArrayList<Pair<ScreenId, Set<String>>>()

    /** The saved state each widget, by name, was drawn with on each pass. A state made anew is a number not seen before. */
    private val states = HashMap<String, MutableList<Int>>()
    private var minted = 0

    /** The widths each widget filling its page, by name, was measured for. */
    private val rooms = HashMap<String, LinkedHashSet<Int>>()

    private val frame = WidgetKind("test.frame")
    private val leaf = WidgetKind("test.leaf")
    private val filling = WidgetKind("test.filling")
    private val saving = WidgetKind("test.saving")
    private val reader = WidgetKind("test.reader")
    private val tracked = WidgetKind("test.tracked")
    private val body = SlotId("body")
    private val side = SlotId("side")
    private val bottom = SlotId("bottom")

    private val brought = ScreenId("brought")
    private val main = ConfigId("main")
    private val composition = CompositionName("test")

    private fun leaf(id: String, shownOn: List<String>? = null) = SlotContent(listOf(WidgetInstance(leaf, id, shownOn = shownOn)))

    private val host = WidgetInstance(
        PagesHost.KIND,
        "host",
        children = mapOf(
            SlotId(HomePage.Screen.value) to SlotContent(listOf(WidgetInstance(leaf, "on-home"), WidgetInstance(filling, "home-filling"))),
            SlotId(ProfilePage.Screen.value) to SlotContent(listOf(WidgetInstance(leaf, "on-profile"), WidgetInstance(tracked, "profile-saving"))),
            SlotId(PackPage.Screen.value) to SlotContent(listOf(WidgetInstance(reader, "pack-reader"), WidgetInstance(saving, "pack-saving"))),
            SlotId(PackVersionsPage.Screen.value) to SlotContent(listOf(WidgetInstance(leaf, "on-versions"), WidgetInstance(filling, "versions-filling"))),
        ),
    )

    private val document = Document(
        start = composition,
        compositions = mapOf(
            composition to Composition(
                start = main,
                configs = mapOf(
                    main to Config(
                        layouts = listOf(
                            ConfigLayout(
                                LayoutId("main"),
                                SlotContent(
                                    listOf(
                                        WidgetInstance(
                                            frame,
                                            "frame",
                                            children = mapOf(
                                                body to SlotContent(listOf(host)),
                                                side to SlotContent(listOf(WidgetInstance(leaf, "block"), WidgetInstance(tracked, "frame-saving"))),
                                                bottom to leaf("only-on-profile", shownOn = listOf(ProfilePage.Screen.value)),
                                            ),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )

    private val screens = listOf(HomePage.Screen, ProfilePage.Screen, PackPage.Screen, PackVersionsPage.Screen)
        .map { ScreenView(it, it.value, owner = "test") } +
        ScreenView(brought, "brought", owner = "test", kind = leaf)

    private inner class Counted(override val kind: WidgetKind) : WidgetDescriptor {
        override val displayName = kind.value
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) {
            remember(instance.instanceId) { made.merge(instance.instanceId, 1, Int::plus) }
            DisposableEffect(instance.instanceId) {
                alive += instance.instanceId
                onDispose { alive -= instance.instanceId }
            }
            onPage.getOrPut(instance.instanceId) { HashSet() } += LocalScope.current?.level == ScopeLevel.Page
            Box(Modifier.size(4.dp))
        }
    }

    private inner class Filling : WidgetDescriptor {
        override val kind = filling
        override val displayName = "filling"
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) {
            Layout { _, room ->
                rooms.getOrPut(instance.instanceId) { LinkedHashSet() } += room.maxWidth
                layout(room.maxWidth, 4) {}
            }
        }
    }

    private inner class Saving : WidgetDescriptor {
        override val kind = saving
        override val displayName = "saving"
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) {
            val visits by rememberSaveable { mutableStateOf(0) }
            Box(Modifier.size((4 + visits).dp))
        }
    }

    private inner class Tracked : WidgetDescriptor {
        override val kind = tracked
        override val displayName = "tracked"
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) {
            val state = rememberSaveable { ++minted }
            states.getOrPut(instance.instanceId) { ArrayList() } += state
            Box(Modifier.size(4.dp))
        }
    }

    private inner class Reader : WidgetDescriptor {
        override val kind = reader
        override val displayName = "reader"
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) {
            seen += rememberScopedSource(PageKeys.Entry).valueOrNull() to rememberScopedSource(PackPage.Settings.key).valueOrNull()
        }
    }

    private object Frame : WidgetDescriptor {
        override val kind = WidgetKind("test.frame")
        override val displayName = "frame"
        override val removable = false
        override val slots = listOf(SlotId("body"), SlotId("side"), SlotId("bottom"))

        @Composable
        override fun Render(instance: WidgetInstance) {
            // As a rail on the right of some screens does: the pages have less room beside it.
            val shown = rememberScopedSource(PagesKeys.Shown).valueOrNull()?.screen
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.width(if (shown == HomePage.Screen) WIDE.dp else NARROW.dp)) { SlotRenderer(instance, SlotId("body")) }
                SlotRenderer(instance, SlotId("side"))
                SlotRenderer(instance, SlotId("bottom"))
            }
        }
    }

    private object Host : WidgetDescriptor {
        override val kind = PagesHost.KIND
        override val displayName = "host"
        override val removable = false
        override val openSlots = true

        @Composable
        override fun Render(instance: WidgetInstance) = PagesHostWidget(instance)
    }

    private val registry = object : WidgetRegistry {
        private val kinds = listOf(Frame, Host, Counted(leaf), Filling(), Saving(), Tracked(), Reader()).associateBy { it.kind }

        override fun all(): Map<WidgetKind, WidgetDescriptor> = kinds

        override fun get(kind: WidgetKind): WidgetDescriptor? = kinds[kind]
    }

    /**
     * Draws the composition from [start] through each of [moves], letting each swap finish, and answers what was thrown.
     * [kept] answers the pages the history can bring back, and where it is null nothing does. [gap] is how many frames
     * pass between two moves, the last one settles all the same.
     */
    private fun visit(
        start: History = History(HomePage.Screen),
        vararg moves: History.() -> History,
        kept: ((History) -> Set<String>)? = null,
        gap: Int = SETTLED,
    ): List<String> {
        var history by mutableStateOf(start)
        // What a recomposition or an effect throws comes out of the next frame on the toolkit.
        val errors = ArrayList<Throwable>()
        run {
            val scene = TestScene(200, 200, Density(1f)) {
                CompositionLocalProvider(LocalWidgetRegistry provides registry, LocalScope provides app) {
                    ChildLevel(ScopeLevel.Composition) {
                        ProvideScoped(PagesKeys.Screens, screens) {
                            ProvideScoped(PagesKeys.Shown, history.current) {
                                val drawn: @Composable () -> Unit = {
                                    ProvideWhere {
                                        ConfigView(composition, document, main, Modifier.fillMaxSize())
                                    }
                                }
                                val pages = kept?.invoke(history)
                                if (pages == null) drawn() else ProvideScoped(PagesKeys.Kept, pages, drawn)
                            }
                        }
                    }
                }
            }
            try {
                var t = 0L
                fun frames(count: Int = SETTLED): Boolean {
                    repeat(count) {
                        t += FRAME_NANOS
                        val thrown = runCatching { scene.render(t).close() }.exceptionOrNull()
                        if (thrown != null) {
                            errors += thrown
                            return false
                        }
                    }
                    settled += history.current.screen to alive.toSet()
                    return true
                }
                if (frames()) {
                    for (move in moves) {
                        history = history.move()
                        Snapshot.sendApplyNotifications()
                        if (!frames(gap)) break
                    }
                    if (gap < SETTLED && errors.isEmpty()) frames()
                }
            } finally {
                scene.close()
            }
        }
        return errors.map { it.toString() }
    }

    private fun visit(vararg moves: History.() -> History): List<String> = visit(History(HomePage.Screen), *moves)

    // The frame

    @Test
    fun `a widget of the frame is one node whatever screen shows`() {
        assertEquals(emptyList(), visit({ show(Show(ProfilePage.Screen)) }, { back() }))
        assertEquals(1, made["block"], "made once: $made")
    }

    @Test
    fun `a widget of the frame shown on another screen is not drawn`() {
        visit()
        assertEquals(null, made["only-on-profile"], "$made")
    }

    @Test
    fun `a widget of the frame shown on one screen is drawn there only`() {
        visit({ show(Show(ProfilePage.Screen)) }, { back() }, { show(PackPage.show("a")) })
        assertEquals(1, made["only-on-profile"], "made on the library and nowhere else: $made")
        assertEquals(listOf(HomePage.Screen, ProfilePage.Screen, HomePage.Screen, PackPage.Screen), settled.map { it.first })
        settled.forEach { (screen, drawn) ->
            assertEquals(screen == ProfilePage.Screen, "only-on-profile" in drawn, "on ${screen.value}: $drawn")
        }
    }

    @Test
    fun `a widget of the frame keeps its saved state whatever screen shows`() {
        assertEquals(emptyList(), visit({ show(Show(ProfilePage.Screen)) }, { show(PackPage.show("a")) }, { back() }, { back() }))
        assertEquals(1, states["frame-saving"]?.distinct()?.size, "${states["frame-saving"]}")
    }

    // The screens

    @Test
    fun `a screen's content is made for its page, and on its page's level`() {
        visit({ show(Show(ProfilePage.Screen)) })
        assertEquals(1, made["on-home"], "$made")
        assertEquals(1, made["on-profile"], "$made")
        assertEquals<Set<Boolean>?>(setOf(true), onPage["on-profile"], "a screen's content is on its page")
        assertEquals<Set<Boolean>?>(setOf(false), onPage["block"], "the frame is on no page")
    }

    @Test
    fun `a page's saved state outlives a visit elsewhere while the history can bring it back`() {
        val errors = visit(History(HomePage.Screen).show(Show(ProfilePage.Screen)), { show(Show(HomePage.Screen)) }, { back() }, kept = ::reachable)
        assertEquals(emptyList(), errors)
        assertEquals(2, made["on-profile"], "the page left the composition and came back: $made")
        assertEquals(1, states["profile-saving"]?.distinct()?.size, "${states["profile-saving"]}")
    }

    @Test
    fun `a page the history can no longer bring back starts over`() {
        val errors = visit(
            History(HomePage.Screen).show(Show(ProfilePage.Screen)),
            { back() },
            { show(PackPage.show("a")) },
            { show(Show(ProfilePage.Screen)) },
            kept = ::reachable,
        )
        assertEquals(emptyList(), errors)
        assertEquals(2, made["on-profile"], "$made")
        assertEquals(2, states["profile-saving"]?.distinct()?.size, "made anew on the second visit: ${states["profile-saving"]}")
    }

    /** The pages [history] can bring back, the way the history module answers [PagesKeys.Kept]. */
    private fun reachable(history: History): Set<String> = history.reachable.mapTo(HashSet()) { it.page }

    @Test
    fun `a screen the host holds nothing for draws what its module brought`() {
        visit({ show(Show(brought)) })
        assertEquals(1, made["host.brought"], "$made")
    }

    // Pages asked for in quick succession

    @Test
    fun `a page nobody has been to comes after the frames that answer the press`() {
        visit(History(HomePage.Screen), { show(Show(ProfilePage.Screen)) }, gap = 2)
        assertTrue("on-home" in settled[1].second && "on-profile" !in settled[1].second, "${settled[1]}")
        assertTrue("on-profile" in settled.last().second, "${settled.last()}")
    }

    @Test
    fun `a page passed on the way to another is never made`() {
        val errors = visit(History(HomePage.Screen), { show(Show(ProfilePage.Screen)) }, { show(PackPage.show("a")) }, { show(PackVersionsPage.show("a")) }, gap = 2)
        assertEquals(emptyList(), errors)
        assertEquals(null, made["on-profile"], "$made")
        assertTrue(seen.isEmpty(), "the pack's page was made")
        assertTrue("on-versions" in settled.last().second, "${settled.last()}")
    }

    // The room of a page

    @Test
    fun `a page left for another is not laid out again for the room beside that one`() {
        assertEquals(emptyList(), visit({ show(PackVersionsPage.show("a")) }, { back() }))
        assertEquals<Map<String, Set<Int>>>(mapOf("home-filling" to setOf(WIDE), "versions-filling" to setOf(NARROW)), rooms)
    }

    // Pages of one screen

    // What the pages module and the history make of a page that rewrote its values: the entry shown carries them.
    private fun History.rewrite(values: Map<String, JsonElement?>) = adopt(current.rewritten(values))

    private val pack = History(HomePage.Screen).show(PackPage.show("a"))
    private val noted = pack.rewrite(mapOf(PackPage.Settings.of("Version")))

    // A pack page with its settings noted, and a history that comes to stand on the same page without the note: two
    // entries with one page, so the swap drew both while it faded from one to the other, each under the same saved
    // state, and the window went down.
    @Test
    fun `two entries of one page in a row do not take the window down`() {
        val errors = visit(noted, { rewrite(mapOf(PackPage.Settings.id to null)) }, { show(PackVersionsPage.show("a")) })
        assertEquals(emptyList(), errors)
        assertEquals(1, made["on-versions"], "$made")
    }

    @Test
    fun `a page reads the values it was opened with from its first pass`() {
        assertEquals(emptyList(), visit(pack))
        assertEquals(listOf<Pair<HistoryEntry?, String?>>(pack.current to null), seen.distinct())
        seen.clear()
        assertEquals(emptyList(), visit(noted))
        assertEquals(listOf<Pair<HistoryEntry?, String?>>(noted.current to "Version"), seen.distinct())
    }

    // The note is made in the press that leads away, so the page is never drawn with it before it comes back.
    @Test
    fun `a page come back to reads what it noted as it left, from the first pass`() {
        val errors = visit(
            pack,
            { rewrite(mapOf(PackPage.Settings.of("Version"))).show(PackVersionsPage.show("a")) },
            { back() },
        )
        assertEquals(emptyList<String>(), errors)
        assertEquals(null, seen.first().second)
        val back = seen.dropWhile { it.second == null }
        assertEquals(listOf<Pair<HistoryEntry?, String?>>(noted.current to "Version"), back.distinct())
        assertEquals(setOf(pack.current, noted.current), seen.map { it.first }.toSet())
        assertEquals(1, seen.filter { it.first == noted.current }.map { it.second }.distinct().size, "no pass with the new entry read the old note")
    }
}

/** The room of the pages on the home screen, and beside what the other screens have. */
private const val WIDE = 200
private const val NARROW = 120

/** Frames that outlast the wait for a page and its swap. */
private const val SETTLED = 40
