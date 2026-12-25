---
title: Architecture
description: Modules, boot pipeline, dependency graph and the seams Nexira is built on.
---

## What a module is

A module is an extension of the launcher: one artifact, loaded at run time, that declares what it provides and what it requires by API id and version, reaches another module only through that module's API, and compiles against the kernel and its declared APIs alone. The launcher is empty by default, and an assembly is what gathers modules into an application.

A Gradle subproject is not a module. It is a place to put files. Most of this tree is cut into subprojects, and that cut is necessary but it decides nothing: a subproject on the class path announces nothing about itself, and two subprojects that reach into each other's implementation are one thing in two folders. The distinction is what makes progress measurable, so it is used literally throughout these pages. The word **part** below means a subproject, whatever state it is in.

### Where the parts live

The first segment of a Gradle path is the folder on disk: `:host:window-api` is `host/window-api`. The folder is
layout only and carries no meaning in the build.

| Folder       | Contents                                                                                                            |
|--------------|---------------------------------------------------------------------------------------------------------------------|
| `host/`      | the windowing host: one contract per thing a windowing system answers, their providers, and `app-windows` over them |
| `kernel/`    | the module contract, the widget kernel, the scope tree                                                              |
| `artifacts/` | parts with no owning subject that several others depend on                                                          |
| `engine/`    | the launcher's own machinery: `client-*`, `launch` and `pack-*`, no module among them                               |
| `ui/`        | drawing kits with no domain: `nx-ui`, `ui-layers`, `pixel-*`, `markup-compose`                                      |
| `pages/`     | `pages` and `history`, every `*-page` module and the kits they share                                                |
| `modules/`   | the modules, each beside its own `*-api`                                                                            |
| `look/`      | the look, one folder per axis and its providers                                                                     |
| `loaders/`   | one module per mod loader family, plus `loaders/kit`                                                                |
| `apps/`      | the assemblies that are run, and the agents injected into a game JVM                                                |
| `examples/`  | widget modules built against the published APIs only                                                                |
| `dev-tools/` | benches that are not shipped                                                                                        |

### The four states

| State     | What it means                                                                |
|-----------|------------------------------------------------------------------------------|
| built in  | still inside an application, not separable from it                           |
| split out | a subproject of its own, still reaching into another part's implementation   |
| a module  | declares itself, and compiles against the kernel and its declared APIs alone |
| waiting   | would be a module, but cannot move until another part has moved              |

Two ways of declaring exist today, and both count. The host layer writes a manifest into its artifact (`META-INF/nexira-module.properties`, written by the `nexira.module` build plugin, read by `module-loader`), which is what lets it be loaded as a jar. Everything else declares a `CompiledModule` in code with its `requires` and `uses`, and is compiled in. A test holds each compiled module's declaration against the API packages its classes actually name, so a declaration cannot drift from the code.

A module that is compiled in names itself on the class path, by the full name of its object in `src/main/resources/META-INF/nexira/compiled-module` (`src/jvmSharedMain/resources` where it is built for both platforms apart). The launcher takes every module it finds there and lists none, so what an application is made of is what its build puts on the class path: a `runtimeOnly` line brings a module and its absence leaves it out. Where the jars are put into one, for the AppImage and for the APK, these files are put together as well. They come by their ids, since a class path promises no order. Where the order is seen, the contribution says its place: `LoaderContribution.rank`, `NewsSource.rank`.

### What modules are for

So that an assembly can leave a part out, replace it with another implementation, or reuse it from a different interface without inheriting the first interface's presentation. Compiling a module into the application exists so that nobody is handed a bare launcher. It is not a way to make a part compulsory.

That is the only measure of whether this is working, and it is not a count of anything. The question of a part is what it forces on whoever takes it: the transitive closure of its main dependencies, and for each edge in that closure, the symbols the depending code actually imports. An edge nothing imports is an accident. An edge justified by one symbol means that symbol is in the wrong place.

`background-api` shows both faults. It once named one class of the widget kernel, the file a person picked, and an interface that only mentioned a wallpaper took the whole kernel with it. The class went to `file-picker-api`, whose subject it is. The dependency then stayed with nothing importing it, because `scope`, `module-api` and `services` came through it. An API declares the parts it names, each by itself, and not a larger part that happens to export them.

### Deciding: extend, a new part, a split, or remove the reach

Count the parts that name the thing, and let the count answer.

| What the measurement says                                    | What it means                  | Example                                                                   |
|--------------------------------------------------------------|--------------------------------|---------------------------------------------------------------------------|
| many parts name it and no module owns it                     | the subject has no home        | `PlatformPaths`, named by twelve modules: where the launcher's files live |
| one part names it                                            | it moves into that part        | eighteen such names for the pack page, seventeen for the Modrinth source  |
| it is a provider's own vocabulary and somebody else names it | remove the reach, move nothing | Modrinth's project and version types, read by the catalogue and a page    |
| one part covers several subjects that others name separately | split that part                | `client-core`                                                             |

Extend a module rather than write a new one when the thing is plainly that module's subject already. The test for "plainly" is whether you can say whose subject it is in one phrase without naming a reader: who reads it today says nothing about where it belongs, since today's readers are the shape being taken apart.

The third row is the one worth reading twice, because it is the only case where the right answer is to move nothing at all. A provider's wire vocabulary in shared ground makes a second provider impossible by construction, whatever the dependency graph looks like afterwards.

### What has no owner yet

Measured from the imports, by how many modules reach into the engine for it:

| Asked for                                                   | By  | Subject                         |
|-------------------------------------------------------------|-----|---------------------------------|
| `PlatformPaths`                                             | 12  | where the launcher's files live |
| `ISettingsService` and `SettingsData`                       | 7+2 | the settings, field by field    |
| `EngineSources`                                             | 2-6 | what a catalogue source answers |
| `SetStore`, `SignedIndex`, `TrustedKey`, `LauncherVersions` | 2   | the launcher's own update       |

More engine names are imported than these. The ones above are the subjects, and the rest travel with them.

### What cannot be done today

Worth knowing before planning anything, and none of it is a detail:

- A compiled module cannot be switched off. The disabled set reaches the jar loader only, so a module in the build is a module that runs, and the document decides only whether anything places its widgets.
- The list of compiled modules is a literal inside the assembly. Everything that consumes it already takes it as a parameter, so a different assembly is possible in shape, but the list lives in one file of `legacy-app` beside its own dependency declarations.
- Nothing is published, so an outside author can neither compile against the kernel nor assemble their own launcher from these modules.
- A domain's presentation cannot be reused. The packs contract is 873 lines and what draws it in the nx interface is 13716; the catalogue contract is 1616 against 10449. The pixel interface shows packs in 186 lines because it reuses the contract and reimplements everything else. There is no layer between a contract and a drawn widget, so the knowledge of what a page shows and in what order exists only fused to one design system.

### Where the parts stand

What a part may depend on is decided by the boundary rule in the root `build.gradle.kts`, and it fails the build rather than reporting. A part is finished when its allowed set is written there and the build passes. That is the whole measure.

There used to be a table of counts here, taken by a script that had to be told by hand which projects were shared artifacts and which were declared libraries. Two lists maintained by a person are not a measure of modularity: an entry left out invented offences, an entry added hid them, and the number they produced was an opinion wearing a figure. They are gone, and nothing replaces them. The declarations are the mechanism: a module names what it does not run without (`Nexira-Module-Requires`) and what it makes use of where it is there (`Nexira-Module-Uses`), the loader resolves those, and the compile graph is Gradle's business.

What is left to read off the tree is the shape below, which is stable, rather than a per-part verdict, which is not. The engine is what most parts still reach into: `client-core` and `client-launcher`, with `launch` on both, and `pack-ui-kit` among the interface kits.

`nx-ui` and `ui-layers` used to be reached without being named and are not any more: each declares itself and publishes its API at a version, and what draws with them names that version. Nothing inside those parts changed to make it so.

### Under everything

The bottom of the tree is the module system and the question of where a value lives, not the widgets.

| Part               | Role                                                                                                                                                        |
|--------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `module-model`     | `ApiVersion`, `ModuleGraph`, `ModuleManifest` and its format. Depends on nothing.                                                                           |
| `services`         | `ScopeLevel`, `LevelServices`, `SettingsDomain`. Depends on nothing, and knows no widget.                                                                   |
| `module-api`       | What a module is at run time: the contract, its contributions, its words, settings and files, and what the host offers every module alike. Names no widget. |
| `scope`            | `LevelScope`, `SourceKey`, `CommandKey`, the registries, the reads. Where a value lives and for how long.                                                   |
| `widget-model`     | The interface document, slot and widget identity. Compose-free.                                                                                             |
| `widget-api`       | The widget runtime: the slot renderer, the registries, the composition locals, and the kinds of contribution the kernel takes.                              |
| `widget-processor` | KSP processor that generates the widget registry from `@Widget`.                                                                                            |
| `widget-loader`    | Finds widget modules in the widgets folder at startup and hands their registries to the runtime, each after what it requires.                               |

