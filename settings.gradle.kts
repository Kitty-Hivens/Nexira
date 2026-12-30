// `RepositoriesMode.FAIL_ON_PROJECT_REPOS` and the corresponding
// `repositoriesMode.set(...)` setter are `@Incubating` in Gradle as of
// 9.x. We accept that risk deliberately (the policy of single-source-of-
// truth for repositories is worth the API churn cost), but the IDE would
// otherwise flag the four call sites. Suppress at the
// file level rather than at every line; if the @Incubating annotation
// gets removed in a future Gradle release, this annotation becomes a
// no-op rather than masking a different issue.
@file:Suppress("UnstableApiUsage")

// Plugin resolution: explicit Plugin Portal pin lets a reader trace any
// plugin id below back to a known repository without guessing. Default
// gradlePluginPortal() resolution is the same source but implicit; spelling
// it out costs one line and removes "where does this plugin come from" as
// a question during code review.
pluginManagement {
    repositories {
        // The Android Gradle Plugin is published here and nowhere else; the filter
        // keeps every other plugin resolving from the portal.
        google {
            content {
                includeGroupByRegex("com\\.android(\\..*)?")
                includeGroupByRegex("com\\.google\\.android(\\..*)?")
                includeGroupByRegex("androidx(\\..*)?")
            }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

// foojay-resolver-convention -- safety net for the Gradle toolchain
// jvmToolchain(25) call in root build.gradle.kts. If a contributor runs the
// build with a JDK <27 (or no JDK 25 at all on PATH), Gradle resolves and
// downloads one automatically from the foojay.io distributions API rather
// than failing with a cryptic "no toolchains of required version found"
// error. Policy stays loose (any vendor of JDK 25); foojay defaults to a
// safe-bet vendor when it picks for you.
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

// Repository centralization (Gradle 7+ convention):
//   * RepositoriesMode.FAIL_ON_PROJECT_REPOS makes any per-subproject
//     `repositories { ... }` block a build-time error. Forces the
//     single-source-of-truth rule -- a new repo only enters the project
//     by being added here, not by drifting into one subproject and
//     surprising another.
//   * mavenCentral covers the bulk of dependencies (incl. libtray, now
//     published as dev.hivens:libtray).
//
// JetBrains compose-dev maven was previously listed for Compose Multiplatform
// alpha artifacts. Removed alongside the bump to 1.11.0 GA (commit d214466) --
// stable + alpha lines for compose-mp publish to mavenCentral directly.
//
// google() Maven is REQUIRED even on a desktop-only Compose Multiplatform
// project. Compose-MP's `org.jetbrains.androidx.lifecycle:lifecycle-runtime`
// and `org.jetbrains.androidx.savedstate:savedstate-compose` artifacts
// transitively depend on the Google AndroidX originals (`androidx.lifecycle`,
// `androidx.savedstate` -- no `org.jetbrains.` prefix). Those originals live
// on Google Maven only; mavenCentral does not mirror them. Dropping google()
// breaks resolution of Compose-MP itself, not just Android-flavoured modules.
// Discovered the hard way 2026-05-17 while modernizing this file.
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "nexira"

// Files on disk, done so a power loss or a hostile document cannot hurt what is on them: a write that
// lands whole, an owner-only credential file, a path refused for leaving its root, a budget on unpacking.
// It owns no subject, so it is an artifact the parts that write files depend on rather than anybody's API.
include(":artifacts:files")
// Names on the local network answered as this machine, so the desktop launcher never asks the local network anything.
include(":artifacts:no-local-network")
// Which of the launcher's stores are open read-only this session, and why. Four stores record it at load
// and the shell says it once, and none of them owns the fact, so it is an artifact beside them.
include(":artifacts:read-only-stores")
// The files the modules' settings domains are kept in, which every application answers alike.
include(":artifacts:settings-files")
// The modules an application was built with, read off the class path, which every application does alike.
include(":artifacts:declared-modules")
// The agent that points the game's authlib at a service that stands in for Mojang's sessions, and what a provider of such
// a service makes one with, the jar inside. Neither knows a service.
include(":artifacts:authlib-agent")
include(":artifacts:authlib-redirect")
// A tree of files with their hashes, which is what every manifest here is: a release, a pack's build, the
// baseline an install laid down, a login response. Data only, so a published contract may name it.
include(":artifacts:file-manifest")
// Which HTTP client a request goes out on, which everything that speaks HTTP needs and which lived in
// the engine, so everything reached into the engine to get one.
include(":artifacts:http")
// Fetching a file over HTTP and proving it: resume, block repair, mirrors, digests, a stall noticed.
// Owned by no subject, since the packs, the update, the sources and the runtime all fetch files.
include(":artifacts:transfers")
// What time it is, asked through a seam, so a test of anything that expires winds time itself instead of
// waiting for it. Owned by no subject: a cache entry, a remembered folder size and a clan role all expire.
include(":artifacts:clock")
include(":artifacts:xodus")
// An answer kept for a while: one upstream read per key however many callers ask, an entry served while it
// refreshes behind them, a store handed in. Owned by no subject, since the news, the sources and the pack
// listings all keep answers.
include(":artifacts:cache")
// Where a picture off the network lives between the places that draw it: the copies on disk, the decoded ones
// in memory, and the question a kept picture's server is asked behind the drawing. Owned by no subject, since
// the packs, the catalogue, the news and the skins all draw pictures.
include(":artifacts:pictures")
// The pixels of a decoded picture as an image Compose draws, for whatever decodes one to draw it.
include(":artifacts:raster-image")
// What a log line may not carry out of the machine: the shapes a leak takes, and the exact values of the
// secrets in hand. Owned by no subject, since the log pipeline, the console, the crash report and the
// diagnostic bundle all pass text through it.
include(":artifacts:redaction")
// What machine this is: the OS family and the architecture folded once, the C library the process loaded,
// the RAM a game may count on, the cores and the swap. Owned by no subject, since the launch, the runtime
// download, the diagnostics and the pages that show a RAM slider all ask.
include(":artifacts:machine")
// The last things that happened in the process, for a report to say what led up to it.
include(":artifacts:action-ring")
// Minecraft's tag format, which its worlds and its server list are in.
include(":artifacts:nbt")
// The address of a Minecraft server as the game reads one, with the record its domain may keep. Owned by no subject,
// since the worlds ask a server who plays on it and the launch sends a game to one.
include(":artifacts:server-address")
// What the process costs, and what only a desktop's JVM can add to that.
include(":artifacts:process-memory")
include(":artifacts:process-memory-hotspot")
// What the game's JVM is started with: the flag set as a model rather than a string, the presets, and the
// heap derived for the next launch from what the last ones did. Owned by no subject, since the launch builds
// the arguments and a pack's settings page edits them.
include(":artifacts:jvm-args")
// Starting a game and following it. The vocabulary of a launch so far, with the machinery to follow: it becomes a
// module with an API of its own once the controller, the game host and the runtime provisioning are in it.
include(":engine:launch-api")
include(":engine:launch")
include(":engine:client-core")
// Shared test doubles for :client-core and its consumers (stands in for java-test-fixtures).
include(":engine:client-core-testing")
// A render of a component in one theme, for the tests that draw with :nx-ui.
include(":ui:nx-ui-testing")
include(":engine:pack-apply")
include(":engine:pack-content")
include(":engine:pack-scan")
include(":engine:client-launcher")
// The Android application: hosts the shared modules on a phone. It cannot even be configured
// without an SDK, so a machine that has none (the analysis container, a contributor who only
// builds the desktop launcher) leaves it out instead of failing the whole build.
val androidSdkKnown = System.getenv("ANDROID_HOME") != null ||
    System.getenv("ANDROID_SDK_ROOT") != null ||
    file("local.properties").takeIf { it.isFile }?.readLines().orEmpty().any { it.startsWith("sdk.dir=") }
// And left out on request, which is what the three-OS test job asks for. That job runs none of this
// project's tasks, by the plugin filter on moduleTests, and still paid for it: a runner image ships an
// SDK, so the include fired, and AGP resolved the exact NDK this application pins and downloaded it at
// configuration, on every leg of every run. On 2026-12-14 that download broke mid-stream with a premature
// end of file and took the test leg of a release run with it.
val androidAppWanted = providers.gradleProperty("nexira.androidApp").orNull != "off"
if (androidSdkKnown && androidAppWanted) include(":apps:android-app")
// Tray seam carved out of app: :client-tray holds the TrayController SPI
// and its libtray-backed impl. It depends only on libtray -- the launch engine
// and auth are off-limits by construction, so a tray action can never block on
// them.
include(":engine:client-tray")
// The launcher window's state and its frame on each desktop system: one owner for
// maximised and minimised, the native frame on Windows, the window manager's word
// on X11, and the record of how the window was left. No Compose: the UI reads it
// and asks it, and never keeps a view of the window of its own.
include(":host:client-window")
include(":apps:legacy-app")
include(":apps:boot")
// What the launcher as installed runs first: hands the start to the newest set or lets the installed launcher start.
include(":apps:starter")
include(":apps:andromeda-desktop")
include(":apps:mottie-desktop")
include(":modules:mottie")
include(":modules:mottie-information")
// Leaf design-system module (NxUI): tokens, primitives, surfaces.
// app depends on it one-way; it depends on nothing in-tree.
include(":ui:nx-ui")
// Layer ordering and the dismiss stack of a window, with no visuals. Below both
// nx-ui and the widget kernel, and depends on neither.
include(":ui:ui-layers")
// The launcher's own words: the tables of the `nexira` namespace the language module
// answers, and the composable that reads them. Carved out of
// app, where it was the single largest package and imported by 150
// files while importing nothing back. A string edit no longer recompiles
// the UI.
include(":engine:client-i18n")
// Software 3D: the scene graph and rasteriser (scene3d, render3d) plus the
// Minecraft skin rig on top of them (skin3d). Consumed by the wardrobe and
// the profile; kept out of app so the renderer can be exercised on
// its own.
include(":engine:client-render3d")
include(":kernel:module-model")
include(":kernel:module-loader")
// The runtime module contract: what a module is, what it brings, the words and settings it carries,
// and what the host offers every module alike. It names no widget, no window and nothing else a
// module might be for, so a launcher assembled without the widget kernel still has modules.
include(":kernel:module-api")
// The scope tree and the keys answered on it: a level, the registries, what a module declares into them,
// and the reads a composition does. It knows nothing of widgets, so a module that only answers keys
// compiles against this without the widget kernel.
include(":kernel:scope")
include(":kernel:widget-model")
// The kernel's services: what a level carries, who declared it and who sees it. No
// Compose, so the engine declares its services through it as every module does.
include(":kernel:services")
include(":kernel:widget-api")
include(":kernel:widget-processor")
// Not part of the launcher. A worked example of a widget module: it builds to an
// ordinary jar, is discovered from the widgets directory at runtime, and depends
// on the kernel and nothing else in-tree -- no app, no nx-ui, no NxTheme.
// Kept in the build so it keeps compiling against the API it demonstrates.
include(":examples:widget-pixelplayer")
include(":examples:widget-screenfx")
include(":examples:widget-looks")
// Not part of the launcher. A module built on the packs module's API artifact and the
// kernel only, kept in the build so the claim that a module needs nothing else to use
// the packs keeps compiling.
include(":examples:packs-consumer")
// The same for the accounts module's API: reads the session and fires sign-out with
// the kernel and that API alone.
include(":examples:accounts-consumer")
// The same for the catalogue module's API: runs a search and reads what it found with the
// kernel and that API alone.
include(":examples:catalogue-consumer")
// Runtime discovery of widget modules: scans a directory for jars, checks the
// ABI they declare, and hands back registries. Separate from :widget-api so a
// module author compiles against the kernel without pulling in its loader.
include(":kernel:widget-loader")
// The packs and launch module: the keys a widget reads and fires to list, launch, stop,
// install, update, delete and reattach packs. The API artifact is what another module
// compiles against, the module answers the keys and is brought in only by a document
// that names it.
include(":modules:packs-api")
include(":modules:pack-store-xodus")
include(":modules:packs")
// The launcher's own update: every state it passes through, as keys any visual reads.
include(":modules:update-api")
// The launcher as a set on disk, read by the update and by the bootstrapper alike.
include(":modules:update-sets")
// One copy of the application on one data folder, taken by the installed launcher and both applications.
include(":modules:app-instance")
include(":modules:update")
// The screen the launcher boots behind, as a module compiled in: its API and the launcher's own one.
include(":modules:boot-api")
include(":modules:recovery-api")
include(":modules:recovery")
include(":modules:boot-screen")
// The system the launcher runs on: what its host can do, and the machine's facts as a module.
include(":modules:system-api")
include(":modules:window-input-api")
include(":modules:vector-api")
include(":modules:vector-resvg")
include(":modules:raster-api")
include(":modules:raster-skia")
include(":modules:raster-android")
include(":modules:system-info")
include(":modules:console-api")
include(":pages:console-page")
include(":modules:console")
include(":modules:sessions-api")
include(":pages:home-page-api")
include(":pages:browse-page-api")
include(":pages:profile-page-api")
include(":pages:profile-page")
include(":pages:wardrobe-page-api")
include(":pages:wardrobe-page")
include(":pages:settings-page-api")
include(":pages:settings-page")
include(":pages:theme-picker-page-api")
include(":pages:theme-picker-page")
include(":pages:pack-ui-kit")
include(":pages:home-page")
include(":pages:library-page")
include(":pages:pack-versions-page")
include(":pages:pack-page")
include(":pages:pack-page-card")
include(":ui:markup-compose")
include(":pages:content-kit")
include(":pages:catalogue-kit")
include(":pages:browse-page")
include(":pages:catalogue-pack-page")
include(":pages:project-page")
include(":pages:project-build-page")
include(":pages:about-page-api")
include(":pages:about-page")
include(":pages:background-page-api")
include(":pages:background-page")
include(":pages:pack-page-api")
include(":pages:pack-versions-page-api")
include(":pages:catalogue-pack-page-api")
include(":pages:project-page-api")
include(":pages:project-build-page-api")
include(":modules:sessions")
// Plain containers a document lays its widgets out with.
include(":modules:layout-containers")
// The frame a composition is arranged in: the rails with their entries and the content between them, what a widget
// needs to stand in a rail, and the title bar of a window that wears no frame of the system's.
include(":modules:rails-api")
include(":modules:rails")
include(":modules:title-bar")
// The way the person went through the pages, as a line of them.
include(":pages:trail")
// Files and folders the person picks: what a page asks with, and who opens the dialog on each platform.
include(":modules:file-picker-api")
include(":modules:file-picker")
include(":modules:file-picker-android")
// Fields of particles a person places and effects the interface is drawn through, and what brings one.
include(":modules:decor-api")
include(":modules:decor")
// What the person's keys, buttons and the system's back fire, as the document binds them.
include(":modules:input-bindings")
// The games running now as a strip for a title bar.
include(":modules:sessions-strip")
// The report of a crash and the bundle a person sends with one.
include(":modules:diagnostics-api")
include(":modules:diagnostics")
include(":modules:news-api")
// What keeps the news channels every module brings, and two of them: a pool of lines, and an address the person names.
include(":modules:news")
include(":modules:news-curated")
include(":modules:news-minecraft")
include(":modules:news-packs")
include(":modules:news-syndication")
include(":modules:background-api")
include(":modules:backgrounds")
include(":modules:village")
// Who this application is: its name, how the desktop knows it, its version. The contract, and Nexira's own answer
// to it, which is the one place the launcher's identity is written.
include(":modules:app-information-api")
include(":modules:app-information")
include(":modules:app-notices-api")
include(":modules:app-notices")
include(":modules:app-files-api")
include(":modules:app-files")
// Sound: what a module plays through, and the mixer that plays every module's sounds as one stream of the launcher's.
include(":modules:sound-api")
// Where a decoder's sound leaves the launcher: the contract, and the provider that answers it over
// the sound server the machine runs. Separate from the clip mixer below, which is a different kind
// of sound: see audio-api's own notes.
include(":host:audio-api")
include(":host:audio-libsound")
include(":host:audio-android")
// A stream of it as the sink a skinema player takes.
include(":host:audio-skinema")
// A skinema player as a playback, for the engines and for a wallpaper a player drives, and its picture as something to draw.
include(":host:skinema-playback")
include(":host:skinema-picture")
include(":modules:sound")
// Playing one file, and the answers to it: skinema on a desktop, Media3 on a phone. Above the sound and below the player.
include(":modules:playback-api")
include(":modules:playback-skinema")
include(":modules:playback-media3")
// A playback with a picture, and skinema's answer to it.
include(":modules:video-api")
include(":modules:video-skinema")
// The choice of the quicker drawing, on a desktop.
include(":modules:video-quick")
// The address of a video as a file: who keeps the files, and what fetches from a page of a video service.
include(":modules:video-fetch-api")
include(":modules:video-fetch")
include(":modules:video-fetch-ytdlp")
// The player: the channel, what holds it, and the commands that drive it.
include(":modules:player-api")
include(":modules:player")
// The person's files on it, one after another.
include(":modules:music")
// A video wallpaper on it, and the desktop's media controls over it.
include(":modules:backgrounds-skinema")
// The parallax by the tilt of a phone.
include(":modules:backgrounds-tilt")
include(":modules:media-session")
// The pixel-art kit the village and the interface over it share: the art grid, trees, the step to an image.
include(":ui:pixel-art")
// The pixel interface's components: the book, the dialogue, the plate, the faces, shared by the sky and the sections.
include(":ui:pixel-ui")
// The sky as the navigation of the new interface: constellations by night, floating islands by day.
include(":modules:sky")
// The sections of the new interface, each a place a navigation leads to: the player's packs as a book.
include(":modules:packs-place")
// The worlds and the servers of an installed pack, and how they are drawn.
include(":modules:worlds-api")
include(":modules:worlds")
include(":modules:worlds-nx")
// A window with the new interface alone over the village, for working on it live. Not shipped.
include(":dev-tools:interface-bench")
// The small application a bench is drawn in: the host put together the way an application does it, once for all of them.
include(":dev-tools:mini-app")
// What an assembled launcher costs at rest, measured and held to a limit. Started in the application's place.
include(":dev-tools:budget")
include(":modules:notices-api")
include(":modules:notices")
include(":modules:notices-nx")
include(":modules:players")
include(":modules:news-feed")
include(":modules:activity-api")
include(":modules:activity")
include(":modules:activity-nx")
include(":modules:accounts-nx")
// The accounts and sign-in module: the keys a widget reads and fires for who the
// launcher is signed in as, the stored accounts and every way to sign in and out.
// Its API carries no secret, and the module itself never depends on the interface.
include(":modules:accounts-api")
include(":modules:account-provider-api")
include(":modules:account-sessions-api")
include(":modules:smartycraft-api")
include(":modules:accounts")
// Who a person can sign in with, each a module over :modules:account-provider-api.
include(":modules:accounts-smartycraft")
include(":modules:accounts-microsoft")
include(":modules:wardrobe-api")
include(":modules:wardrobe")
// The catalogue module: the keys a widget reads and fires to search the pack sources and
// the catalogue, open a project, a build or a pack page, and put a project into a pack.
include(":modules:catalogue-api")
include(":modules:catalogue")
// Pages and their history, which the kernel does not have: what is shown and with what
// values, and the keys that open a page, then the stack that back and forward walk. An
// interface with no pages brings in neither.
// Places: the sections a navigation over a scene leads to, opened one at a time over it, with no pages and no history.
include(":host:platform-api")
include(":host:platform-sdl")
include(":host:window-api")
include(":host:window-sdl")
include(":host:draw-target-api")
include(":host:draw-target-gl")
include(":host:draw-target-software")
include(":host:toolkit-api")
include(":host:toolkit-compose")
include(":host:text-input-api")
include(":host:text-input-sdl")
include(":host:sdl-keys")
include(":host:input-api")
include(":host:input-sdl")
include(":host:file-dialog-api")
include(":host:file-dialog-sdl")
include(":host:clipboard-api")
include(":host:clipboard-sdl")
include(":host:cursor-api")
include(":host:cursor-sdl")
include(":host:cursor-compose")
include(":host:opener-api")
include(":host:opener-sdl")

// What a phone brings for the same contracts, over the application's context.
include(":host:android-context")
include(":host:opener-android")
include(":host:clipboard-android")
include(":host:main-dispatcher")
// Above the host's contracts rather than among them: an application made of windows, which is what the contracts add
// up to and what none of them answers on its own.
include(":host:app-windows")
include(":modules:places-api")
include(":modules:media-api")
include(":modules:media")
include(":modules:places")
include(":pages:pages-api")
include(":pages:history-api")
include(":pages:history")
include(":pages:pages")
include(":modules:editor")
// The catalogue's sources, one module each: the Hivens mirror and Modrinth. Each brings
// what it lists, a pack's page and its builds as a contribution of the catalogue API's
// source contract, which a third party implements the same way.
include(":modules:source-mirror")
include(":modules:source-modrinth")
include(":modules:format-curseforge")
// What stands in a pack beside its build, and how it is put there.
include(":modules:pack-mods-api")
include(":modules:pack-mods")
// The mod loaders, one module per family: what each knows of its own upstream, what it needs on disk and how the
// game starts with it, brought as a contribution of the launch API's loader contract. A build with none
// of them starts vanilla and nothing else, and a third party adds a loader the same way.
// What more than one of them needs and none owns is an artifact beside them, not a module.
include(":loaders:kit")
include(":loaders:forge")
include(":loaders:fabric")
include(":loaders:cleanroom")
include(":loaders:lwjgl3ify")
include(":loaders:liteloader")
// The language module: the words of the launcher and of every module, by namespace and
// key, in the languages that ship and in any a person adds as files. Its API is what a
// module looks its words up through. The window the launcher boots in already speaks, so
// the module answers its words before the host is up as well.
include(":modules:i18n-api")
include(":modules:i18n")
// The look: a manager that picks one provider per axis of the look from the person's choice
// and hands their answers to the composition, knowing no axis itself. The axes, their providers
// and the packs naming them are modules of their own under look/, built by the nexira.look
// convention plugin in buildSrc, their suites run together by :look:allTests.
include(":look:manager-api")
include(":look:manager")
include(":look:colour-api")
include(":look:colour")
include(":look:packs")
// The nx colour provider, which is the themes module: the themes that ship, the one made from the
// wallpaper, the ones modules bring and the person's own, which is in use and what decides dark and
// light, and where the choice is kept. Its module id, settings and files are still the themes
// module's, nexira.themes and themes.json, so no choice a person made is lost. Like the language
// module, it answers the theme before the host is up, since the boot window is drawn in the
// person's theme.
include(":look:colour-nx-api")
include(":look:colour-nx")
// The UI that steers the nx colour provider: the day and night switch, the mode, the theme picker.
include(":look:colour-nx-controls")
include(":look:motion-api")
include(":look:motion")
// The nx motion provider: nx's durations and curves.
include(":look:motion-nx")
include(":look:shape-api")
include(":look:shape")
// The nx shape provider: nx's corners, with no settings of its own.
include(":look:shape-nx")
// The rounded shape provider: the softer corners, for whoever prefers them to nx's.
include(":look:shape-rounded")
include(":look:stroke-api")
include(":look:stroke")
// The nx stroke provider: nx's strokes, with no settings of its own.
include(":look:stroke-nx")
include(":look:surface-api")
include(":look:surface")
// The nx surface provider: nx's planes, with no settings of its own.
include(":look:surface-nx")
include(":look:timing-api")
include(":look:timing")
// The nx timing provider: how long nx's tooltips wait, with no settings of its own.
include(":look:timing-nx")
include(":look:feedback-api")
include(":look:feedback")
// The nx feedback provider: nx's state layers, with no settings of its own.
include(":look:feedback-nx")
include(":look:type-api")
include(":look:type")
// The nx type provider: nx's bundled faces, with no settings of its own.
include(":look:type-nx")
include(":look:icon-api")
include(":look:icon")
// The Google icon provider: Material Symbols Rounded, every icon of it, with no settings of its own.
include(":look:icon-google-rounded")
include(":look:cursor-api")
include(":look:cursor")
// The system's pointers, and the nx cursor provider that stands on them, neither with settings of its own.
include(":look:cursor-system")
include(":look:cursor-nx")
include(":look:sound-api")
include(":look:sound")
// The pixel sound provider: blips and swishes made in code, for the pixel interface, with no settings of its own.
include(":look:sound-pixel")
include(":look:sound-nx")
// What previews and tests draw with: the interface it asks, and the
// implementation, which is in no application.
include(":look:preview-api")
include(":look:preview")
include(":apps:profiler-agent")