The line that decides where a file goes: does it name a widget type (`WidgetDescriptor`, `WidgetInstance`, `WidgetRegistry`, `WidgetKind`, `SlotContent`, `NodePath`, `Document`)? If it does, it belongs to the widget kernel. If it does not, it belongs below it. That is why an artifact carrying nothing but keys no longer depends on the slot renderer.

### The host layer

The windowing system, split into contracts and providers. Every one of these writes a manifest, and the root build fails when one provider depends on another: contracts and third-party libraries are all a provider may name.

| Contract          | Provider                                 | What it answers                                                                                            |
|-------------------|------------------------------------------|------------------------------------------------------------------------------------------------------------|
| `platform-api`    | `platform-sdl`                           | the main thread, one event pump, frames, and the event vocabulary                                          |
| `window-api`      | `window-sdl`                             | a window held and commanded, the frame its content draws, its surface kind                                 |
| `draw-target-api` | `draw-target-gl`, `draw-target-software` | somewhere to draw a frame, as a Skia canvas                                                                |
| `toolkit-api`     | `toolkit-compose`                        | which graphics stack draws at all, as a swappable stack, and whether what it drew takes a press at a point |
| `input-api`       | `input-sdl`                              | what is held down now, and commanding the pointer                                                          |
| `text-input-api`  | `text-input-sdl`                         | turning the system's typing on, and where the caret is                                                     |
| `clipboard-api`   | `clipboard-sdl`, `clipboard-android`     | text in and out of the clipboard                                                                           |
| `cursor-api`      | `cursor-sdl`                             | the pointer's shape, named by meaning rather than by picture                                               |
| `file-dialog-api` | `file-dialog-sdl`                        | open, folder and save, answered through the pump                                                           |
| `opener-api`      | `opener-sdl`, `opener-android`           | handing an address to the system that opens such things                                                    |

Beside them, `app-windows` is an application made of windows over those contracts, and two artifacts are deliberately not providers, each because a thing two modules need belongs to neither of them. `sdl-keys` is the one scancode table, which two providers read in opposite directions and a provider may not take from another. `cursor-compose` is the cursor contract's shapes as Compose's own `PointerIcon`, which the look's cursor axis answers with and the Compose toolkit reads back: a pointer that names its shape rather than wrapping an AWT cursor is what lets an interface ask for a refusal or for progress at all, since AWT has no cursor kind for either, and what keeps `java.desktop` out of everything that asks for a pointer.

#### Asking for a pointer

A caller says what it means and stops there. Which glyph that is, whether the windowing system has one, and what stands in where it has not belong to the provider, so nothing above it carries one system's quirk.

| Who                    | What it knows                                   | What it answers with                             |
|------------------------|-------------------------------------------------|--------------------------------------------------|
| a widget               | what it does under the pointer                  | `Modifier.cursor(CursorRole.Link)`               |
| the look's cursor axis | role to meaning, as the person's choice decides | `CursorShape.pointer`, or null to leave it alone |
| `cursor-compose`       | nothing, it is the vocabulary                   | a `PointerIcon` carrying the meaning             |
| the toolkit            | how Compose asks for a pointer                  | `Cursors.show(shape)`                            |
| `cursor-sdl`           | the meaning's number in SDL                     | the desktop or the compositor draws it           |

The role never reaches the host and the meaning never reaches the widget. Three rules follow. A widget asks only through `Modifier.cursor(role)`, never through `pointerHoverIcon` or a `PointerIcon` of its own, and a case with no role means the axis gains a role rather than the call site working around it. A provider of the axis answers a meaning or null, never a picture of its own, since the person chose a cursor theme. The host reads the meaning and knows no role.

A new role is a minor step of `nexira.look.cursor`, a new meaning a minor step of `nexira.cursor.api`, and a meaning goes in only when most systems answer it outright and the rest have a stand-in named on the provider. A picture of one's own is not this axis at all: hide the pointer with `Cursors.visible(false)` and draw it, which is what the editor's drag ghost does.

Every call to one of these belongs on the thread the windowing system insists on, which `platform-api` offers as `Platform.main` and `Platform.onMain()`, and which replaces the toolkit event thread the launcher used to hop to. The providers hold callers to it rather than trusting them: the clipboard, the input and the typing all check it and throw where it is not kept. The exception is the file dialogs, whose calls suspend and answer through the pump, so a caller waits rather than hops.

`main-dispatcher` makes the `Dispatchers.Main` of kotlinx that same thread. An assembly brings it beside its platform provider, so coroutine code that switches to the main dispatcher lands on `Platform.main`, not on the AWT event thread that `kotlinx-coroutines-swing` would give.

A window offers only the actions the compositor declares. `window-sdl` reads `xdg_toplevel.wm_capabilities` on Wayland itself, since SDL does not expose it, and reports maximize and minimize from it in `WindowState.allows`, so a frame drawn by a module shows no button the compositor would ignore. Nothing guesses by the name or the kind of the window manager.

**Provider lookup.** Each contract resolves its own implementation through `ServiceLoader` over the contract
interface: `Platform.found`, `Windows.found`, `TextInput.found`, `Cursors.found`, `Clipboard.found`,
`FileDialogs.found`, `Opener.found`, `DrawTargets.found()`, and the same mechanism in `AppInformation.found`, `AudioOutput.found`, `Vectors.found` and `Rasters.found`. A provider ships
`META-INF/services/<contract>` naming its implementation. Consumers reference the contract only; the assembly selects
the implementation by what it puts on the class path. `Platform.found`, `Windows.found` and `DrawTargets.found()` throw
when nothing answers, the rest return null.

`DrawTargets.found()` is a function because its answer depends on the machine. The providers are asked in turn through
`usable(attempt)`, the GPU ones before the processor, and the first that can draw here is returned. `attempt` is an
optional marker file for a question that can itself end the process: written before it and deleted after it, so the next
start finds it and knows. `DrawTargets.drawsWith` names what the window has to be opened for, and `app-windows` fills
`WindowSpec.surface` from it. The machine is asked before any window exists, so the answer can be wrong: a window refused
with the GPU is opened once more over `DrawTargets.processor()`, which then draws every later window of the run.
`AppWindows.drawsWith` publishes the change.

`Platform.found` constructs the provider on first access and the provider initialises the windowing system there, so
the first access must happen on the process's main thread. The window, typing, cursor, clipboard and file dialog
providers read `Platform.found` themselves instead of taking a pump as a constructor argument, and `platform-sdl`
reads the application's name and identifier from `AppInformation`. One contract stays explicitly constructed by the
host: the toolkit, which is fixed by the language the interface is written in (`Toolkit<ComposeUi>`).

`dev-tools/mini-app` is the smallest assembly of all this: `miniApp(title) { }` opens one window with an interface in
it. Its code names contracts only and its providers are `runtimeOnly` lines of its build file. A bench depends on
`mini-app` and names no provider of its own. 

**Assemblies.** A launcher is a Gradle project with a list of modules and no code, made one by the `nexira.assembly`
plugin: `apps/andromeda-desktop` and `apps/mottie-desktop`. The module that is the application is one of the list, and
`assembly { application = ... }` names its main class. `apps/boot` starts every one of them: it reads `boot.conf` and hands
control over. The modules are on the class path by then, named in the manifest of `boot.jar`, so the JVM's own loader
takes them all: one loader, and one whose classes can be kept ready in a class archive. It depends on nothing. `layout` lays a launcher out under `build/launcher`, `run` starts it from there.

An assembly is held to a budget. `assembly { budgets { } }` names a screen and the frames, the processor time and the
memory it may take at rest, and `budget` starts the launcher as it is laid out, leaves it alone and fails where one of
them is over. `dev-tools/budget` measures: `boot.conf` names it as the application and it calls the real one, so the
launcher holds no code for it. It also counts the classes and the live objects of every jar. CI runs it on Linux.

No event type names a provider's library. No SDL, no LWJGL, no AWT, no Compose appears in the vocabulary, and a contract test reflects over the sealed subclasses and fails on one. A provider may use any library inside itself.

### Sound, playing and the player

Each part names only the one below it. A playback has a sound, and one of `video-api` a picture as well.

| Contract       | What it answers for                                                         | What it does not know           |
|----------------|-----------------------------------------------------------------------------|---------------------------------|
| `player-api`   | the channel and who holds it, the queue, repeat, the commands that drive it | a decoder, a sound server       |
| `playback-api` | one file or stream: started, paused, moved, and where it is                 | a queue, a wallpaper, a control |
| `video-api`    | a playback with its picture, and the picture at any place of the file       | an address, a control           |
| `audio-api`    | where the sound leaves, and what the server granted                         | what is playing                 |

`playback-skinema` answers `playback-api` on a desktop and `playback-media3` on a phone, each found on the class path as `audio-libsound` is. `player` answers `player-api` over the players the modules contribute: `music`, and `backgrounds-skinema` while the wallpaper's sound is linked to the player. What shows the channel outside the launcher and drives it from there is a `PlayerRemote`, and `media-session` is the desktop's. Android binds a service of the application instead, which reads the same two keys. `player` also pauses what holds the channel when `audio-api` says that the output it was heard through is gone. A live stream has no pause and goes on.

### A video by its address

| Contract          | What it answers for                                                     | What it does not know |
|-------------------|-------------------------------------------------------------------------|-----------------------|
| `media-api`       | showing a video over the window or in place, with controls or without   | a file, a decoder     |
| `video-fetch-api` | which addresses are videos, and the file of one: on its way, there, not | a picture, a sound    |
| `video-api`       | a playback with its picture                                             | an address            |

`media` is the player: it asks `video-fetch-api` for the file, `video-api` for the video, and draws. A page that wants a video places `media.video` or fires `MediaKeys.ShowVideo`, and names neither of the other two. One with several publishes them as `MediaKeys.Playlist`, and the player leads from each to the next.

`video-fetch` keeps the files and fetches those that lie at their address. A module that can fetch from another place contributes a `VideoFetcher`, as `video-fetch-ytdlp` does for the pages of video services. A page says more than where its file is, so `video-fetch-api` answers with the name, the author, the picture and the qualities as well. It runs a program of its own, so it is the desktop's alone: on a phone such an address is `VideoFetch.Elsewhere` and is opened where it lives.

`video-skinema` answers `video-api` on both platforms. A video is one for each address however many places show it. The page and the full screen draw the same one in turn, so nothing is handed over between them. The full screen is asked of the window itself, through `HostSystemKeys.Window`. A video sounds on a stream of its own beside the player's channel and never takes it.

### Sound

Three names in the tree carry the word, and no one of them stands in for another.

| Contract         | Who answers it                      | What it answers                                                           |
|------------------|-------------------------------------|---------------------------------------------------------------------------|
| `audio-api`      | `audio-libsound`                    | where a decoder's sound leaves the launcher, as one stream of the process |
| `sound-api`      | the mixer in `sound`                | a clip a module plays, mixed with every other module's into one line      |
| `look/sound-api` | `look/sound-nx`, `look/sound-pixel` | which sound the interface makes in answer to a press                      |

`audio-api` is what plays music and video. It answers with a stream of libsound's, `AudioSink`, and carries `libsound-core` for it, which is contracts alone and depends on nothing. So a part that only makes a sound brings no decoder with it. A skinema player takes the stream through `audio-skinema`, which depends on sound, never the other way round. A stream says what it is for: music, a picture's soundtrack, the interface, or a notice. The desktop reads the role as policy rather than as a label, since it routes by it, decides what a media key pauses and decides what ducks under what. A video announcing itself as music is paused by a key meant for the music player and ducked by nothing.

What a provider buys over the line a decoder would open for itself is that the stream is the launcher's: one row in the system mixer under the launcher's own name and icon, one connection to the sound server however many things play at once, a level that is the stream's on the server's graph rather than a gain mixed into samples on their way into a buffer, a depth the caller asked for, and a role the desktop can act on. On Linux libsound speaks PipeWire natively rather than through its PulseAudio server.

Null is an ordinary answer at every step. A machine with no device, a backend whose system library will not load, a stream the server refuses: each of them means the decoder opens its own line as it did before, so losing the row in the mixer never costs the sound. A build with no provider finds `AudioOutput.None`, which answers null to everything, so the branch stays at the one place that knows what to do without a stream.

The contract finds its implementation itself: `AudioOutput.found` looks for a service of the contract's own interface on the class path, which is where a provider registers. So a caller names the API and nothing else, with no key to read, no service to resolve and nothing in an application to hand it over, and an assembly chooses the provider by putting it on the class path. The connection count is the provider's own business: a module is loaded once, and `audio-libsound` holds one backend however many players open a stream on it, which is what keeps the launcher one row in a volume panel. `legacy-app` neither declares nor implements any of it.

`AudioOutput.onLost` says that an output which was sounding is gone, headphones above all. libsound says only that something about the devices moved, so `audio-libsound` compares the lists: an output that was the default one, or that the server had awake, counts. It waits a third of a second first, since Bluetooth headphones that change their profile go and come back. Choosing another output is no loss.

The clip mixer writes to the same output. It used to open a connection of its own, which made a launcher playing a video and making a sound hold two of them and show two rows in a volume panel. It asks the contract for a stream now, the interface's own at the shortest depth the server will grant, because a press has to be heard with the press. That also took the platform out of it: the mixer was silent on Android because it knew one backend and that backend had no Android, and it now plays wherever a provider answers, with nothing in it to change.

`SoundOut.found` is the mixer, found on the class path as the audio output is. The interface's sounds are off until the person turns them on, and while they are off, or a game runs, no clip is made and no stream is opened. Under music they are half as loud. The components play the sound axis's answers themselves: a press and a switch in the kit's press modifiers, a step in the slider, a turn in the tabs, an opening and a closing in the dialogs. So a module that draws with the kit is heard without a line of its own.

The shape of a stream is asked for, not found out by a refusal: `AudioSink.accepts` answers for a format before it is opened, `capabilities` for what the backend can do, and `latencyNanos` for the latency the server granted. A stream refuses a format it does not accept and never substitutes another. That rule matters most: a sink that takes six channels and lays them out as `5.1` where the file said `5.1(side)` plays a film's rear channels through its sides, and from above it is indistinguishable from a sink that worked.

### The shared artifacts

Things nobody owns as a subject, which anything may depend on freely: `files` (write whole or not at all, refuse a path out of its root, unpack under a budget), `http` (which client a request goes out on), `transfers` (resume, block repair, mirrors, digests, a stall noticed), `clock`, `cache`, `redaction`, `action-ring` (the last things that happened, for a report), `machine`, `nbt` (Minecraft's tag format, with a limit on size and depth), `process-memory` (what the process costs, with `process-memory-hotspot` for what only a desktop's JVM says), `jvm-args`, `file-manifest`, `read-only-stores`, `xodus` (the one configuration every Xodus database of the launcher opens from), `settings-files` (where the settings domains of the modules are kept, which every application answers alike), `pixel-art`, `pictures` (where a picture off the network lives between the places that draw it), `loaders/kit`.

The test that tells a shared artifact from a module: **can a change in this thing break somebody who named nothing?** A table of scancodes cannot, so no version of it is worth negotiating. A component library of twenty thousand lines can, and does it silently, so it is a module and wants an id and a version. Owning a subject is the wrong question: a module may be nothing but a library.

`markup-compose` converts the markup a catalogue description is written in, Markdown with HTML in it, into Compose. It was called `rich-text`, which named a kind of text rather than the job, and the name said nothing about what the module is for. It depends on `nx-ui` and `ui-layers`, which it names, and on two functions of `pack-ui-kit` for opening a link, which is not the pack kit's subject and is the one thing left to move.

### The engine and its subjects

| Part                                                  | Role                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |
|-------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `app-information-api`, `app-information`              | Application identity: display name, reverse-DNS id, `app_id`/`WM_CLASS`, icon name, desktop entry, version and the time of the commit it was built from, the upstream service name passed as `minecraft.launcher.brand`, and the `owner/repo` slug issues are opened against. Resolved through the contract's own lookup.                                                                                                                                                                                                                                          |
| `app-notices-api`, `app-notices`                      | What the application ships from others and the licenses it is under: the libraries of the assembly's class path, the fonts, icons and native libraries its modules carry, the licenses' texts and the application's own. Read off what the assembly's build wrote, resolved through the contract's own lookup.                                                                                                                                                                                                                                                     |
| `notices-api`, `notices`                              | The notices: the board they are posted on and the history kept of them. A button on one is a command and its argument, run by what draws it.                                                                                                                                                                                                                                                                                                                                                                                                                       |
| `client-core`                                         | What is left of the engine's core after the plumbing came out: the domain models, the service interfaces, the subjects not yet moved.                                                                                                                                                                                                                                                                                                                                                                                                                              |
| `client-launcher`                                     | The engine: the service declarations, the mirror client and sync, the archive installers and the two updaters the sources drive.                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| `pack-apply`                                          | What every change to an installed pack runs inside: the snapshot to return to, the journal marker that outlives a crash, and the one rollback, files into the instance and build onto the record.                                                                                                                                                                                                                                                                                                                                                                  |
| `pack-content`                                        | The files of an installed pack: the two names of a file that can be switched off, the record of what the pack placed, the pictures it carries, the files an instance keeps about itself, the scan an update compares with, and the one rule for what `mods/` may hold, asked by a sync, a launch and a reattach.                                                                                                                                                                                                                                                   |
| `pack-scan`                                           | What is installed in a pack's folder, read from the archives: names, versions, icons and loaders, what a mod provides and requires, and what of that is missing. Keeps its answers in a cache.                                                                                                                                                                                                                                                                                                                                                                     |
| `launch-api`, `launch`                                | The launch: its state key, what a game is launched with where its pack sets nothing (a settings domain), the controller, the game host, the command, the natives, runtime provisioning, what a pack can be made to run on (`RuntimeChoices`), and the contract a mod loader is brought in through.                                                                                                                                                                                                                                                                 |
| `loaders/*`                                           | Six modules, one per family of mod loader (Forge, Fabric, Cleanroom, LiteLoader, LWJGL3ify, and the kit they share). The launch knows no loader's name, so a third party adds one as a jar.                                                                                                                                                                                                                                                                                                                                                                        |
| `packs-api`, `packs`                                  | The pack record with where its files are, the store of records, the keys over them, among them the ones that make a pack and import one, and the values a move between builds is told in. `packs` answers the keys and does the work: installs, updates and the pass that applies them by itself, the recovery of one a crash interrupted, repair, detach, reattach and delete, a pack's size and cover, the notices of how an install or an update ended, and what the person chose about packs updating by themselves (a settings domain).                       |
| `pack-store-xodus`                                    | The records of installed packs in a Xodus database, answering the packs API's `PackRepository`. One store of several possible, found on the class path.                                                                                                                                                                                                                                                                                                                                                                                                            |
| `vector-api`, `vector-resvg`                          | Turning a vector document into pixels: the ask, the two limits an untrusted document is held to, and resvg behind it through java.lang.foreign. Its own task rather than a part of keeping pictures, since the loader owns where a picture lives and this owns what a document looks like drawn. The library itself ships with the provider: the jar carries the bundle built for the platform it was assembled on and unpacks it into the system's cache on first use, and a path named by `nexira.resvg.library` wins over it, with the machine's own copy last. |
| `raster-api`, `raster-skia`, `raster-android`         | Reading a raster picture (PNG, JPEG, GIF, WebP) into straight RGBA pixels and writing pixels as PNG, with the size read from the header and checked against a pixel limit before any decoding. Skia answers it on the desktop and the Android graphics library on a phone, so neither the content scan nor the window icon loads java.desktop's native image code. The wardrobe tells skins apart by the pixels it reads through it.                                                                                                                               |
| `catalogue-api`, `catalogue`                          | The catalogue engine over the sources modules bring, naming none of them.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| `source-mirror`                                       | The Hivens mirror as a catalogue source: its packs and its community's, a pack's page and builds, installs, updates, reattach and repair.                                                                                                                                                                                                                                                                                                                                                                                                                          |
| `source-modrinth`                                     | Modrinth as a catalogue source: its modpacks, installs, updates, reattach, and its project search.                                                                                                                                                                                                                                                                                                                                                                                                                                                                 |
| `client-auth`                                         | The sign-in SPI: `AuthProvider`, the capabilities, the account store, the credential manager, `GameSessions`, by which a launch asks who plays, and the two seams a provider answers for how an account looks and for putting a picture on it.                                                                                                                                                                                                                                                                                                                     |
| `client-auth-smartycraft`                             | The SmartyCraft provider, which speaks to our own service and not to their site.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| `client-auth-microsoft`                               | The Microsoft provider: the sign-in with a device code, the skin and the capes of an account, and changing them. Draws nothing and decodes no picture.                                                                                                                                                                                                                                                                                                                                                                                                             |
| `app-files-api`, `app-files`                          | Where the application keeps its files on this system: the folder, named after the application, and moving it at the next start. Asked anew each time, the contract finds its provider itself. What lies in the folder is each part's own business.                                                                                                                                                                                                                                                                                                                 |
| `app-instance`                                        | One copy of the application on one data folder: the lock a start takes, and the signal a second start leaves so the first comes to the front.                                                                                                                                                                                                                                                                                                                                                                                                                      |
| `accounts-api`, `accounts`                            | The account, the session, and signing in as a subject.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| `smartycraft-api`                                     | What only a SmartyCraft account has: the balance and the clan. The provider answers it, since no other account has either.                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| `wardrobe-api`, `wardrobe`                            | The person's skins and capes: the library on disk, the game's own skins, the skins of players, and dressing whoever is playing through the accounts' keys. Draws nothing: a texture is the path of a file.                                                                                                                                                                                                                                                                                                                                                         |
| `update-sets`                                         | The launcher as a set on disk: the signed release index, the sets under the data directory and the pointer to the one that runs, how versions order, and the start the installed launcher hands to the newest set. A library the update and the bootstrapper both read.                                                                                                                                                                                                                                                                                            |
| `starter`                                             | What the launcher as installed runs first, a native binary: hands the start to the newest set and waits until it draws, or lets the installed launcher start. No second JVM.                                                                                                                                                                                                                                                                                                                                                                                       |
| `update-api`, `update`                                | The launcher's own update: finds the release for the channel, makes its set from the files that changed, never gives up on a bad line, and keeps what the person chose about it in its own settings. It asks the host for nothing of its own.                                                                                                                                                                                                                                                                                                                      |
| `video-fetch-api`, `video-fetch`, `video-fetch-ytdlp` | The file of a video by its address. `video-fetch` keeps the files under a limit and fetches the plain ones, `video-fetch-ytdlp` fetches from the pages of video services on a desktop.                                                                                                                                                                                                                                                                                                                                                                             |
| `video-api`, `video-skinema`                          | A playback with its picture, and the pictures a timeline is looked through by. skinema answers it everywhere.                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| `playback-api`, `playback-skinema`, `playback-media3` | Playing one file. skinema answers it on a desktop, Media3 on a phone, where a call or another player pauses it.                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| `player-api`, `player`, `music`, `media-session`      | The channel and what plays on it. `player` holds it, `music` is the queue of the person's files, `media-session` shows it to the desktop and takes its keys.                                                                                                                                                                                                                                                                                                                                                                                                       |
| `client-tray`                                         | The system tray behind one interface, on libtray.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  |
| `client-window`                                       | What is left of the launcher's own window handling after the move onto the host: the geometry, the minimum size, where the frame can be grabbed, and how the window was left.                                                                                                                                                                                                                                                                                                                                                                                      |
| `system-api`, `system-info`                           | What the system does for a module, opening an address, a folder or a file and holding the clipboard, the machine's facts read once a run, and, from the host, what it can do, the screens and the window a widget is drawn in.                                                                                                                                                                                                                                                                                                                                     |
| `window-input-api`                                    | What a person does in a window that nothing drawn in it took, and where the pointer is over it. The host answers it.                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| `console-api`, `console`                              | The game's console: the lines printed, the session files, the game's input and the console's own commands.                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| `sessions-api`, `sessions`                            | The running games, each with its pack and when it started.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| `news-api`, `news`                                    | The news: every channel the modules bring as a `NewsSource`, with what is loaded of each. `news` keeps them and knows none, and each channel is a module: `news-curated` ships lines, `news-syndication` reads an address the person names, `news-minecraft` the releases of the game, `news-packs` the builds that came out for the installed packs, SmartyCraft's own module brings its site.                                                                                                                                                                    |
| `history-api`, `history`                              | Where a composition has been, where it is, and where forward leads.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| `i18n-api`, `i18n`                                    | Looking words up by namespace and key, every language, a person's own files among them, with the message syntax and the plural rules.                                                                                                                                                                                                                                                                                                                                                                                                                              |
| `client-i18n`                                         | The launcher's own words, the `nexira` tables for every shipped language.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| `boot-api`, `boot-screen`                             | What a boot screen is handed, how far the boot has come, and the launcher's own boot screen as a module.                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| `recovery-api`, `recovery`                            | What a launcher that died draws: at boot, in a crash loop, or when the person asked for recovery. Why it is there, the crash, what may be switched off and what may be reset. The key is read before the boot, because the modules are what it survives.                                                                                                                                                                                                                                                                                                           |
| `diagnostics-api`, `diagnostics`                      | The report of a crash, written with no services so that it works before there are any, and the bundle a person sends with a report. Secrets and the home folder's name are taken out of both.                                                                                                                                                                                                                                                                                                                                                                      |
| `worlds-api`, `worlds`, `worlds-nx`                   | The worlds and the server list of a pack, read from the files the game keeps, and again when its game ends. `worlds-nx` draws them as the widget `worlds.pack`, which the pack page places by kind: without it the page has no tab for them. A server is asked who plays on it while its tile is on screen.                                                                                                                                                                                                                                                        |

A module that shows any text registers its own localisation through the i18n API: it ships `src/jvmSharedMain/resources/i18n/<module id>/{en,ru,de,ja}.properties` and reads keys out of that namespace. There is no shared table to add a string to, and formatting a size or a date is done by the module with its own strings. `check-localization.py` fails on a key a module reads and does not ship, on a module that reads the strings of `client-i18n`, on localization files inside an API, and on Cyrillic text in code.

### The look

The look is split into axes, each a module of its own under `look/`, and a module may add one. An axis is a contract (`look/<axis>-api`) plus any number of providers that answer it. The axes that ship: colour, motion, shape, stroke, surface, timing, feedback, type, icon, cursor and sound. The nx family answers most of them, `look/shape-rounded` answers the shape the launcher ships with, `look/icon-google-rounded` answers icons alone, `look/cursor-system` answers from the person's own cursor theme, and sound has two answers, the dry knocks of `look/sound-nx`, which the launcher ships with, and the old console of `look/sound-pixel`.

`look/manager` picks one provider per axis from the person's choice and knows no axis. `look/packs` holds the packs that ship, the default one being `nexira`, each naming a provider family per axis. `look/preview` and `look/preview-api` exist so a component library can draw its previews and tests without knowing any of them, and are on no application's class path.

### The interface

| Part                                                                                          | Role                                                                                                                                                                                                                                                                                                 |
|-----------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `nx-ui`                                                                                       | The design system: tokens, surfaces, primitives, and the drawing of whatever the axes answer.                                                                                                                                                                                                        |
| `ui-layers`                                                                                   | What a window draws above its own content, bottom to top, and where input stops.                                                                                                                                                                                                                     |
| `pixel-ui`, `pixel-art`                                                                       | The pixel interface's own drawing, by hand on a canvas.                                                                                                                                                                                                                                              |
| `pages-api`, `pages`                                                                          | What a page is, and the router over the pages modules contribute.                                                                                                                                                                                                                                    |
| the `*-page` modules                                                                          | One module per destination, each answering its own page API and drawing `screen.<id>`: home, browse, project, project build, pack, pack versions, catalogue pack, settings, profile, wardrobe, about, background, console, theme picker.                                                             |
| `library-page`                                                                                | Every pack there is as the widget `library.packs`, with a search over them and the ways to add one. It has no destination of its own: the shipped home holds the widget.                                                                                                                             |
| `pack-page`, `pack-page-card`                                                                 | An installed pack's page and its styles, a style being a widget that places the page's parts. `pack-page` draws the stage, `pack-page-card` the card of 2.5.2, and `PackPageKeys.ChooseStyle` picks one.                                                                                             |
| `pack-ui-kit`, `content-kit`, `catalogue-kit`                                                 | What the pack and catalogue pages share.                                                                                                                                                                                                                                                             |
| `editor`                                                                                      | The resident that arranges a composition, on the kernel's document and module list.                                                                                                                                                                                                                  |
| `backgrounds`, `village`                                                                      | What stands behind a composition: `backgrounds` answers `background-api`, keeps the settings in `background.json`, takes a picked file in and draws the wallpaper or the source chosen. The pixel-art village belongs to Pixelaria and is not compiled into Andromeda: it stays a module of its own. |
| `backgrounds-skinema`, `backgrounds-tilt`                                                     | What is brought to `backgrounds`. Through skinema: videos, animations and the pictures only its decoder reads, with their sound, on the desktop and on a phone. `backgrounds-tilt` moves the wallpaper by the tilt of a phone.                                                                       |
| `places-api`, `places`, `sky`, `packs-place`                                                  | Pixelaria: a single host widget that draws a world and takes contributions, with no document and no editor.                                                                                                                                                                                          |
| `decor-api`, `decor`                                                                          | What moves over the interface and what it is seen through: fields of particles and screen effects. `decor-api` is how a module brings either, `decor` draws them and keeps what the person set.                                                                                                      |
| `file-picker-api`, `file-picker`, `file-picker-android`                                       | Files and folders the person picks. A page asks through `file-picker-api`, `file-picker` answers on a desktop over `file-dialog-api`, `file-picker-android` on a phone.                                                                                                                              |
| `rails-api`, `rails`                                                                          | The frame a composition is arranged in: the left rail with its entries, the content and the right rail. An entry opens a screen by its id. `rails-api` lets a widget of another module stand in a rail and tells which entry the person is in, by the way they went.                                 |
| `title-bar`                                                                                   | The bar a window draws in place of the system's frame, over the window it is drawn in alone: the caption buttons, the lane it is dragged by, and slots.                                                                                                                                              |
| `trail`                                                                                       | The way the person went through the pages, over `history-api`.                                                                                                                                                                                                                                       |
| `layout-containers`, `news-feed`, `notices-nx`, `sessions-strip`, `players`, `input-bindings` | Widgets of their own subjects.                                                                                                                                                                                                                                                                       |
| `activity`                                                                                    | The list of what the launcher is doing. It knows no work of its own: a module tells of its work through an `ActivitySource`, and this one reads them all.                                                                                                                                            |
| `activity-nx`                                                                                 | That list and what the view on screen has selected, drawn with the kit.                                                                                                                                                                                                                              |
| `accounts-nx`                                                                                 | The player's face on the rail with the card of accounts it opens, the sign-in forms and the question for the code a launch waits on, drawn with the kit. `AccountKeys.ShowAccounts` opens the card from elsewhere, and goes unanswered where the rail has none.                                      |
| `client-render3d`                                                                             | 3D: the rasteriser, the scene graph, the skin rig built on them and the shader that draws it. Knows no look, the caller says the colour, the motion and the pointer.                                                                                                                                 |
| `media-api`, `media`                                                                          | The video player: in place on a page, over the window and on the full screen, with its controls. It names no decoder and reaches no network.                                                                                                                                                         |
| `activity-api`, `background-api`, `sound-api`                                                 | The contracts the above read.                                                                                                                                                                                                                                                                        |

A wallpaper is read by its bytes and not by its name. A picture `raster-api` reads and that stands is `backgrounds`' own. Anything else is asked of the `WallpaperMedia` the modules brought, in their order, so a build without `backgrounds-skinema` draws pictures, shows an animation as its first frame and plays no video. The effects, the scale and the parallax are put on whatever comes back, and what moves the wallpaper besides the pointer is a `WallpaperSway`.

`nx-ui` depends on Compose, coroutines and serialization, on the contracts of the look's axes, on `ui-layers` and on `i18n-api`, and on no other part of this project. A component belongs there only if it names no domain type and resolves no string of its own. The one thing in the kit with words of its own is the menu a right click opens on a text field: foundation makes its items, so no caller has a chance to name them.

Two visual directions exist and they do not ride the same mechanism. **Andromeda**, the `nx` modules, is panels and rails on a flat page, and its standard document is 124 widgets with 24 placements, so free placement inside a slot is load-bearing. **Pixelaria**, the `place` modules, draws a world, and its document is five widgets and no placement at all, because one host widget draws the world and the rest arrives as contributions.

### The applications

`legacy-app` is the old launcher, slowed rather than frozen: it takes no new feature, and it does take tech debt, the window host and repairs to how it looks. Its allowed dependencies are listed by hand in `apps/legacy-app/frozen-dependencies.txt`, and the root build fails on anything else, so a line is added deliberately with the change that needs it. It now runs on the host layer: one window, one pump, from start to exit.

`android-app` is the Android application, left out of a build on a machine without an Android SDK. It is the only part in the tree that names `legacy-app`.

There is no Gradle project called `:app`, and that is not the same as the host being unwritten. The host of the scheme is the layer above: the platform, the window, the drawing target, the toolkit and the rest, each a module answering a contract, with `app-windows` over them as the application made of windows. `legacy-app` already runs on all of it. The entry point is `apps/boot`: it reads `boot.conf`, which names the main class of the application module, and hands control to it, with every module already on the class path through the manifest of `boot.jar` (see Assemblies above). It draws nothing and owns no setting. The new interface runs today in `dev-tools/interface-bench`, which drives the modules over `app-windows`.

Beside them: `authlib-agent` redirects the game's authlib endpoints for a bound join, `profiler-agent` watches heap and GC inside the game JVM, `client-core-testing` and `nx-ui-testing` hold test doubles and a render of a component in one theme and `examples/` holds three widget modules built the way an outside author would build one.

### One boundary nothing enforces mechanically

`client-launcher` and everything below it carry no `java.awt`, `javax.swing` or `javax.imageio` import. That keeps the toolkit above the engine, and the part of the engine Android shares could not use AWT anyway. The only AWT-looking strings down there are JVM flags handed to the game process.

## Boot

The pipeline is split so a window is on screen before the slow work runs.

1. `LauncherBootstrap.preWindow` -- milliseconds only. Resolve the logs directory before the first logger call, stamp a session id into a system property so every log line traces back to one process, take the single-instance lock. A duplicate launch exits here without flashing a window.
2. The window opens and renders the boot threshold, in the theme and the words the modules compiled into the launcher answer before the boot (see [Themes](#themes)).
3. `LauncherBootstrap.completeCore` -- on a background thread. Apply a pending data-directory move, re-resolve paths after it.
4. `LauncherBootstrap.finishBoot` -- detect a pending migration, then declare and start the services.

Progress is reported as four phases (`Data`, `Network`, `Migration`, `Modules`) that drive the threshold's bar.

The toolkit-touching edge lives in `dev.hivens.ui.bootstrap.GuiBootstrap`: the X11 window-class override, the Skiko vsync property, a one-line display diagnostic, and a crash handler that surfaces a Swing dialog.

## Shell recovery

One window, one event loop, from start to process exit. The window is opened before the services exist, so the boot is drawn behind it, and it is never made again: a crash takes the interface tree down and a fresh one goes into the window that stayed. That is what keeps a recovery from flashing the window and from having the window manager place it somewhere new.

It used to re-enter Compose Desktop's `application {}` for each restart, because that call owned the thread and returned when the window closed. The windowing system allows one owner of its thread and one pump, so there is nothing to re-enter: the loop runs once and the recovery happens inside it, through `AppWindow.reopen`.

The escalation is unchanged: retry with a fresh composition, latch safe mode on a crash loop, and give up on the interface where safe mode itself crashes, after which a terminal dialog is shown off the loop's thread. A crash that ran through a widget module's code switches that module off before the restart, because retrying the same crash would only count down to safe mode.

The services and the data directories are created outside all of it, so a restart keeps data, session, audio playback and history. Only what the composition held is lost.

Whether the interface was given up on is answered explicitly rather than inferred, because the loop ending cannot say it: the person closing the last window and nothing being able to compose in it look identical from there, and the installed launcher reads a clean exit from a set that never reported up as somebody quitting at the threshold.

A separate recovery entry (an environment variable, a command-line flag, or a one-shot marker file) renders the recovery surface before the services exist at all, so a broken module cannot take the recovery path down with it.

## Dependency graph

There is one system of services, the kernel's (the `services` module, `dev.hivens.services`), for the host and the modules alike. The host is a node of the module graph, `nexira.host`, and declares its own services there by the same rules a module does: each is made the first time something asks for it, closed with its level, and read by type. What the host offers a module it lists in one place (`HostOffers`): to every module, under one of its APIs, or made for each module, and everything else stays the host's own. Static analysis still cannot see the graph: a class asks for an interface and never names the implementation.

The engine declares its services in parts shared with Android, called from `launcher()` -- `network()`, `auth()`, `cache()`, `runtime()`, `mirror()`, `launchPipeline()`, `app()` -- and three that only the desktop has, called from `desktop()` -- `desktopHost()`, `desktopEntry()`, `desktopImport()`. Membership is grouping only; all are declared together, and `launcherGraph` lays them over nothing and starts them.

The UI declares its own services through the `extra` handed to `GuiBootstrap.completeBoot`, `ui()` in `dev.hivens.ui.Launcher`, which calls the shared `uiCore()`. That is the direction guard: the engine imports no UI type, and the UI still lands in the same graph. The host's own shell reads the graph through `HostGraph`, and a widget reads none of it, only keys.

Some services are eager, made at start in the order declared: platform paths, the data directory, the settings restore hook, the shutdown hook that cancels the app's scope, a pass that puts back any `fml.toml` a session left changed because the launcher closed before its game did, and the interface's drivers. The app's scope itself is made before the services, so the app level's services run under it. Everything else is made on demand.

Some services alias one instance rather than construct a second. The credential manager is declared as both the read-only credential store and the account store; the pack update service is declared as the updater contract, and the background auto-updater as the status hub the UI reads. The picture loader's `Call.Factory` is the same `OkHttpClient` every other request goes out on.

## The network

Every HTTP request goes out on one `OkHttpClient`, declared in `network()`, with strict TLS and nothing that relaxes it for any host. A certificate the JVM refuses is a server that was not reached: the call fails, and the sign-in at start tries again on its backoff.

One thing goes another way, since it is no HTTP: the servers of a pack's own list. `modules/worlds` opens a plain socket to each of them, and asks the system's DNS for the record a domain may keep of its server. It does so only for the tiles a person has in view.

`HttpClientProvider` is what a service takes, the same client behind Ktor. It leaves redirects to Ktor, which refuses one from https to plain http, because this client fetches whatever a pack manifest names. The picture loader takes the client itself as a `Call.Factory`.

What one server needs, the call to it says. The SmartyCraft bridge has waits of its own in `server-config.json`, and `BridgeClient` puts them on each request. SmartyCraft's site is asked for nothing: its address is there for the links a person opens in their browser.

## Data directory

Resolved in order: the `NEXIRA_DATA_DIR` environment variable, a `data-dir` key in a bootstrap config that deliberately lives outside the data directory, then the per-OS default.

| OS      | Path                                                      |
|---------|-----------------------------------------------------------|
| Windows | `%LOCALAPPDATA%\Nexira`                                   |
| macOS   | `~/Library/Application Support/Nexira`                    |
| Linux   | `$XDG_DATA_HOME/nexira` (default `~/.local/share/nexira`) |

Layout inside it:

```
instances/      pack instances -- the unit of installation
clients/        legacy SmartyCraft per-server layout
libraries/      shared Maven-layout libraries, deduped across packs
assets/         shared vanilla assets (indexes plus content-addressed objects)
db/             Xodus: the pack registry and the content-scan cache
cache/          TTL cache namespaces for pack and Modrinth metadata
loader-cache/   headless loader-installer output
snapshots/      pre-apply snapshots for update rollback
presets/        interface presets
app/            the launcher's own sets an update made, the pointer to the one that runs, the update's state
logs/  crash-reports/  skin-cache/  video-cache/  tools/
```

`libraries/` and `assets/` sit outside any instance on purpose: two packs on the same Minecraft version share one copy instead of each downloading its own. Historical data directories from earlier releases are walked once by the migration screen and copied, never deleted.

## Runtime provisioning

A pack declares a Minecraft version and a loader; the provisioner turns that into a launchable classpath.

The vanilla base comes from Mojang's own CDN into the shared roots. A loader contributes an overlay: extra libraries plus launch metadata (main class, JVM and game argument additions). The two are merged with the loader winning on a collision, keyed on `group:artifact:classifier` -- the classifier matters, because a modern version json lists a library's base jar and its natives jar under the same coordinate.

Loaders differ in kind, and the profile says which:

- Additive loaders (Forge, NeoForge, Fabric, Quilt) merge onto the vanilla set.
- A loader that swaps LWJGL names the vanilla group to drop and supplies its own natives, so LWJGL3 replaces LWJGL2 while unrelated vanilla natives survive.
- A self-contained loader replaces the vanilla library set wholesale, because cross-coordinate twins (two spellings of the same library) cannot be deduplicated by a group-and-artifact merge.
- Modern installers emit files that must exist on disk but stay off the classpath, because the loader's own locator finds them by path.

The Java major is resolved by precedence: a loader override wins over Mojang's declaration, which wins over the launcher's heuristic. The same Minecraft version on a different loader can need a different JDK.

With every artifact already present, a relaunch needs no network at all: the version json and the asset index are reused from disk.

## Update apply

An update is a transaction. Before the first byte is written, the pack-managed files are snapshotted (hardlinked, so it is cheap) and a journal entry records the in-flight apply. The plan is then applied, the new baseline committed, and the journal closed. A failure restores the snapshot; a hard crash is rolled back from the journal on the next start.

Every file lands atomically: written to a temporary sibling, then moved with an atomic move, with documented fallbacks for filesystems that refuse it.

Structural mutations of an instance serialise on a per-directory lock, so a sync, a content relabel and an update apply can never interleave.

## Pages

A module brings a screen as a `ScreenContribution`: an id, a label in its words, the widget that draws it, and since `pages-api` 1.2 how it is shown, its `presentation`. A screen is a page of the history either way, opened by `PagesKeys.Show` and left by going back. `Page` shows it in place of the page before it. `Overlay` shows it over that page, which stays drawn and as it was under it, for a page a person opens, finishes with and closes, such as the settings and a pack's builds.

So a composition has two pages to ask for. `PagesKeys.Shown` is the one shown last, an overlay included. `PagesKeys.Standing`, since `pages-api` 1.3, is the one the composition stands on: the page shown, or the page left under an overlay, null where the first page shown is an overlay with nothing under it. The frame around the pages is arranged by `Standing`: `shown_on` and `hidden_on` of a widget are read against it, so a rail hidden on the home stays hidden as the settings open over the home. Whatever acts on the page a person looks at reads `Shown`. A module that answers `Shown` in place of `pages` answers `Standing` with it, and where nothing does the frame reads `Shown`.

Since `pages-api` 1.3 a page says what it is called with `PageKeys.SetName`, the name of the pack it is about for example. The name is kept on the page's history entry and read as `HistoryEntry.name`, so it is still there once the page is left. A page that says nothing is called what its screen is, by `ScreenView.title`. `ScreenId.section` makes the `Show` that opens a screen the way an entry of a rail does.

The pages host draws an overlay screen in `NxOverlay` of the kit (`nexira.nx.ui` 1.4), sized by the window: the whole window below 600 dp, with its title and a close button and nothing of the page in sight, and over a scrim on a wider window, 90 % of it below 1200 dp, 75 % below 1800 dp and 60 % above, the steps being named in one place in the kit. Its close button, Escape, back and a press beside it go back where something keeps a history, so the history stays as the person moved through it. `Show.over` cuts the history back for an overlay screen as for any other, so whoever opens one leaves it out: a rail entry cuts back to home for a page and not for an overlay, and closing comes back to the page drawn under it. Taking the whole window, the overlay's plane runs under the system bars and the camera cutout and its content keeps clear of the bars and the keyboard, as the shell does.

## Widget kernel

The shell is itself a widget surface. `AppLayout` draws the composition of the interface document, and the title bar, the rails and the content between them are widgets of it, brought by `title-bar` and `rails`. The host draws none of them.

Five parts, five roles:

- `module-api` holds what a module is at run time: the contract, the contributions it carries, its words, its settings, the files it keeps and what the host offers every module alike. It says nothing about what a module is for, so a widget is not named anywhere in it, and it stands on the module system's own vocabulary (`module-model`) and the services a level carries (`services`).
- `widget-model` holds the interface document (`Document`, its compositions and their configs, `SlotContent`, `WidgetInstance`, recursive through `children`), the edits made to it, and the identity types. It carries no Compose dependency, so a headless consumer can read an interface.
- `widget-api` holds the runtime: the slot renderer, the widget registry, and the service, data and command registries. A container that gives room only to a slot with something in it asks `slotHolds(parent, slot)`, which answers what the slot renderer would draw there, rather than reading the document itself. It is a reader of the module contract like anything else: the widgets a module brings are a kind of contribution it declares and takes, not a member of the module.
- `widget-processor` generates the registry from `@Widget` annotations, and the service entry that carries it.
- `widget-loader` finds widget modules in the widgets folder at startup and hands their registries to the runtime. It loads each after what it requires, over one graph of the jars and what the launcher offers (`ModuleGraph` in `module-model`), and leaves one whose requirements are not met waiting with the reason. The modules compiled in declare the same (`requires` and `uses`), and a test holds them to what their classes name.

Extension happens through composition locals whose defaults draw nothing: the decorator that wraps every widget, the empty-slot placeholder, the unknown-widget placeholder, the slot chrome modifier, and the reporter that says where a slot sits. Whoever arranges a composition publishes one `Arrangement` on its level and every slot reads its hooks from there, so they go when the arranging stops. A hook that `Arrangement` leaves unset keeps whatever stands above the composition's root, which is how a dev build's diagnostics overlay decorates widgets while nobody arranges and how the editor's chrome replaces it inside the subtree it arranges. Production pays nothing for an editor nobody opens.

Every module has the same rights, compiled in or a jar. What a module sees of another's services follows what it declared it depends on, and a widget sees none. The host offers some of its own to every module, and some only under an API a module has to name: the engine's and the sign-in machinery's, the interface document with its widgets' state (`kernel.document`), and the module list (`kernel.modules`). The editor is a module on those APIs, `nexira.editor`, which the build carries as any other.

A slot owns its own arrangement: column, row, grid, free canvas, or an addressed cube grid. A widget's content is wrapped in per-instance movable content, so toggling edit mode moves the subtree rather than disposing it, and the widget keeps its loaded state.

A widget whose kind is absent from the registry keeps its stored props and children, so it comes back as it was with its module. It renders as nothing in production, and in the editor as a placeholder in the same chrome as any widget, so it can be moved and removed. Nothing removes one on its own.

## Themes

A theme says what the interface may be drawn with, and nothing about where. It is a ladder of steps (the page first, then the planes outward from it), the inks text is set in (a main one and a quiet one, each readable on every step), and the theme's colours in order of emphasis. Which step a card sits on is decided by the surface axis and which colour a status takes by the nx colour provider, not by the theme, so a theme cannot paint one place without the rest.

A theme has a dark scheme, and a light one when its author drew one. A light scheme is never derived: a theme without one stays in its own mode, and the day and night switch says so. Five ship: `Celestia`, `Lotus` and `Signal` with both modes, `Abyssal` and `Blood Rain` dark only. The wallpaper can make one more from its colours, widget modules can bring their own, and the user's own are kept in the theme file. A theme a module brought is never saved, so it leaves with the module, and a choice of it draws the default theme until the module is back.

Drawing and choosing a theme are two modules. `nx-ui` draws from what the colour axis answers and knows no theme. The themes module holds the library and the choice: which theme is in use, whether it is dark, and whether the user, the system's scheme or the wallpaper's brightness decides that. The choice is its settings domain, mirrored into the old settings file for a build from before the move. The module makes its manager itself, as an app service, from what the host hands every module alike: its files under the data directory, its theme file among them, and the themes the modules brought in contribute. The host feeds it the system's scheme and the wallpaper through the inputs the module keeps for the host, and names nothing else of it.

The shell draws its windows the same way a widget reads a key: it reads one key of the look manager, `look.provide`, and wraps all it draws in it, in every window, and the words are what `I18nKeys.Words` answers at the app level. The theme and the scheme are the colour axis's answers inside that look, which the themes module gives as the look's nx colour provider, and each component of `nx-ui` asks the axes where it is drawn, with no bridge to Material. Where the build carries no look manager, every axis draws its base answers, colourless and dark, and where it carries no language module, every word is drawn as its key. The language module makes its engine as an app service the same way, from the data directory and the words every owner ships.

The boot window is drawn before any key is up. Every module compiled into the launcher can answer the app sources it declares for it through `CompiledModule.boot`, worked out from the same files its keys open on, so the window opens in the theme, the scheme and the language the shell will draw, and nothing in the host names the module that answered. A build without the themes or the language module has both drawn with the same fallbacks.

The look beyond the theme is split into axes, each a module of its own under `look/`, colour, motion, shape and so on, and a module may add one. The look manager, `look/manager`, knows no axis. It takes the axes, the providers that answer them and the packs that name a provider per axis as contributions through `TakenContributions`, from every module compiled in and from every jar switched on. It picks one provider per axis from the user's choice, its settings domain `look`: the user's own family for the axis, then the chosen pack's, then the default pack's, then the axis's base answers. Only those providers are opened, by a worker of the manager's own and never on the drawing thread, a provider the choice switches away from is closed, and one that fails in any way, a cancellation of its own included, costs only itself. An axis's answers are provided under the axis's own composition local, which the axis cannot choose, so no module reaches the locals the host provides. Settings of a provider are its own, and the manager knows none of them. A subtree can ask for the look the person would have by choosing another. The manager answers the same look before the boot, so the boot window opens in it. `nx-ui` reads the axes and still holds what the nx providers answer, except the icons, which are a provider of their own.

The form is one. Radii, borders and motion are not a choice, and there is no second style to switch to. Beside the theme sit a few switches of the user's: whether surfaces blur and whether motion is reduced. How the navigation rail marks its selection is the rail's own, in its props.

## Catalogue and sources

What the launcher is doing is told by whoever does it. A module with long work of its own contributes an `ActivitySource`, which names an app key the module answers with the list of that work as it stands: the packs module tells of installs, updates, repairs and launches. The `activity` module reads every such list into one, redacts machine text, limits how often progress is published, and decides how long an end stays. What can be done to the work is data, the id of a command and its argument, so a source holds no lambda of its own in the list. A selection is the view's: the view on screen publishes it at `ActivityKeys.Selection` of its window and answers `ActivityKeys.ActOnSelection`.

The catalogue is an engine over sources and names none. A source is a module's contribution of the catalogue API: `PackSourceContribution` for a source of packs (what it lists, a pack's page and its builds) and `ProjectSearchContribution` for a source that searches mods, resource packs, shaders and modpacks by the catalogue's filters. The Hivens mirror and Modrinth are two such modules, `source-mirror` and `source-modrinth`, and a jar can bring a third. The host hands the catalogue module what the modules brought in through the widget kernel's `TakenContributions`, the same way for a module compiled in and for a jar, and there is no registry a source is put into. The catalogue opens each source once, with its own module's services, and the packs module installs a catalogue pack through that same listing, which the catalogue offers as the `PackSources` service. A source is refused when its id is one the core keeps (`Local`, `Smartycraft`, `Unknown`), one a source compiled into the launcher declares from another module, or one an earlier module already brought, and a source whose code throws or cannot link is left out while the others go on.

A pack's source is an open id, `PackOrigin`, kept in every pack record exactly as it was written: `Mirror`, `Modrinth`, `Local` and `Smartycraft` as before, and whatever id a source module declares. A pack whose source module is not brought in keeps its id, still lists, opens and plays, and says its source is not loaded. `Local` and `Smartycraft` are the core's own meanings. A source declares the filters it splits its own list by, such as the mirror's own packs and its community's, and Browse shows them as switches in the source's own words.

What a source does to the packs it installs is its own too. A module brings it on what its pack source opens, as the packs API's `SourcePackWork`: an installer, an updater, a reattacher, a repairer, what its builds contain and the cover of a pack, each optional. `SourceWorks` of the packs module finds it by a pack's source id through the listing the catalogue opened, asked for as the `PackSources` service at every question, so a build without the catalogue has every source missing. The install, the one `PackUpdater`, the reattach and the cover of an installed pack go through it and name no source. `PackUpdater` is a service of the packs module, which a page that lists a pack's builds reads, and `PackWorks` is another, which finds the work of a source for the launch and for a pack's page. Two members are about the builds themselves: whether `mods/` is held to them (`keepsModsToTheBuild`), and whether every one names its Java (`namesJava`). The second settles a record from before `CachedManifestSnapshot.javaDeclared` through `PackInstance.runsOnBy`, which the launch and the page of a pack both read. What a source can do is what its work holds, never a declaration, and the catalogue lists each source with the abilities its work holds. The work is taken from whichever module brought it, a jar's among them. Anything asked of a source that it cannot do is refused and says so, in the player's language. The machinery stays the engine's and generic: the apply guard, the snapshots and the journal, the manifest sync and its reconciling, the `.mrpack` installer and the archive updater, which Modrinth drives through a feed of its builds and any other source that publishes archives drives through its own. A pack whose source module is not loaded launches, opens, detaches, is renamed and deleted as before, its snapshots still roll back, since that needs nothing from the source, and an update, a reattach or an install says the source is missing instead of reaching another one.

What a build contains is asked of its source as `BuildContents`: each file with its path, its digest, whether the build works without it, what it requires and what it cannot run beside. Of the files a build works without only a mod is ever switched off (`BuildEntry.switchable`), whatever its source marks: resource and shader packs are selected in the game. What is on, what a switch moves with it, what is wrong with a choice and what one build changed since another are functions over that in the packs API, so the content tab, the settings, the builds page and the launch read one answer and none of them asks which source it is. Whether `mods/` is held to the build is the source's word too, and so is which of its builds is the latest (`PackBuild.servedAsLatest`, read through `latest()`), which need not be the newest it lists. How a file that is off lies on the disk is `Switched` in `pack-content`.

Who a pack needs is on its record as `SignInNeed`: a provider by its id, and a server where the pack joins one of that provider's. A pack that names nobody needs a licence. The launch asks the accounts once, by `GameSessions.open`, and waits. The accounts module signs the provider's own account in, asks the person for a code where the provider wants one, asks again for one that was wrong or came too late, and keeps what it learned. Who is signed in and was not kept is played as before the stored account of the same provider. A provider that renews a session without asking is asked to once the token would not last a game, one renewal at a time with the one of the start, and the new refresh token is kept before the rest of it can fail. The answer is a session, or why there is none: nobody is signed in, the build has no such provider, the provider refused or was not reached, or the person gave up. What a game is given of a session is the launch's to decide, what it is told the account is (`--userType`) is named by the provider as `AuthProvider.gameUserType`, and the launch starts a pack with no token where the provider gave none.

What is still the engine's: the mirror's manifest updater and installer classes live in `client-launcher`, and the mirror module assembles its work from them. The content tab's updates and what a pack takes from the player, the project and build pages, the install that asks where, the mirror lookup on project pages, the parsing of Modrinth links and the brand colours still name the mirror or Modrinth. They move into the source modules next.

## Testing and what runs

Roughly 3800 test methods. The engine and the widget model are covered densely. The UI is covered thinly, and its visual output has only a few assertions: most render tests assert that a non-empty image was produced, not what is in it.

Continuous integration on a pull request runs every part that has tests, across Linux, macOS and Windows, plus the build logic in `buildSrc` as a build of its own. **No workflow holds a list of them.** `moduleTests` is registered by the root build over every subproject, so a part that lands needs no line in any workflow. The list used to be written out by hand in two copies, one for pull requests and one for releases, and the copies drifted in both directions: a suite added to one and forgotten in the other was unguarded on the very run that gates a tag.

It goes in three stages: everything is built (`moduleTestClasses`), then the logic is tested (`-Pnexira.tests=logic`), then what draws through Skia or starts a windowing system (`-Pnexira.tests=integration`). A test of the last kind carries `@Tag("integration")`. One that forgets it fails in the logic stage, which is given no Skia. Without the property a module's test task runs both, as it does on your machine.

`checks.yml` runs the scanners on every pull request. They fail on a string shown to a person that is not in a module's localization or a key the module does not carry, on a version in the docs that is not the API's, on a packaging path or a path in a workflow that does not exist, and on a third-party file no notice names. The Android API check reads compiled classes and is run by hand.

None of the scanners keeps a module list, because a list is how `nx-ui` went unscanned when it was split out: each takes every project the build includes that carries sources, read out of `settings.gradle.kts` by `scripts/_modules.py`, and the string scanner also asks each build file whether Compose is applied. A new part is covered the day it lands. The look modules run through one aggregate, `:look:allTests`, which their parent project registers over all of them.

## Packaging

Distribution is assembled by custom Gradle plugins in `buildSrc` rather than by the Compose plugin's defaults: a jlink runtime trimmed to a measured module set, a jpackage image, a macOS disk image, and an AppImage profile assembled by script with desktop-entry and AppStream metadata injected.

A verification task fails the build if the trimmed module set omits a module the runtime actually reads, since the failure it prevents is silent rather than loud.

The launcher updates itself by sets rather than by replacing what was installed. Each desktop release job lays the launcher out as a set (`:apps:legacy-app:releaseSet`: the same runtime, every jar apart, the classpath in a fixed order, the launch options), and `scripts/make-release-set.py` cuts it into three layers, the runtime, the libraries and the launcher's own code, packing a layer with gzip where that saves enough, which is the runtime. It writes the release index, every file of every layer with its size and SHA-256, and the publish job signs the index with the release key. The update takes a layer whose digest did not change from the running set. Of one that did, it fetches only the files that set lacks: the archive of a layer is the contents of its files one after another in the order of their paths, so the index alone says where each one is, and a range request brings it. The runtime is packed and comes whole, and so does any layer from a host that serves no ranges. The update makes the new set beside the running one in the data directory, checks every file, and switches a pointer. The installed launcher is the wrapper: it starts the newest set whose index still checks against a key it trusts, and goes back to the set before it where the new one does not come up. It keeps in that set why it gave it up, and knows nothing of who reads it. The update reads it (`SetStore.givenUp`), publishes `UpdatePhase.RolledBack`, posts one notice with the reason and takes that version no more until there is another. `UpdateKeys.Origin` names which launcher runs, the installed one or a set.

jlink takes the runtime's native files from the JDK's jmods, where they are unsigned, while the JDK vendor signs only the finished JDK. On Windows each of the runtime's binaries is therefore replaced by the vendor's signed copy from the same JDK, after checking that the two are the same image apart from the signature. Windows' Smart App Control blocks an unsigned binary it has no reputation for, whoever loads it.

### What an assembly ships from others

The page of licenses names what the launcher ships under other licenses, and only that. The build of each assembly writes it (an assembly of `nexira.assembly` carries it as a jar of its own among its modules) to `META-INF/nexira/third-party.json` among its resources, with `ThirdPartyTask` in `buildSrc`, read off its own runtime class path:

- the libraries, one row a project however many of its artifacts ship, each matched by the longest start of its `group:artifact` to an entry of `gradle/third-party.json`, which names it, its license as an SPDX expression and its address. A library no entry matches fails the build, so a dependency is named before it ships. Where a license asks for its holders' notice, the project's own `LICENSE` file is kept verbatim in `gradle/third-party/`, named by the entry's `notice`, and carried beside the resource.
- what a module carries in its own files, a font, an icon set, a native library, which the module names in a `third-party.json` beside its build file: a kind (`font`, `icons`, `native`), a name, a license, an address, the class path resource of its license's own text where it has one, and the files it covers. `scripts/check-third-party.py` fails where a module carries such a file and does not name it.

What reads it is `app-notices`, the answer to `app-notices-api`, which also keeps the standard license texts and the application's own license, and every part that shows licenses reads that contract, the about page among them. A module the assembly does not compile in brings neither its libraries nor its files, so the list differs by assembly: the desktop launcher's and the phone's are not the same. A module dropped into the modules folder after the build is not named, since it has no way to say what it carries yet.

The launcher's own source is not carried in any build. It is offered where the launcher is published, by the release's tag, and the page links to the tag, or to the commit a build between releases was made from.

## The SmartyCraft provider and the service behind it

That server's site, its sign-in and its game servers all answer on one address, and that address is unreachable for part of the audience. So the launcher no longer speaks that server's protocol at all. It asks a service of ours, under our own domain, which does it on a player's behalf and answers a surface of its own: signing in, the second factor, a page of the news archive, a player's standing, and putting a skin or a cape on an account. Its source is [`Kitty-Hivens/smartycraft-api-bridge`](https://github.com/Kitty-Hivens/smartycraft-api-bridge).

What that deleted from the launcher, rather than moved: the MD5 of its own jar and the cache that refreshed it, the signature over a ten-second time bucket, the AES session and the digest chain to the game's token, the status enum and the wire models, and both of the markup parsers. **It also deleted a sign-in form that carried the person's operating system, their Java version and the path their Java sits at**, which on a Linux install carries their own account name in it. None of that leaves a player's machine now.

What is said plainly rather than implied: signing in means the service receives the login and the password. The password is hashed the way that server demands, sent on in the same request, and dropped. It is not written anywhere, not logged, not cached and not kept past the call, and there is no table of who is signed in, so a restart of the service costs nobody a sign-in and there is no list anywhere to read. What the game asks at every join, the client files and the official jar pass through as forwarded bytes and are not parsed by anything of ours.

The service's own address is configuration, read from the same `server-config.json` the rest of the server configuration lives in, so a staging one is named rather than compiled in. Every release of it is built by CI from a tagged commit and carries a signed provenance statement tying the binary to that commit, the machine serves what it is running at `/.well-known/bridge`, and the install script refuses a binary whose hash does not match the one published beside it.

What is left of the site's own address in the launcher is the links a person opens in their own browser.

There is more on this, including what the service can and cannot be checked on, in [Signing in, and the service behind it](/Nexira/dev/bridge/).
