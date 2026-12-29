# What's New

What each Nexira release means for the person using it: what changed on
screen, what stopped going wrong, what the launcher now refuses to do.
Written for players, in the terms a player would use.

The engineering log is a separate document. [CHANGELOG.md](./CHANGELOG.md)
names classes, files and mechanisms and is where a contributor looks. Nothing
here should require reading it. Same versions and dates in both, so an entry
can be matched across.

`CHANGELOG_RU.md`, `CHANGELOG_DE.md` and `CHANGELOG_JA.md` are this file in
other languages, one per interface language and named by that language's own
tag. The launcher reads whichever matches and shows it in the update dialog,
so a section here is the release note a player actually sees.
One physical line per paragraph, no manual wrapping: these notes are rendered
verbatim and a hand-wrapped line becomes a staircase of breaks.

## [2.6.0] - 2026-12-29

**If "Install and restart" opens the old version again, close the launcher and start it the usual way.** 2.6.0 is installed by then, and the button itself is mended from this version on.

A big release. The home and the page of a pack are made anew, the library moved to the home, accounts open in a card beside the left panel, the video player is new, you can sign in with Microsoft and play with your own licence, a press on a server starts the game right on it, and SmartyCraft servers can now be joined from Minecraft 1.21.11 and later too, 26.3 included. Some of what you are used to is in another place now, so that comes first.

### What moved where

- The library is no longer a page of its own. Every pack is at the bottom of the home, under "All packs", with a search, filters and an order. The first tile creates a pack, imports one from a file or opens the catalogue.
- Your player's face stands in the left panel in place of "Profile". A press opens a card with signing in, signing out, your other accounts and the SmartyCraft balance.
- "Show as" is gone. Press an account in the card to make it the main one. A star marks the one that packs of that service start as.
- A skin is uploaded in the Wardrobe.
- Settings are at the bottom of the left panel now, next to the console.
- The home and the page of a pack have no right panel any more. Its news are on the home, and the panel is still there on the other pages.
- The old look of a pack's page is still available. Turn it on in the settings: Appearance, Pack page style, Card.
- Resource packs and shaders are now switched on only in the game itself, the launcher has no switch for them. A pack you had switched off in the launcher gets its normal name back, but does not come on in the game. Mods keep their switch.

### If you rearranged the interface

- Your layout is kept as it is, so it has neither the new home nor the accounts card, and the library page is gone from it. To get the list of packs back, open the editor (Ctrl+E) and put the "All packs" widget on the home. The other way is to go back to the standard interface, which deletes your own layout. The same goes for presets saved earlier.
- Before your first change in the editor, the interface as it was is saved as the preset "Before the last changes".
- 2.5.2 does not read a layout saved in this version and shows the standard one instead.
- The selection style of the left panel, if you chose it in 2.5.0 or earlier and have not changed it since, is a capsule again.
- Modules from a jar have to be rebuilt for this version, old ones do not load. Settings of effects that came with such a module have to be set again.

### The home

- Recent packs are at the top. The one you pick is shown large, with its launch button, page, folder, time played and versions under it. The shelf can be dragged with the mouse.
- Below are the worlds and servers of that pack, waiting updates, news and all your packs.
- The news hold new versions of your packs, Minecraft releases and news, and SmartyCraft's news, in one row by date.

### The page of a pack

- The banner takes the whole width, with a large launch button and the facts of the pack under it. The header folds as you scroll, and the list gets almost the whole window.
- On the Worlds tab a server shows how many people are playing, its latency, and who is on it if the server says so.
- A world with a damaged file is read from the copy the game keeps. If that cannot be read either, the world stays in the list with a note, where it used to vanish without a word.
- The logs have a sheet of their own, each level shows its number of lines, and a button takes you back to the latest ones.
- The settings of a Modrinth pack also show the installed version, its channel and the latest version.
- A pack with no picture has the same colours in the catalogue, on the home and on its own page. They used to change once it was installed.
- "Find projects" on the Content tab opens the catalogue on what you were looking at: mods, resource packs or shaders.

### Signing in and starting

- You can sign in with Microsoft. Packs from Modrinth and your own start with your Minecraft licence. You type a code on Microsoft's page, so your password never reaches the launcher. To Microsoft it looks like the launcher of Minecraft itself signing in.
- A press on a server or a world of a pack, on its page or on the home, starts the game right there. For a world this needs Minecraft 1.20 or later.
- A pack can always go to one server: choose it in the pack's settings, on the Launch tab. Offline the game opens in its menu.
- SmartyCraft servers can be joined from Minecraft 1.21.11 and later, 26.3 included. The game used to send the join to Mojang, and the server refused it.
- SmartyCraft skins that the game loads by itself are visible again.
- A pack for a SmartyCraft server that has no mods starts signed in. It used to count as unchecked every time.
- The two-factor code is asked for once, and the launch waits for it. If a code came too late, you can enter a new one. A launch that is waiting at the sign-in can be cancelled with the pack's own button.
- An account with two-factor sign-in starts a pack offline when there is no network. The launch button used to do nothing.
- The launcher goes on with a SmartyCraft session while it is valid and does not sign in anew at every start. The two-factor code is no longer needed each time, and a launcher opened next to a running game does not end the session of that game.
- A pack that needs a licence starts with a fresh Microsoft session. After a day without a new sign-in, the game's services used to refuse it.
- With no network such a pack starts under your own UUID, so the statistics and advancements in your worlds stay yours.
- With no network the launcher stays signed in as the saved SmartyCraft account. It used to sign out and ask for a sign-in to play, which needs the network too.
- If your main account is refused at the start, after a changed password for example, the launcher goes on with your next saved account. It used to sign out altogether, and every pack asked for a sign-in.
- Signing in without "Remember password" works next to a saved account. The form used to close and leave the launcher on the old account.
- The reason for a refused sign-in is given in the language of the interface: a wrong password, an account that is not activated, no connection and others. If a session could not be renewed, the notice says that the game starts offline.
- An account signed in without "Remember password" keeps working while its session is valid.
- With nobody signed in, the launch button names the service this pack is played with and opens its form right away. It used to ask for a sign-in and no more, and you could sign in to the wrong one.
- You can play offline only as an account you have signed in to before, with the service the pack needs. In offline mode any account used to do.
- If a sign-in has run out, its notice has a "Play offline" button. If the launcher does not have the sign-in a pack needs, the pack does not start and the reason is given.
- If passwords can only be kept in a file of the launcher, the sign-in form says so before you sign in.

### Video

- Videos from pages such as YouTube come in full quality, 1080p by default, and you can choose the quality. From YouTube you used to get 360p only. This needs ffmpeg installed on your computer, without it you still get 360p.
- The player is new: title and author, a frame above the timeline, speed, repeat, and a way from one gallery video to the next. Full screen now uses the window itself.
- A video in a pack's gallery plays in its own place and not over the window.
- Videos take less of the processor where the graphics card decodes them, and one the card cannot handle goes on without it. Some files used to close the launcher on Intel graphics.
- An experiment, off by default: the graphics card can draw a video from its original data. A 4K video at 60 frames a second plays smoothly that way and takes less memory. Turn it on in the settings under Video, or behind the three dots of the player. On some graphics cards the place of the video stays empty, turn it off then.

### Sound and music

- The interface has sounds. They are off by default. Turn them on in the settings: Appearance, Interface sounds. Their volume is there too. They are silent while a game runs.
- A track in Ogg, be it Opus, Vorbis or FLAC, is shown by its title and artist. It used to be shown by the name of its file.
- A video among your music has a cover: a frame of it, where the file carries none.
- Music pauses when your headphones are disconnected.
- Next, after a file that could not be opened, plays at once and does not wait for a press.
- The repeat mode is kept after a restart.
- When the sound of the system is slow to answer, the window no longer freezes as you press play.
- On Linux a track, a video or a wallpaper starts at the volume of its own slider. It could start at the volume of whatever played before, or at full.
- On Windows music, videos and wallpapers each have a volume of their own. A slider used to change the volume of everything the launcher played.
- A video wallpaper that the launcher made smaller for your screen has its sound. The smaller copy used to be mute.
- The music player opens video files too and plays their sound.
- A video wallpaper linked to the player has a cover: the one in the file, or a frame of the video. The path of the file is no longer visible to other programs.

### Launcher updates

- From the next update on, only the files that changed are downloaded. Going from 2.5.1 to 2.5.2 took 34 MB for 1.2 MB of changes. The Java runtime still comes whole when it changes.
- The restart button after an update opens the new version. On some AppImages it opened the one you once downloaded, again and again, and only starting the launcher anew helped.
- A version that did not start is reported once, with the reason, and has a "Try again" button. It used to be shown as ready at every start.
- Updates start on Windows. Since 2.5.0 a new version could fail to start there or take too long on a slow computer, and the launcher went back to the old one.
- If a new version has no build for your computer, the About page says so. It used to say you were up to date.

### Files and settings of packs

- An update of a pack no longer deletes your `options.txt` with your keys and video settings, and a repair leaves it alone. Your choice of resource packs stays too, until a new version of the pack selects others. If a version of a Modrinth pack changes `options.txt` itself, the other lines come from it.
- Updating and repairing a pack leave your worlds and your list of servers alone. An update from Modrinth could replace `servers.dat` and delete a world the pack no longer shipped.
- A repair keeps your version of a changed file beside the pack's, ending in `.old`, and pressing Play no longer resets configs.
- If a new version of a mirror pack brings a file you already had, yours stays and the pack's is put beside it, ending in `.new`. Yours used to be overwritten.
- A file whose name a new version of a pack changed only between capital and small letters no longer disappears after an update on Windows and macOS.
- A mod from CurseForge whose download was cut off is finished. Because of it a pack could neither be installed nor updated.
- A large pack exported after a lot of play is imported whole. An archive with more than 50,000 files used to be refused at the very end. A damaged file is named as damaged, and an imported pack has a cover if the archive carries one.
- Forge 1.12.2 packs in which a mod unpacks a library of its own, RPG for example, are no longer closed as modified.
- NeoForge packs on Minecraft 1.20.5 and later no longer list dependencies that a mod needs only on Forge.
- A restore point asks for confirmation and says what will be lost. The pack used to be rolled back at once.
- Going back to a restore point leaves worlds as they are and creates a restore point of its own, so it can be undone. A world that came with the pack used to go back to the day of the update.
- A restore point keeps settings and configs as they were. The game used to change the restore point itself.
- Resource packs and shaders can be installed from the catalogue while the game is running.
- A mod for the pack you are playing is marked "After the game" before you press it. It can be installed once the game is closed.
- A pack published for several loaders under one version is updated to the build for your loader. The one published last used to be offered, even for another loader.
- An update of a Modrinth pack no longer goes from a release to an alpha or a beta. The newest version used to be offered, whatever it was.
- The versions page lets you switch to the same version of a pack for another loader. Before that it lists the mods you added yourself: they stay, and may not work there.
- A pack from Modrinth is called what its project is called. The name used to come from the archive, so a pack could stand in the library as 26.3-NeoForge.
- A new pack for a project from the catalogue can use any loader the launcher has, Legacy Fabric included.
- Settings, notes and the list of modules that cannot be read are kept beside the new ones under another name and are not lost.
- The data folder cannot be moved while a game is running.
- The first update of a pack after you move from an older launcher keeps your choice of resource packs.
- A game that kept running after the launcher was closed is found when the launcher starts again: you can stop it, and its time is counted. A second one could be started into the same folder before.
- Time played under an hour is shown too.
- Before mods are updated you see the whole list: which files, and from which version to which.
- Resource packs and shaders from the catalogue are listed by the name of the project and not of the file.
- Resource packs and shaders that come with a pack have the name its author gave them, with a description and an icon where there is one.
- Holding a row of the Content tab selects that very row. A press on its upper half used to select the one above.
- The folder of a new pack keeps the letters of its name, whatever the alphabet.

### Java and old versions of the game

- Minecraft 1.7 to 1.18.1 starts with protection against Log4Shell (CVE-2021-44228), the flaw that let a chat message run somebody else's code.
- Minecraft 1.17 and 1.17.1 start.
- Minecraft 1.13 to 1.18.2 starts on computers with an ARM processor: Macs, Linux and Windows. It used to be refused there.
- A pack with ZGC on Java 17 starts. Arguments that the chosen Java does not have are left out, and the console says which.
- A pack from the mirror runs on the Java its author named, and lwjgl3ify on the one its version is made for.
- If the author of a pack named a Java this version of the game does not run on, one that fits is taken.
- The automatic memory of a pack no longer drops after a short first session.
- Automatic memory starts at 6 GB at most and grows to 8, and the settings of a pack show the number its next start will use.
- JVM arguments can be typed by hand. What you type wins over a preset and stays when you change it.
- Minecraft older than 1.6 starts, back to the betas, with its sounds. It used to end at once.
- Minecraft 1.6 to 1.7.2 has its sounds and languages.
- Forge can be installed for Minecraft 1.6.1 to 1.12.2. Only its last builds for 1.12.2 could be before. LiteLoader, Cleanroom and lwjgl3ify are offered only for the versions they run.
- A pack with no JVM arguments of its own starts with the ones Mojang recommends for its version, from Minecraft 26.1 on. The memory stays as the launcher sets it.

### The window

- If the graphics card refuses the window, the launcher draws it with the processor. It used to close with no window at all.
- The size of the interface can be changed in the settings, under Appearance, from 80 to 150 percent.
- On Windows with the screen scaled, to 150 percent for example, the window no longer opens smaller at every start.
- Pages open faster, and with an HD skin the window no longer freezes when the wardrobe or the profile opens.
- Going from the home to the catalogue no longer stalls. The launcher used to lay out the page you were leaving once more at that moment.
- The list on the Content tab comes to rest on a whole row after a scroll.
- Recovery mode shows its screen again. For anyone who had not changed the layout, the window stayed empty.
- A press beside the settings closes them, a press beside the right panel where it slides over the page closes the panel, and a press on the title bar closes an open menu.
- There are no window buttons in full screen.
- Closing the settings leaves you on the page you opened them from.
- A picture in a description stands where its author put it, in the middle or on the right.
- The menu of a text field is in the language of the interface, and items that are not available cannot be pressed.
- The console adds no times of its own to the lines, since the game prints them. To have them back, turn them on in the settings: Console, Timestamps.
- Buttons on notifications and news in the right panel can be pressed even if the mouse moves a little.
- An install, an import or an update started after one that failed is shown at once. It used to hide behind the failure as a "+1".
- The last row of a long list can be scrolled clear of the pill that shows an install. The pill used to cover it.
- In a question about something that cannot be undone, the action is now a button of its own and the way out plain text. Only their colour used to tell them apart.
- On NixOS the tray, notifications, media controls of the desktop, sound output and the system password store work.
- On Windows you get a notification when the launcher crashes.
- The feather of the launcher stands in the title bar, in the colour of the theme, and in the tray, where it is seen on a dark bar and on a light one.
- A wallpaper that cannot be read no longer keeps the launcher from opening. An upright photo or video from a phone set as the wallpaper does not lie on its side.
- If a wallpaper is not shown, the reason stands under the name of the file.

### On a phone

- Minecraft 26.3 runs on a phone too. A gamepad does not work in it yet, and links in the game do not open.
- The first start is in the language of the phone and not in English.
- The stop button works while the game is still starting.
- The back gesture opens the menu of the game, as Esc does. On Android 16 it closed the game.
- Videos from YouTube and other video sites do not play on a phone yet, and music stops a while after the launcher leaves the screen. Both are to come.
- Copying works. The buttons that open folders are gone, they did nothing on a phone.
- The log of a pack takes almost the whole screen, and its buttons wrap onto a second line.
- A video wallpaper can have its volume set and be linked to the player.
- The sounds of the interface and of notifications are heard on a phone too. They are silent when the phone is.

### What the launcher contacts now

- For the Minecraft news the launcher reads two public files from `launchercontent.mojang.com`. It did not contact that site before. The request says nothing about you, but like any site it sees your IP address. If you do not want this, remove the news widget from the home in the editor. A phone has no editor, so it cannot be removed there yet.
- For the news of your packs, their sources, the mirror or Modrinth, are asked about the versions of your ten latest packs.
- Servers on the Worlds tab are asked directly, as in the game's own server list, without an account, and only while their tiles are on screen. The server sees your IP address.
- When a mirror pack is installed or updated, the request carries one extra word, `install` or `update`, so that the mirror can count downloads. It says nothing about you or the launcher, and there is no separate request.
- Signing in with Microsoft goes through `login.live.com`, Xbox Live and Minecraft's services. A kept sign-in is renewed at start and before a game.
- Parts of an answer from the sign-in service, which could hold a piece of a token, no longer get into the log. The name of your home folder is removed from the crash report.
- At its start and before a game the launcher asks the SmartyCraft bridge whether the session is still valid. It contacted the bridge before as well, but signed in anew every time.

### Gone

- The question about an untrusted certificate and the Network section of the settings. They were needed only for SmartyCraft's site, and the launcher does not contact it any more.
- The switch for the visual builder of JVM arguments in the settings. It did nothing, and the builder itself is still in the settings of every pack.
- The automatic archive in that builder. No Java has such an option, and with it the game might not start.
- The "Reduce motion" setting. It changed nothing you could see.
- The SmartyCraft section of the settings with its two switches. The network agent, without which the server does not let you in, is always on now, and the launcher keeps the session by itself.

### Help wanted: Windows and a graphics card

- Decoding video on the graphics card has been tried on one single computer with Windows so far. If you have Windows, [this small program](https://github.com/Kitty-Hivens/skinema/issues/133) checks your card in about five minutes. It sends nothing itself: it puts `gpu-report.txt` beside it, with the version of Windows, the number of processors, the graphics card, its driver and the results. Look through it and attach it on that page, which everybody can see. That takes a GitHub account, the download does not. Windows may warn of an unknown publisher, since the program is not signed.

## [2.5.2] - 2026-12-21

A small update with fixes.

- The console always gets its font for Braille drawings. Now and then it stayed on a plain font instead.
- When the project's SmartyCraft service cannot be reached, the launcher no longer fetches skins and capes from SmartyCraft's site. It shows none until the service answers again.
- The Dark theme switch in settings is in the theme's colour, like every other switch.
- About: the details of your computer unfold evenly around the mark in the middle, a narrow window no longer loses room to a copy button that is not there, and the thanks to the testers has its heading again.

## [2.5.1] - 2026-12-21

A small update with four fixes.

- A right click on a text field no longer closes the launcher. It opens the menu with cut, copy and paste, in the window and in panels and dialogs alike.
- SmartyCraft packs sign in with your SmartyCraft account again when "Show as" is set to Auto. They used to start offline.
- A pack's versions screen has one frame and one close button.
- On Wayland the title bar shows only the buttons your desktop supports. On Hyprland and Sway the minimize button did nothing, and on Sway the maximize button too, so they are gone there.

## [2.5.0] - 2026-12-19

2.5.0 is a big one. It takes in 2.4.11, which never came out on its own, and a week and a half on top of it: a new about page, settings that open over the page you are on, a safer join to SmartyCraft servers, a launcher that starts on macOS again, a first beta for Windows and Linux on ARM, and Forge and NeoForge installing on a phone.

### Packs that are not tied to a server need a licence

A pack that names no server, from Modrinth, from the catalogue or one you made, now starts as your own Microsoft account, and the launcher refuses it where none is signed in. It used to start it under whatever name you had. Microsoft sign-in itself is not open yet: Microsoft has not approved the launcher for its game services, and until it does the sign-in stops at the last step. SmartyCraft packs are not affected.

### Joining a SmartyCraft server

Your game now joins through our service over an encrypted connection. Before this, the token of your account travelled over plain http at every join, readable by anyone on the same network, because SmartyCraft's own game library had it written in that way.

### Signing in again

If you have not opened the launcher since July, you will be asked to sign in once more. The old store your accounts were moved out of in July is gone. Your packs, settings and worlds are where they were.

### The about page

The about page is a single sheet now: the feather, a motto, the version, the people behind the launcher and the ones who tested it, a thank-you to you, and the licences of everything the launcher carries, each with what it allows and what it asks for, and a link to the source of exactly the version you are running. The facts about your machine sit behind a small handle and copy in one press, for a bug report. The update button there says where the update stands: ready to restart into, or one you have to install.

### Settings over the page

The settings and a pack's builds open over the page you are on, and closing them takes you back to it rather than to home. On a phone they take the whole screen, around the camera cutout, and back steps back before it closes.

### Updates

- Stopping the launcher with Ctrl+C, a closed terminal or a logout while it starts after an update no longer throws the update away.
- The release notes in the update dialog scroll with a bar.

### Time played

Time played is written as you play, every half a minute, so a launcher that crashed or a machine that went down loses half a minute and not the session. A laptop that slept the night with the game open no longer counts the night as played.

### Packs and the catalogue

- A pack page and a catalogue card show the newest version as soon as the mirror has it. They could show the one before for up to a day.
- Resource packs and shaders show a name and a version, taken from the file name where the pack itself says nothing.
- A failed install says so in the language of the interface, and its ring no longer looks like a finished download in red. An install that has ended offers no Cancel.
- A loader your device cannot install is refused in words, in your language.
- The widget palette, a pack's description and a project's description have scrollbars. You can now see how long that one description really is.

### The wardrobe and the figure

- The cape your account wears on the server is shown and marked worn, a clan cape included, even one set outside the launcher.
- The figure is drawn by your graphics card, lit, and comes closer on the mouse wheel. A double click puts it back.
- A moving skin no longer eats memory. It could take a session to over two gigabytes.
- One of the game's own skins on your account is marked as worn instead of being copied, the same picture imported twice is one look, and a picture that is no skin is refused when you pick it.

### The window

- Buttons drawn over the title bar can be pressed on a floating window manager. They used to drag the window.
- The first click on a window that is not in front is a click.
- Closing the window while the tray icon is up puts it in the tray. A window is never put away into a tray that is not there, and comes back by itself if the panel goes.
- Search results and other answers appear at once, where they waited for the mouse to move.
- A resize no longer empties a half filled sign-in form.
- The first Japanese, Chinese or Korean title scrolled into view no longer freezes the window, and opening a screen for the first time no longer crashes it now and then.
- A moving skin runs smoothly without the pointer moving over it, and the window draws each frame once instead of twice.
- The widget gallery no longer freezes on a widget that loads a picture of its own.

### Memory

The launcher's databases keep their cache within 32 MB where it could grow to gigabytes, and the memory a start takes is given back within seconds.

### macOS

- The installed launcher starts again. The package had stopped at the start since 2.4.9.
- macOS no longer asks whether the launcher may find devices on your local network. It asks the local network nothing.
- A Mac whose graphics cannot be used draws with the processor instead of stopping, and so does Windows.
- There is no build for Macs with an Intel processor. The libraries for video and for the badges in descriptions are no longer built for it. 2.4.10 is the last such version, and it keeps working.

### ARM

- Windows and Linux on arm64 have builds of their own, in beta.
- Minecraft 1.12.2 and older gets its natives on an ARM Mac and ARM Linux, and a version that has none says so before it starts instead of dying silently.

### On a phone

The app starts and draws its home screen. 2.4.10 closed itself a second after the tap. Forge from 1.13 on and NeoForge install on the phone: a NeoForge 1.21.1 pack takes about two minutes. Android is still a beta, and the badges drawn from a vector document still do not appear there.

### Typing and recovery

- A word you compose through an input method reaches the field. It reached nothing before, which is everyone typing Japanese, Chinese or Korean.
- Holding shift at start to get into recovery works on Wayland.
- A launcher that cannot open a window at all tells you with a notification in its own language, where the report is and how to send it.

### Gone

- The village is no longer built in. It ships as a module of the pixel interface. If it was your background, pick another one.
- The move of data from Aura, the launcher's earlier name. If you still have that data, start 2.4.10 once, or copy the folder by hand.

### Elsewhere

- The badges in descriptions are drawn by a renderer the launcher carries, with their inlined icons and without the grey halo.
- The about page names your screen's refresh rate, not a dots-per-inch figure that never measured anything.
- If the interface falls over while you drag something, the pointer comes back.

## [2.4.10] - 2026-12-10

2.4.10 changes how signing in to SmartyCraft works, makes copying work again, and fixes a long list of things that were broken or slow.

### Signing in to SmartyCraft

Signing in now goes through a service of ours instead of the launcher speaking SmartyCraft's protocol itself. Their site is out of reach for some of you, and our service is not. The news archive and how your account looks come through it too, so they are back for those who saw an empty rail.

What that means, said plainly: the service receives your login and your password when you sign in. The password is hashed the way SmartyCraft requires, passed on in the same request and dropped. It is not written anywhere, not logged and not kept, and there is no list of who is signed in.

What the launcher no longer sends: the old sign-in form carried your operating system, your Java version and the path Java is installed at, which on Linux usually contains your account name. None of that leaves your machine now.

Two-factor sign-in works, and the launcher no longer says it does not. A skin upload that is refused says why in your language.

### If your launcher stopped updating

A launcher installed before early December could not start any update made after that and kept running itself. It can install this one.

### Copying

Copying text did not work anywhere in the launcher. It works again.

### Video

- Dragging the timeline shows the picture as you drag and lands on the exact frame you let go at. It used to land up to two seconds early, and the thumb no longer slides back after you let go.
- The controls fade in and out.
- A video's sound plays as the launcher's own stream, so your system's volume panel lists it under Nexira, as a video.
- A video in a mod's description plays in the window, as one in a pack's already did.

### Selecting what is in a pack

- Holding a row and dragging selects a range from where you started, and moving back gives rows up again.
- Dragging inside a selection you already have extends it. Removing a row is a tap.
- A tap picks the row it landed on. A tap on the upper half of a row used to pick the one above.
- Escape drops the selection first, and only the next press leaves the page.

### The catalogue and pages

- Asked where a project should go, the install dialog listed nothing and spun forever. It answers now.
- A page with a long description opens quickly. One that took most of a second now takes a tenth of one.
- A pack's page starts loading while your pointer rests on its card, so it is ready sooner after the click.
- Search results stay on screen until the next ones are ready, and the lists have a scrollbar.
- A project's tab opens where you left it, and a screenshot opens at once.
- A picture that failed to load is shown differently from one that does not exist.

### The console

The console speaks the language of the interface, its cursor stands on the line you type on, and the follow button says what pressing it does.

### Elsewhere

- The panel that shows what the launcher is doing sits in the middle of the window, a little above the bottom.
- The wallpaper keeps moving while the window is visible but not focused, and its parallax travels further and settles faster.
- The about page scrolls on a short window and shows the right versions.
- The start screen fades in without its logo sliding.
- An empty home screen is centred instead of crowded into a corner.
- The setting that swapped in a server's own authlib is gone. Nothing used it.

## [2.4.9] - 2026-12-05

2.4.9 repairs two pages that 2.4.8 broke, and replaces the window the launcher lives in.

### The wardrobe and your profile

In 2.4.8 the Wardrobe page and the Profile page draw nothing at all: you see the background through them, and the launcher says the profile page did not start. Both work again. Nothing of yours was lost while they were blank, your skins and your account were always there, the pages simply could not be drawn.

### The launcher's window

The launcher now opens and draws its own window instead of borrowing one from the toolkit it is written in. You should notice this mostly by things that stop going wrong.

- On Linux the launcher is a native Wayland window now, where it used to run through the X11 compatibility layer. Focus, raising the window and the icon your desktop shows for it all behave the way every other window on your desktop does.
- Dragging the title bar and pulling the edges is done by your desktop now, not by the launcher. Snapping a window to a screen edge, half the screen, or into a tiling layout works the way it does for any other program, and the window no longer lags behind the pointer while you drag it.
- The launcher asks a little less of your processor while it sits there. Measured with both versions run one after the other on one machine, same window, same page, doing nothing: about a quarter of a processor core before, about a fifth after. The graphics side is unchanged, because it is the same picture being drawn. A window that is minimised or hidden in the tray is now not drawn at all.
- It does hold more memory than 2.4.8 did: around 450 MB at rest against 355, and more than that for a moment while it starts. Part of that is how an updated launcher is packaged rather than the change itself, and we have not finished telling the two apart.
- The pointer changes shape again: a hand over anything you can click, a bar over text you can select, and arrows on the edges you can pull.
- Scrolling goes the way you turn the wheel, and a trackpad set to scroll naturally is followed too.
- Holding shift or ctrl while clicking does what it should again, so extending a selection and picking several things at once work.

### Screens that scale

If your screen is set above 100 per cent, which every Mac is and many laptops are, the launcher was wrong in ways that are hard to live with: clicks landed short of where you aimed, the edges of the window could not be grabbed, the buttons in the title bar sat under your desktop's own drag area, and the window came back bigger every time you started it until it filled the screen. All of it is fixed, and all of it was measured on a screen at double scale rather than reasoned about. On a screen at 100 per cent nothing here changes, which is exactly why it went unnoticed for so long.

### Starting on a machine without a graphics driver

The launcher now starts on a machine whose graphics card cannot be reached: a virtual machine, a remote desktop session, or a computer whose graphics driver has not been installed yet. There it draws with the processor instead, which is slower but works. Before this it would not start at all, with no window and nothing said.

### Updating

Nightly builds could not update themselves: the new build was started and killed immediately, every time, so a nightly stayed on the version it had. Fixed. If you are on a nightly, this is the release that lets it move again.

Recovery mode also survives an update now. On an updated launcher, starting in recovery was shut down after a minute and a half and the update was rolled back, which is the one thing recovery exists not to do. The same went for a launcher whose start failed behind a window telling you so: the update was blamed and undone, when the cause was elsewhere.

A launcher that cannot start at all on your machine now says so and closes straight away. It used to leave a crash window on screen for a minute and a half, doing nothing, before the version you had came back.

## [2.4.8] - 2026-12-03

2.4.8 is mostly a rebuild under the hood. The interface is now built from modules and described by one document, the launcher updates itself in pieces, the loading screen and recovery are new, and a pixel-art village lives behind everything. A rebuild of this size takes a few things with it, and they are listed near the end. If you rearranged your interface in 2.4.7, read the first section before anything else.

### If you rearranged your interface

The layout editor now works on a new description of the interface, and arrangements made in 2.4.7 are not carried over. On the first start you get the standard interface. Nothing of yours is deleted: the old arrangement stays on disk untouched, together with what your widgets held, notes and checklists included, and going back to 2.4.7 brings all of it back as it was. 2.4.8 itself does not read it.

- Screens you made yourself are gone, and new ones can no longer be made. Every screen now comes from a module.
- Presets you saved in 2.4.7 are still listed in the editor, marked as older. They can be exported or deleted, not applied. The ready-made presets are gone. A preset saved now holds the whole interface together with its look.
- How the left rail marks the open section is kept, and so is Reduce motion.
- The "In-app title bar" setting is no longer read, so a window you had switched to the system title bar opens with the launcher's own again. The choice now sits in the editor's Window menu and applies on the next start. Choosing it is an edit like any other, so it also switches the interface to manual editing (below).
- The "Blur behind panels" switch is gone, and panels that ask for a blur get it.

The first change you make in the editor now asks before it lands: it switches the interface to manual editing, and from then on changes to the standard interface in later versions no longer reach you. Rolling back to the standard interface, in the editor's reset menu, deletes your arrangement for good and turns those changes back on. An undo that brings you back to exactly the standard interface does the same without asking. The editor also arranges everything at once now, with no tabs per area, and the widget panel says whether a change shows on every screen or on this one only.

### The village

When no picture of your own is set as the background, the launcher now draws a pixel-art village behind everything, and the panels turn to glass over it as they do over a picture. It keeps your local time: the sun and the moon cross the sky by the clock, the moon in its real phase, with colours for day, dusk and night, drifting clouds, smoking chimneys and lit windows. From December to February it is winter: snow falls in layers and piles up on the hills, drifts and slides, roofs and spruces carry it and icicles hang from the eaves, there is an aurora at night, and around the New Year a spruce is dressed and a garland goes up. Summer nights have fireflies and summer days have birds. Someone walks the path between the houses and now and then goes indoors.

It follows the pointer. The layers lean a little as it moves and a quick sweep stirs the snow. Where the village shows between the panels, you can take the sun or the moon and drag it across the sky, and it drifts back to the clock when you let go. A campfire burns between two houses from evening into the night, and a press throws a log on it, by day too. In winter a press makes a snowball and letting go throws it, so the passer-by would do well to keep moving. On a dark night a shooting star crosses the sky now and then, and at midnight on New Year's Eve there are fireworks.

The village holds still while the window is minimised or out of focus and while Reduce motion is on. A picture of your own still takes its place. There is no switch for a plain background yet, and the village makes no sound.

### Updating the launcher

From this version on, the launcher updates itself in pieces. A release is split into the Java runtime, the libraries and the launcher's own code, each piece signed, and an update downloads only the pieces that changed. The new version is put together beside the one you are running and takes over at the next start, so an update cut off halfway leaves your launcher as it was, and if the new version fails to start, the launcher goes back to the one before by itself. Without a network it waits for one instead of failing.

Settings have a choice of when an update is downloaded: when you ask, in the background (the default), or at start. At start, the loading screen waits for a version that is on its way, shows how fast it comes and how long is left, and offers to start right away while the download carries on. As before, the launcher asks GitHub for the newest release, and the pieces come from there.

The update to 2.4.8 itself still arrives the old way, as one file. The phone does not update itself yet.

### Loading screen and recovery

The loading screen is quieter: the launcher's mark and name, one thin line that fills as it starts, and what it is doing with an honest percent, in the colours of your theme. The pixel frame and the dithered fade are gone.

When the launcher fails to start, the failure opens as a small desktop of windows, with a notification in the corner: what went wrong, the end of the log, and the recovery actions. The windows can be dragged, folded and closed, and a press on the notification brings them back. Recovery offers switches for the parts of your system the launcher uses (tray, notifications, video backgrounds, keyring) and four resets, each of which says what it deletes and asks once more before it does. The recovery you open on purpose, and the one that appears after repeated crashes, are the same desktop.

After a crash the interface comes back one page before the one it crashed on, and after a second crash in a row it comes back home, so one broken page no longer takes every restart down with it. Windows opened beside the main one close after a crash.

### Themes and the look

- Lotus is now a port of the Lotus theme for JetBrains IDEs, in dark and light. If you used Lotus Dark, you are on Lotus.
- Signal is new: neutral greys with one red, in dark and light.
- Cyberpunk, Vaporwave, Matrix, Synthwave and Neon Dreams no longer ship. If you used one of them, you are on the default theme.
- Themes are drawn in the colours their authors chose. The launcher used to shift text colours on its own to reach a contrast ratio, which changed how some themes looked. A theme of your own is now drawn exactly as you wrote it as well.
- Buttons show the pointing hand of your system's cursor theme, and every progress bar in the launcher looks the same. The menu a right click opens in the log, in a text field or over text is the launcher's own, in your theme.
- A video's download bar no longer reads the wrong way round in a light theme.
- A pack's content list sits on one panel, every second row is shaded, and a scroll that stops lands on a whole row.

### Windows, menus and keys

- The console opens in a window of its own beside the main one and stays open when the main window hides to the tray. On a phone it opens over the launcher as before.
- Menus, lists, tooltips and dialogs inside the window stack properly: a menu opened from a dialog shows above it, Escape closes the topmost one first, and the keyboard goes back to whatever opened it.
- Back, from the mouse's side button or a phone's back gesture, walks through the pages you visited and never takes you out of the launcher. A page of a pack you have since deleted is skipped.
- Links in descriptions and on every other page open only when they are web addresses.
- Quitting with a game running brings the window up before it asks.
- A notification's action opens in the main window and brings it to the front.

### Signing in and typing

- The password field has an eye, so you can check what you typed before signing in. Copying out of it stays blocked either way.
- The two-factor code takes digits only, and Enter right after the last digit sends the whole code.
- With an input method, a word committed right before Enter is no longer lost, and the password field no longer shows its last letter for a moment.
- An undo or a redo in a text field followed at once by Enter sends what the field shows.
- If the saved account fails to sign in at start, the launcher ends signed out and says so, instead of loading forever.
- Removing an account right after choosing another could sign you back into the removed one. It no longer does.

### Packs and downloads

- A download that goes silent is given up after thirty seconds and tried again, instead of holding up an install for ten minutes. On a connection that drops often but still moves data, a download keeps going as long as it gets anywhere, and a piece cut off resumes from where it stopped.
- An install that fails or is cancelled keeps what it downloaded, and the next attempt, or another pack that needs the same file, picks it up from there. Kept files go after seven days and never take more than 4 GB.
- Cleanroom 0.7 installs, where before no 0.7 build could. A 64-bit PC also stops downloading the ARM and RISC-V copies of some libraries.
- Pack covers appear at once from the last run instead of after a placeholder, a cover the mirror has changed shows its new picture, and the covers of installed packs are loaded before you open them.
- A pack you detached keeps its cover. A detached pack from the mirror or Modrinth can be attached back to its source: you first see what it will remove and change, and then it moves to the source's build the way an update does.
- On Windows and macOS, a mod the pack names with other capital letters than the file on disk, JEI.jar against jei.jar say, was deleted as foreign before a launch. It stays now.
- Files the mod loader unpacks from inside a mod are kept only when they match what that mod carries, so a stale or half-written copy is replaced instead of loaded.

### Android

- Picking a file through the phone's file picker works for importing a pack, adding mods, uploading a skin and choosing music. A file the picker handed over without a path used to be dropped.
- Browse could not search Modrinth on Android 12, and a few other places used calls that phones before Android 14 do not have. Fixed.
- Back never closes the launcher, and a keyboard's Escape closes dialogs, menus and sheets.
- Dialogs, sheets and the versions picker end above the on-screen keyboard, so their buttons stay reachable while you type, and the console and the versions picker fit a phone's screen.
- The app has an adaptive icon that follows the system's themed icons.
- The launcher's data stays out of cloud backups and phone-to-phone transfers, since it holds sign-in secrets that only work on this phone.

### Modules

Almost everything the launcher shows is now a module of its own: the pages, the console, the notices, the music players, the news, the update and the village. Day to day this changes little, but it decides what a module may do.

- A module sees what another module offers only when it declares that it needs it, and a module from a jar sees nothing of the launcher's own code.
- Modules can bring backgrounds, sources for Browse (a source from a jar can list and show packs, not install them), and their own words.
- A module that waits for another one says why in the module list, with a button that switches on what it waits for.
- Modules built for 2.4.7 do not load in 2.4.8 and have to be built again for it.

Every word the launcher shows can now be changed, and a language of your own added, with plain text files in the translations folder of the launcher's data folder. The documentation has a page on how.

### Removed

- The ready-made layout presets, screens of your own, and applying a preset saved in 2.4.7 (see the first section).
- The "Blur behind panels" and "In-app title bar" settings. The title bar choice moved into the editor.
- The neon themes: Cyberpunk, Vaporwave, Matrix, Synthwave and Neon Dreams.
- The April Fools pranks of the first of April, the close button that ran away from the pointer among them.
- The command-line version of the launcher, which was never among the downloads.

### Everything else

- On the desktop the launcher's logs went to a temporary folder instead of its data folder, so the diagnostic bundle had none. They land in the data folder now. The bundle also writes your home folder as ~ in every file it holds, logs and crash reports included.
- Each part of the settings is kept in a file of its own, and the language, theme and dark mode you choose survive a step back to 2.4.7 and forward again.
- Text sizes across the launcher follow the type scale, a few titles stored in capitals read normally, and many smaller things were fixed on the way, as tends to happen when you take the whole thing apart and put it back together.

## [2.4.7] - 2026-11-11

2.4.7 finishes what the beta started: Browse finds mods, resource packs and shaders, and installing them into a pack is done properly. Since the beta it has picked up a phone, a window that finally behaves on Windows, and a long list of fixes.

### Android, in beta

Nexira runs on 64-bit ARM phones with Android 12 or newer. The APK is on the release page beside the other downloads. The same home screen, Library, Browse and settings, laid out for a phone held either way, and the games run on the phone itself: the launcher fetches a Java and the graphics libraries made for Android, gives the game a full-screen window, and passes it your fingers, a mouse or a keyboard. With the TouchController mod in the pack you get proper on-screen controls. On the phone a game needs LWJGL 3: Minecraft from 1.14 on, and 1.12.2 and 1.7.10 packs on Cleanroom or lwjgl3ify. Forge from 1.13 on and NeoForge are not offered there yet. It is a beta: expect rough edges, and tell us where they are.

### Browse and installing

Everything the beta brought is here: mods, resource packs and shaders from Modrinth beside packs, filters that work the way Modrinth's do, installing straight into a pack with what it needs, and pages for packs that work like a mod's. On top of that:

- An install that went without a required dependency says so on the card and in the install dialog, not only on the project page.
- A dependency that is in the pack but switched off is no longer counted as there, and a library already in the pack under another file name is not added a second time.
- Try again installs the version that failed, not the newest one. A link followed from one project to another keeps the pack you were installing into.
- A modpack can no longer be installed into a pack as if it were a mod.
- Coming back to a search shows it as you left it, and a search reads the pack again if it has changed since.
- Finding out which packs a project fits no longer sends a list of every file in every pack to Modrinth. It is worked out on your computer.

### Hivens packs

Resource and shader packs that come with a pack keep the choice you made through updates, rollbacks and repairs, including one switched while the game had it open, and a pack whose details can't be fetched right now keeps its own files locked instead of offering them for replacement.

### The window

On Windows the launcher window now behaves like any other window: you drag it by the top bar, resize it from any edge and snap it to the side of the screen, and maximised it no longer covers the taskbar. The light strips that flashed along an edge while resizing are gone, the buttons in the corner are drawn crisply, and the window opens the way you left it, maximised or where you put it. Notifications reach the desktop when the launcher is installed with the installer. On Linux, a desktop that moves windows itself now moves and resizes the launcher too, with its own snapping, and the window no longer opens the size of the screen with its top pushed off it.

### Typing

On a slow computer, text fields dropped letters typed at an ordinary pace, and clearing a field could leave some text behind. They keep every letter now.

### Modules

Widget modules can bring more than widgets: full-screen effects, themes and particle fields, each with its own settings and its own words in your language. The example modules carry a kaleidoscope, an old CRT look, a glitch, two themes and two particle fields. The effects come with a warning for anyone sensitive to flashing.

### Everything else

- A download cut off part-way picks up where it stopped instead of starting over.
- A Java that will not start is caught before it replaces the one you have, and the launcher says why instead of calling the archive damaged.
- While your saved account is still signing in at startup, Play says so and waits, instead of offering to sign in or to play offline.
- A press on the edge of a text field reaches the field, clearing Browse's search keeps the cursor in it, and the console keeps its shortcuts after a click on its toolbar.
- Search results stop piling up on disk forever, and a few dozen smaller things got fixed along the way, as they do, you know how it is.

## [2.4.7-beta] - 2026-10-09

### Browse

Browse now finds mods, resource packs and shaders from Modrinth, not only packs.

- **Filters** on the right work the way Modrinth's own do: game version, loader, categories, environment, licence, and, you know, all the rest of what's there. Chosen versions fold under the search into ranges like "1.20.x".
- **Installing into a pack.** Pick a pack and its game version and loader become filters. What it already has can be hidden, and the button on a card installs straight into it. Find projects on the Content tab opens Browse already aimed at that pack.
- **With no pack picked**, installing asks where to, shows for every pack whether it fits, and can make a new one for the project.
- **Tags are clickable.** A category, loader or version on a project page opens Browse with that filter.

### Installing mods

Installing takes the newest release that runs on your pack, not whichever build the catalogue happened to list first. Quilt packs take Fabric mods, and NeoForge 1.20.1 packs take Forge mods.

Required dependencies come along on their own, resource packs and shaders land in their own folders, and a new version of a mod replaces the old one instead of sitting next to it. If something didn't go in, the install says what and why, rather than pretending everything is fine. Files the pack put there itself are left alone: a pack update would only put them back.

While something is being installed, Play says so and waits, and nothing is installed into a pack whose game is running.

### Hivens packs

Resource packs and shaders that come with a pack from the Hivens mirror now answer to the pack, the way its mods do. Required ones are always on. Optional ones are switched on and off in the Content tab and in the pack's settings, and the choice survives an update and a repair: a resource pack you turned off used to come back after an update, next to its own switched-off copy. Your own resource packs and shaders are still yours to add, turn off and delete as you like.

### Pages

- A pack's page in Browse now works like a mod's: the same tabs, a versions table you can install any of them from, the changelog and the gallery, with the details in the right panel.
- A mod Modrinth doesn't know gets its page from the Hivens mirror's registry: name, authors, dependencies and the packs it's in.

### Small things

Dropdowns across the launcher are redone: bigger rows, the current choice highlighted, and the button stays lit while its list is open. A small thing, but a nice one. For us, anyway.

## [2.4.6] - 2026-10-07

### Music

There are ten player widgets now instead of four, and you pick the one that suits the place you put it. Beside the card led by the cover, the one that takes on the colour of the record it is playing, the plain readout and the one that fills up as the track plays, there is a tile that is nothing but the cover until you point at it, a disc, a token the size of a single cell, and several built around the shape of the track itself. The music card Home had before is replaced by the cover-led card and keeps its place on your screen.

Four of them draw the track. The launcher reads the file once and works out its shape, so what you see is the outline of that actual piece of music rather than a bar filling up, and the part already played is inked. It takes about a second per file, once, in the background, and a file it cannot measure simply stays flat instead of leaving a hole.

The queue and your place in it are still there after a restart, and nothing is opened until you press play.

Your desktop now knows what is playing. Media keys work, the media widget shows the track, the artist and the cover, and its buttons drive the launcher. In the system volume panel the sound appears as Nexira with its own icon instead of an unnamed Java process, so you can turn it down on its own, send it to another output or point an effects rule at it.

Every measure answers a press and follows a drag, wherever it appears: a bar, the shape of the track, the same shape stood on end, the ring around a disc, or the whole body of a card.

And a long list of smaller things. A click on a measure lands every time instead of roughly half the time. Dragging around the disc keeps following your hand instead of stopping when it strays past the edge. Changing tracks no longer leaves the scrubber working from the previous track's length, so a click halfway along a short track stops jumping to the end of it. The clock and the bar agree with each other. A track with no tags keeps one name instead of renaming itself while it loads. The play button on the cover card is legible on the dark theme. An empty player opens a file wherever you click it, including at widths where its artwork square is not drawn.

### Packs and playing

A pack that is not tied to a server now always starts offline. Before, it could receive the session of the account you were signed in with, and a mod in that pack could take it. Signing in offline from your profile now works and is still there after a restart.

The Play button now says why you cannot play: the pack is updating, its files are being checked, another game is running, or you need to sign in. While an update runs, the button itself becomes the progress bar. In the "Pack hero card" and "Quick launch" widgets you can choose where the explanation goes: inside the button or beside it.

Creating a pack from scratch is easier. The loader version is picked from a list of what that loader actually publishes for your Minecraft version, with the recommended build and the betas marked, and leaving it empty still means the latest. Cleanroom and lwjgl3ify are in the list of loaders now too. A loader that has nothing for the version you chose, or a Minecraft version that does not exist, says so straight away instead of after downloading the whole game.

A pack now remembers the loader version it was installed with. Before, a pack created without one quietly moved to each new loader release, could reinstall Forge at the next Play, and needed the internet to start. Now it starts offline for every loader once it has been played once.

NeoForge installs on Minecraft 1.20.1 and on the new 26.x releases, where it failed before.

You cannot delete a pack while its game is running or while it is being updated. The delete button says why. Deleting a pack also clears the backups kept for rolling it back, which used to stay on disk for good.

A pack you delete while the launcher is updating packs in the background stays deleted. Before, the update could write the whole pack back to disk, where it took up space without showing in the Library.

Detaching a pack to local makes it fully yours: mods you add to it stay, where before the next Play removed them.

The Content tab shows a mod once even if both its on and off copies are in the folder, turning a mod on no longer brings back an old copy of it, and a file whose copying was interrupted is not left half-written in your mods folder.

Rolling back an update, or editing a pack's settings while something else changes it, no longer undoes your playtime, notes or other settings.

A mod you turn off while the game is running is turned off the next time you play, where before it could keep loading.

Quitting the launcher while a game is running now asks whether to leave the game running or stop it, and your playtime is recorded either way.

Stopping a game from the launcher waits for it to actually close before Play comes back, so you cannot start a second copy on top of one still saving, and the time you played is counted.

Stopping a launch while it is still getting ready no longer leaves an error on the Play button or lets a second game start beside the first.

An update that is interrupted, whether you cancel it, the launcher closes or the power goes, puts the pack back exactly as it was instead of leaving it half updated.

### Accounts and sign-in

Accounts with two-factor sign-in ask for the code once. If getting a pack ready took longer than half a minute, the launcher signed in again after you had typed the code, which cancelled that code and asked for another. A slow connection also no longer sends you a second code, and no longer reports a correct code as wrong.

Signing in by hand while the launcher is still trying your saved account keeps the account you chose. Saved accounts survive the launcher being closed in the middle of saving them. The key your SmartyCraft account signs things with is now kept in the system keyring with your password, not in a plain file. If you go back to an older version afterwards, sign in again before uploading a skin.

Uploading a skin works after you have played. The wardrobe imports your own SmartyCraft skin, and no longer that of a SmartyCraft player who happens to share your Microsoft name.

A SmartyCraft sign-in the launcher cannot finish now says so when you sign in. Before, the game started anyway and failed at the server with no explanation.

Opening the launcher after using a newer version no longer rewrites your saved accounts in an older format. It tells you that changes to them will not be kept.

Signing out of everything really signs you out: the next start no longer signs you back in offline under your old offline name. The profile no longer freezes while the system keyring is slow to answer.

### Privacy

Crash reports and diagnostic bundles no longer include your account name, and the launcher lets go of the login it handed a game once that game has closed. A pack can no longer make the launcher download from an unencrypted address. A mod update that arrives damaged is downloaded again rather than failing.

The command-line launcher no longer prints your login token, and a crash report no longer puts your account name into the address of the page it opens. On macOS, a launcher update that fails while copying no longer leaves you without a launcher.

### Everything else

On Linux, a launcher update that crashes shortly after it starts is undone, and the previous version comes back on its own. Before, the old version was deleted two seconds after the new one started, so a build that opened its window and then died left nothing to go back to.

A run of small things that worked in one place and not in the next now work in both. A mod you install finishes with everything it needs even if you leave the page, and a skin you apply in the wardrobe still lands if you leave before it answers. Uploading a skin also works right after the launcher signs you in on its own. Loading a saved layout keeps the screens you made yourself, and it can be undone. A drag in the editor cut short with Esc no longer leaves the mouse pointer hidden, and a damaged layout file no longer sends the launcher into a restart loop. A layout file that cannot be read is kept as it is instead of being replaced by the default the first time you edit something, and the launcher tells you so.

A YouTube or Vimeo video no longer plays a fragment of itself in place of the whole thing, and scrubbing a video no longer ends it with an error. Lists of loader versions and news that stall now give up after twenty seconds instead of spinning for ten minutes. A module you switch off in recovery mode stays off, and stopping a game also stops anything it started.

Changing the theme, the language or the launcher's settings no longer holds the window still while the change is saved to disk.

## [2.4.5] - 2026-09-15

A pack that has fallen behind catches itself up when you press Play. Until now the launcher noticed that the files were not the pack's, said nothing on screen, quietly withheld your login and let the game start anyway, so the server turned you away with no explanation anywhere. This was easy to walk into: if a version of the launcher could not install some of a pack's mods and the next one could, the old files were still sitting there. Now the missing pieces are fetched first and the launch goes ahead properly. If the mirror cannot be reached, the launch still happens exactly as it did before.

Large mods hosted on CurseForge install again. Anything past about 24 MB is fetched in pieces, and the CurseForge edge server answers a request for a piece with "not found" while happily serving the whole file to anyone who asks for it in one go. The launcher read that as the file being gone. One 24 MB library was enough to leave a whole pack unverified and refused at the server.

Mods the mirror hosted itself now come straight from where their authors publish them. Nothing changes in how a pack installs: the files arrive the same way and are checked the same way, and the launcher shows which of them came from GitHub.

Turning an optional mod on or off no longer quietly undoes a pack update that finished while you were looking at the list. And a mod you switch off is no longer left loading anyway when something was holding its file at that moment: the launcher tries again once the downloads are done and tells you if it still could not.

Rolling a pack back to an earlier build restores the list of what belongs in it, not just the files. Without that the pack could lose its own mods on the next launch. Packs also stop losing that list to a crash or a power cut partway through writing it.

When a check-and-repair could not finish, it says so instead of showing the same green line as a clean run, and names the files it could not fetch.

## [2.4.4] - 2026-09-15

Packs whose mods live on CurseForge install completely again. The launcher could fetch from Modrinth and from the mirror, and a mod published on CurseForge was quietly left out. The pack then looked modified, the login was withheld and the server would not let you in, with nothing on screen to say why. Those mods now download like any other, and no CurseForge key is needed for it: the mirror resolves the link in advance.

A mod whose author has turned off third-party distribution is handled on its own. There is nowhere to fetch it from, and the launcher now says that rather than sounding out of date, because updating would not help.

Checking and repairing a pack names what it could not fetch instead of calling the pack whole. And once you have put such a mod in place yourself, the check accepts it: a file that matches what the pack describes is yours to have put there.

A pack whose listing holds one entry this version cannot make sense of installs the rest of itself. Before, that single entry stopped the whole listing from being read.

Your choice of optional mods survives a pack update for mods hosted on CurseForge, rather than resetting when the file name changes with the version.

Mods from CurseForge show their icon wherever one can be found.

## [2.4.3] - 2026-09-12

Packs stop being called tampered with over files their own mods write. The launcher was watching everything under the mods folder, and it now watches the two places the game actually loads from, so a mod's own cache or a library it unpacks for itself is left alone. The same change closes a hole in the other direction: a mod dropped in as a plain folder rather than a jar used to load without ever being questioned, and is reported now.

A pack that kept shrinking its own memory gets it back. The launcher works out how much a pack needs from previous sessions, and a launch that died in the first seconds counted as one of them, so a run of failed launches walked the figure down to its floor and left it there. Only a session that lasted counts now, and the figure can go back up.

## [2.4.2] - 2026-09-12

Packs on 1.7.10 stop ending their own session seconds after launch. Two mods put a jar next to the others while the game is starting: IndustrialCraft 2 unpacks a library it carries inside itself, and CodeChickenCore moves mods the pack already had into a folder of its own. Both looked like someone had tampered with the pack. The launcher now recognises a file one of the pack's own jars was carrying, and a file that is one of the pack's mods moved somewhere else, matched on its contents rather than on its name, so a file swapped under a familiar name is still caught.

## [2.4.1] - 2026-09-12

Japanese joins the interface languages, marked experimental. The launcher now carries a font that can draw it, so Japanese, Chinese and Korean text renders from the launcher's own bundle instead of depending on what your system happens to have installed. That goes for track titles and pack names too, whatever language the interface is in.

Music got most of the work. There are four player widgets to choose between now instead of one shape: one led by the album art, one that takes its colour from the cover, one that shows no picture and makes the time the hero, and one where the card itself fills up as the track plays. You can pick several files at once and they queue up, skip forward and back, and repeat one track or the whole queue. The volume is remembered between sessions instead of jumping back to full every launch.

Menus and dropdowns open out of the control you clicked rather than appearing beside it, stay on screen near an edge, and scroll instead of running off the bottom. Icon-only buttons say what they are when you hover them, which before this they did in four places in the whole launcher. The volume slider is a slider again rather than a bar with a gap in it.

The news panel can show a second channel: a selection that ships with the launcher and needs nothing set up, or any RSS or Atom address you put in settings. Rows on that channel are text and nothing else. They do not open anywhere and no images are fetched for them, so the whole channel costs one request to the one address you named.

An idle launcher now gives memory back to the system, dropping from about 610 MB to about 375 MB without lowering any ceiling, so heavy moments still have the room they had.

Packs with a mod that carries other jars inside itself, Scalar among them, no longer have those files deleted and the session ended a few seconds after launch.

The Windows installer builds again. The Library-first home option is gone: the Library was always one click away in the sidebar, so it was a second road to the same screen.

## [2.4.0] - 2026-09-05

2.4.0 is what the previews and betas of this line were building toward. Most of it is the surface layer: what a panel is made of, whether the number you set reaches the pixel, and whether the launcher gets out of the way once the game is running. The rest is a list of things that quietly did not work, several of which could cost you an account, a session, or something you had typed.

### Highlights
- **Your layout resets once, on the first start.** A panel is described in numbers you can set now, rather than in preset names that each moved three values at once. There is no honest way to read the old descriptions as the new ones, so the arrangement goes back to the one the launcher ships with. Your old file is left on disk, untouched.
- **The appearance controls do what they say.** The opacity slider moved nothing at all before: every panel drew at one fixed value on a dark theme and refused to be see-through at all on a light one. Blur now blurs what is actually behind a panel instead of a copy of the wallpaper, a panel stops painting a hard square behind its own rounded corners, and it can be a squircle, a star or a polygon.
- **A two-factor account stops being thrown out of the game.** Opening the launcher signed you in again, and SmartyCraft kills the previous session on every sign-in, so the game you were already playing dropped you with a verification error moments later and nothing on screen connected the two.
- **You can add widgets yourself, without waiting for us.** A widget module is a `.jar` you drop into the widgets folder. The launcher finds it at startup, and there is no install step, no registry to update and no store to submit to. Nothing is sandboxed, so treat a module the way you would treat a game mod: install ones whose source you can see.
- **Browse shows more than its first page, and a pack page reads like a page.** The catalogue asked for one page and never the next, and a single refused request ended the listing until you restarted the launcher. Descriptions were drawn as one column of flat text with every image stretched to the full width, so a sixty-pixel badge came out banner-sized. Headings, tables, quotes and folds now look like what they are, screenshots have a gallery of their own, and a description can no longer hang or exhaust the launcher, which it could do from text the pack itself supplies.
- **The launcher gets out of the way whichever way you started the game.** Hiding after launch only worked from the classic dashboard. A pack started from the Library, from its own page, after a two-factor prompt or after an offline retry left the window standing in front of the game.
- **The window opens at full size, immediately.** It used to open small and be resized after the first frame was already drawn, which showed about two seconds of white around one correctly drawn corner.
- **Installing an update stops looking like a freeze.** The launcher sat on screen, no longer drawing, for the whole swap, and on Linux wrote two full copies of itself to do it. The window goes down first now, and the install is a rename.
- **Update notes arrive in your language.** Every label in the update dialog was translated except the one thing you open it for. The Russian and German notes existed and were read by nothing at all. They are their own document now, written for you rather than cut out of the developer log, and a note can be corrected without cutting another release.
- **News goes past three items, and shows up before you sign in.** The rail read from a payload that carries three and always has, so asking for twenty gave you three; it reads the site's archive now, a page at a time as you scroll. Neither the news nor the server list needs an account, but both were empty until you signed in, because the only place to accept the server's certificate was inside the login form.
- **A pack that is playing asks before its files are rewritten.** Update, version switch, rollback and repair all overwrite mods and configs the running game already has open, and none of them used to look at whether the game was running. They ask now and go ahead if you say so, because you may have a reason the launcher cannot see.
- **Picking an older build installs that build.** The version picker recorded the build you chose and downloaded the newest one, so what was on disk was never what the launcher thought it had.
- **Nothing quietly takes your things.** Reset customization on the recovery screen deleted the notes and checklists you had typed into widgets, and asked nothing first. A launcher started while the system keyring was locked erased your saved account for good. A mod whose download failed reported itself installed. And a pack update handed back the pack's copy of a file it had never changed, over the edit you had made to it, which is how a pack that ships a server list took your server list with it.
- **Your session stays out of the logs.** A response the launcher could not read was written to the log with your uid and session token in it, and from there into any diagnostic bundle you sent for support.

## [2.4.0-beta5] - 2026-08-05

2.4.0-beta5 is a [critical] release. It fixes checks that were not running and repairs that could not happen. The guard meant to protect a mod's settings was matching the mod's own jar, so the most commonly installed mods were never updated, never retired when a pack moved on, and never repaired when their archive was damaged. A modern-loader pack picked which version file to read by directory order. The launcher hash could be poisoned by a single error page and stayed poisoned across restarts. The JVM-argument builder could compose a set the JVM refuses to start with. Stop gave up after a signal a wedged game ignores.

### Highlights
- **Guarded mods update again.** JEI, JourneyMap, VoxelMap and Xaero's maps were treated as untouchable config, so a pack update never replaced them and a damaged jar was never repaired. They are ordinary pack content again; the settings directories they exist to protect still are protected.
- **Modern-loader packs launch reliably.** Forge and NeoForge packs picked one of two version files by whatever order the filesystem returned, and picking the wrong one failed the launch with a message about a library nobody asked for.
- **The JVM-argument builder produces a set that starts.** Switching the collector and applying twice could compose arguments the JVM rejects outright, and the launch surfaced only an exit code.
- **Stop stops.** It sent one polite signal and gave up; a game that ignores it now gets a forced kill, and its child processes with it.
- **Nothing loses your things.** An interrupted write could erase the whole skin library, and a preset named in Cyrillic overwrote the one saved before it.

## [2.4.0-beta4] - 2026-08-03

2.4.0-beta4 closes the ways code could reach a launch that the pack never named. An installed pack is now held to its own bytes rather than its own filenames, the check is asked again with the game about to start, and the launcher stops carrying into the process anything it was handed on the side: its environment, the arguments a pack's settings supply, the native libraries in the instance, and the interpreter it was told to run. The SmartyCraft server list is deprecated with this release.

### Highlights
- **A pack launches as the pack, by content.** Installed mods are checked against the bytes the pack declared, not against their filenames, so a file swapped under a name the pack uses no longer passes.
- **The check happens again as the game starts.** It used to run before the sign-in, minutes before the process existed; a pack changed in between is now caught.
- **Nothing rides in on the side.** Settings that point at outside code, variables inherited from the desktop session, and a runtime that is not a real program are all refused on a launch that signs into a server.
- **A modified pack says so.** The launch stops with a message instead of starting a game that cannot join.
- **The SmartyCraft server list is on its way out.** It is deprecated in this release and goes away in 2.5.0; packs replace it.

## [2.4.0-beta3] - 2026-08-02

2.4.0-beta3 makes two-factor accounts playable and closes the ways a mod could ride into a pack uninvited. Signing in with a second factor now works end to end: the code is asked once when you press Play, and the game starts on a session minted for that launch. On the content side, a pack is held to its own file list before every spawn, files that refuse to be deleted are treated as the obstruction they are, and the sweep touches only what a loader would execute -- caches, configs and the launcher's own bookkeeping are left alone.

### Highlights
- **Two-factor accounts can play.** Sign-in with a code works, and it is asked once per launch instead of over and over. Every background re-login that used to invalidate your session behind your back is gone.
- **A pack launches as the pack.** Jars added to an installed pack are removed before the game starts, and a file that cannot be removed means the launch goes ahead without a sign-in rather than pretending everything is fine.
- **Only mods are swept.** Mod caches, configs and leftovers are no longer deleted along with them -- previously a launch could wipe a loader's remapped-jar cache and cost you a full rebuild.
- **Packs install again where a platform library is not shipped.** A pack whose loader lists a macOS-only library no longer fails to install on Windows and Linux.

## [2.4.0-beta2] - 2026-08-02

2.4.0-beta2 closes the gap between what a pack says it is and what actually launches. An instance is held to the list of files the pack consists of before every spawn, not only when it syncs, so a jar added by hand between two syncs no longer rides along. A launch also carries only a session it earned: offline, an unverified instance, and a refresh that could not go through all start the game with the token stripped. Alongside that, a failed pre-spawn refresh finally says so instead of surfacing as Minecraft's own "Failed to verify username", and the packaged runtime stops reporting a class-data archive mismatch at error level on every launch.

### Highlights
- **A pack launches as the pack.** Files added to an installed pack's `mods/` are removed before the game starts, and the launcher names what it removed. Only what the pack itself declares loads.
- **Your token stays out of launches that did not earn it.** An offline launch, an instance the launcher could not vouch for, and a launch that could not reach the login server all start the game without a session token.
- **The launcher tells you when your session is stale.** Instead of the game refusing your server join with "Failed to verify username", the launcher says up front that it could not refresh the session and what to do about it.
- **A quieter, lighter start.** The packaged runtime no longer prints class-data archive errors at every launch, and a stale archive after an update no longer silently disables class sharing.

## [2.4.0-beta] - 2026-07-30

2.4.0-beta continues the preview and rebuilds what the launcher does with the network. Every file it pulls onto disk -- a runtime, a JDK, a pack, a mod, a loader installer, its own update -- moves onto one transfer engine that retries, resumes from where the connection broke and falls back to a mirror, and a verified file keeps a block map so a damaged pack is repaired by its damaged blocks instead of fetched again. A pack's builds get their own screen with a per-build changelog, switching and rollback, and pack updates announce themselves in the notification center. Nightly builds and a Pre-releases toggle replace the update-manager window. A hardening pass keeps session tokens out of logs and diagnostic bundles, scopes a certificate bypass to the host it was granted for, and bounds every path and archive a server document gets to choose. ProGuard is gone and the Linux AppImage drops to ~74 MB.

### Highlights
- **This is a beta.** It carries everything since the 2.4.0 preview -- please keep reporting anything broken on the issue tracker.
- **Downloads that survive a bad connection.** Every download in the launcher now retries and picks up where it stopped instead of starting over, splits big files into pieces that are fetched in parallel, and falls back to another mirror -- so a reset in the middle of a 200 MB runtime or a 300 MB resource pack costs seconds, not the whole transfer.
- **Repair a pack instead of re-downloading it.** Pack settings gains Verify and repair: it checks the installed files against the build the pack is pinned to and fetches back only the damaged parts of the damaged files. Your own jars, your disabled optional mods and your edited configs are left alone.
- **Every build of a pack, with its changelog.** A versions screen lists the mirror's retained builds and shows what each one adds, updates and removes, so you can switch to a specific build or roll back with the change in front of you.
- **Updates tell you about themselves.** A new pack build raises a notification and the Library card carries a clickable update pill, instead of the update happening silently or not at all.
- **SmartyCraft servers on modern Minecraft.** Joining an SC-bound pack's server on a modern version works, and other players' skins render instead of falling back to the default.
- **A lighter launcher.** The Linux AppImage drops from ~95.6 MB to ~74 MB, a custom wallpaper is cached at your display's size instead of being re-decoded at full resolution every start, and the Content tab stops re-cracking every jar on each open.
- **Your session token stays out of the logs.** The token no longer reaches `game.log`, the crash report and the diagnostic bundle are redacted where they are written, and the credential file is created readable only by you.

## [2.4.0-preview] - 2026-07-14

2.4.0 opens the launcher onto the wider modding world. A new Browse tab searches and installs Modrinth modpacks, imports a `.mrpack` / a CurseForge zip / a foreign launcher's instance, or builds a pack from scratch; a Wardrobe manages your skins and capes over a reworked 3D character stack; the launcher can follow your desktop's colour scheme; and a boot screen plus a recovery mode carry a start that goes wrong. Underneath, the whole interface moves onto a single `:nx-ui` design system, the launch engine splits into headless modules with a native CLI, and the build moves to Java 26. Microsoft / multi-account infrastructure lands but stays gated off pending a later release.

### Highlights
- **This is a preview**. 2.4.0 is a large, fast-moving release shipped early as a preview -- expect rough edges, and please report anything broken on the issue tracker.
- **Browse and install modpacks**. A new Browse tab searches Modrinth's modpacks, renders their descriptions inside the launcher, and installs one in a click -- and you can import a `.mrpack` or a CurseForge zip, or start an empty pack from scratch.
- **A wardrobe for your skins**. A new Wardrobe keeps your skins as small 3D figures, applies one to SmartyCraft, picks a cape, or starts from the game's default set -- your character's look in one place.
- **The launcher follows your desktop**. It can track your system's light / dark scheme on its own and tune its theme to your wallpaper's brightness, with a new appearance studio gathering the background and look controls.
- **A boot screen and a recovery mode**. A quick boot screen shows while the launcher starts; if something goes wrong, hold Shift (or pass `--recovery`) to disable a misbehaving part or reset it -- no reinstall.
- **One consistent interface**. The whole UI moved onto a single design system -- surfaces, buttons, menus and settings sections share the same shapes, spacing and icons, and stay legible with or without a wallpaper.
- **Packs show what they're doing**. A pack card now carries a live launch state (preparing / downloading / running), and a partial import says which mods still need a manual download instead of looking like an empty pack.

## [2.3.4] - 2026-06-15

The customization release, consolidated. 2.3.4 makes the entire interface editable -- and editable surfaces now carry their own settings -- rebuilds the Profile around a live 3D render of your skin, ships an in-app update manager with channels and rollback, gives notifications a persistent home both in-app and on the desktop, teaches the UI to fit narrow windows, and bundles the launcher's own type. Underneath: SmartyCraft modpacks join their servers without shipping anything of SmartyCraft's, an installed pack relaunches offline, memory sizes itself, and a deep robustness and refactor pass keeps a corrupt file or a stray widget from taking the launcher down. It rolls up the 2.3.4-beta .. beta5 line and everything since.

### Highlights
- **Make the launcher yours**. Press Ctrl+E to edit. Drag, resize, restyle, and free-place every widget across the home, library, side rails, and the app shell itself, with per-widget glass backing and save / load / export of layout presets. Surfaces now carry their own settings too -- the left rail's selection style lives in its editor panel, not a global menu.
- **Your skin in 3D**. The Profile leads with a live, rotatable 3D render of your skin, drawn from scratch with no extra dependency, and sign-in lives inside the Profile, reachable while logged out.
- **An update manager with channels**. The "i" by the version opens a manager: pick Release / Beta / Alpha (plus Dev / Git source builds), update or roll back to a recent version, and install a desktop shortcut. The About screen also checks on its own every few minutes.
- **Notifications you can keep**. A placeable message-history widget groups repeats, swipes to dismiss, and mutes on do-not-disturb -- and, new this release, the launcher posts a real desktop notification when it slips into the tray so it does not read as a crash.
- **The launcher fits narrow windows**. Rails collapse by a swipe, the server list pages into pills, and the About screen stacks its columns instead of clipping.
- **SmartyCraft modpacks join their servers**. A pack from the mirror that targets a SmartyCraft server connects and joins, and other players' custom skins load -- without shipping anything of SmartyCraft's.
- **Offline relaunch**. An already-installed pack starts with the network off; a warm relaunch makes no network requests at all.
- **Adaptive memory**. A non-pinned instance sizes its heap from your real RAM and refines it over a few sessions; pin a value to opt one out.
- **The launcher's own type**. Google Sans Flex and JetBrains Mono ship inside the app, so the interface looks the same on every machine instead of borrowing the host's fonts.
- **A launcher that does not fall over**. A corrupt world or server file, a widget whose kind left the registry, or a crashed surface no longer takes the whole launcher down.

## [2.3.4-beta5] - 2026-06-09

A profile-and-updates release. The Profile is rebuilt around a live 3D
render of your skin, with sign-in moved inside it and reachable while
logged out. A new in-app update manager adds release channels, rollback,
a desktop-shortcut install, and -- for developers -- building the launcher
from source. Underneath: the launcher no longer dies on a corrupt world
file, auth is carved into its own modules, and the AppImage gains a
cross-distro release gate.

### Highlights
- **Your skin in 3D**. The Profile's account tab leads with a live, rotatable 3D render of your skin, drawn from scratch with no extra dependency.
- **Sign in from the Profile**. The login form lives in the Profile and is reachable while logged out; the cramped right-rail login is gone.
- **An update manager with channels**. The "i" by the version opens a manager: pick a channel (Release / Beta / Alpha, plus Dev / Git source builds), update or roll back to a recent version, and install a desktop shortcut.
- **Background update checks**. The About screen checks for updates on its own every few minutes and tints the running version by its channel.
- **A corrupt world or server file no longer crashes the launcher**. A malformed NBT length used to take the whole launcher down on scan.

## [2.3.4-beta4] - 2026-06-07

The SmartyCraft-pack release. A modpack that targets a SmartyCraft
server now connects and joins -- other players' skins included --
without shipping anything of SmartyCraft's. Alongside that: offline
relaunch of an installed pack, dependency-aware optional mods, a console
that no longer freezes under a log flood, and adaptive-memory fixes.

### Highlights
- **SmartyCraft modpacks join their servers**. A pack from the mirror that
  targets a SmartyCraft server now connects and joins, and other players'
  custom skins load.
- **Offline relaunch**. An already-installed pack starts with the network off;
  a warm relaunch makes no network requests at all.
- **Optional mods follow their dependencies**. Enabling an optional mod also
  enables the shared libraries it needs, and switching one mod in an
  interchangeable group (e.g. a recipe viewer) swaps the other out.
- **A console that keeps up**. A heavy mod-load log flood no longer freezes or
  crashes the launcher window.
- **Adaptive memory reads your real RAM**. The installed build now detects the
  host's RAM correctly, and adaptive sizing works under ZGC and Shenandoah.

## [2.3.4-beta3] - 2026-06-04

Matures the adaptive memory from 2.3.4-beta2 into a three-tier model
(Fixed / Automatic / Adaptive) and cleans up the release notes.

### Highlights
- **Automatic memory baseline**. A non-pinned instance now sizes its heap from
  your machine's RAM (a sane share, capped) instead of a fixed default, so it
  stops over-allocating on a small machine. The adaptive sizer refines this
  baseline over a few sessions.
- **Adaptive governs every instance**. The global Adaptive memory toggle now
  applies to every instance, not just freshly-created ones. Pin a specific RAM
  value to opt one out; turn the toggle off to keep the automatic baseline
  without learning.
- **See and set the mode**. The RAM selector shows an "Auto" chip with the heap
  it currently resolves to, and pack instances get their own Settings tab for RAM.

## [2.3.4-beta2] - 2026-06-03

Adds the experimental adaptive memory sizer on top of 2.3.4-beta.

### Highlights
- **Adaptive memory (experimental)**. New instances measure their real heap use
  while you play and right-size `-Xmx` over the next few launches, so a pack runs
  smoother without hand-tuning RAM. On by default under the experimental settings;
  pick a specific RAM value to opt that instance out.

## [2.3.4-beta] - 2026-06-03

The customization release. The launcher's whole interface becomes
editable: an in-app edit mode lets you rearrange, resize, and restyle
every widget -- including the app shell itself -- and save the result as
a preset. The UI also learns to recover: a crash reloads the shell
instead of leaving a dead window. Alongside that: pack browsing and
install from the mirror, a reworked console, multi-loader runtime
support, and Russian / English / German across the interface.

### Highlights
- **Make the launcher yours**. Press Ctrl+E to edit. Drag, resize, and
  rearrange every widget across the home, library, side rails, and the
  app shell itself. A free-placement Canvas mode, per-widget glass
  backing (corner / padding / opacity), and save / load / export of
  layout presets.
- **A UI that recovers instead of dying**. If the interface crashes, the
  launcher reloads its shell on the fly; a repeated crash falls back to a
  minimal quit-only safe screen rather than a frozen window.
- **Browse and install packs from the mirror**. A catalogue page with a
  pack detail view (Content / Files / Worlds), optional-mod toggles, and
  dependency-aware grouping.
- **A calmer console**. Quiet by default, themed to the active palette,
  and available as a file-backed Logs tab on each pack.
- **Smarty servers, without the spyware**. A Settings -> Smarty section
  swaps SmartyCraft's proprietary Smarty mod for an open-source helper:
  same network compatibility, none of the client-side surveillance. If no
  open replacement exists for a server's game version, the launch is
  blocked rather than quietly running the original mod.

## [2.3.3] - 2026-05-25

Visual customization release. Custom background gains real
animated-format support (GIF / APNG / animated WebP) with
playback controls. A new experimental Customization screen
exposes density, glass intensity, accent override, and a full
per-role color override matrix on top of the active theme.

### Highlights
- **Animated wallpapers**. Pick a GIF, APNG, or animated WebP as
  your custom background and it actually animates. Frame 0 shows
  immediately on cold load instead of grey while the remaining
  frames decode. New Animation speed slider (0.25 - 4x, live
  during playback) and Loop mode picker (Use codec / Loop forever
  / Play once -- the last one freezes on the last frame for
  intro-and-settle patterns).
- **Customization (experimental)**. New Settings entry exposes
  density scale (0.85 - 1.15x, all `.dp` values), glass density
  (0 - 100%, every glass surface in the launcher), accent color
  override (free hex), and a full 7-role color override matrix
  behind an experimental toggle.
- **Glass density reaches every glass surface**. Sidebar, right
  panel, dividers, every card and tile across every screen
  respect the slider, not just the few screens it was first
  wired into.
- **GlassCard finally honours palette.glassAlpha**. The Glass
  branch had been hardcoding `alpha = 0.7f` and ignoring the
  palette's own field (0.60 dark, 0.65 light). Now reads the
  palette correctly.

## [2.3.2] - 2026-05-24

Same-day patch on 2.3.1. Three user-facing bugs surfaced within
hours of the 2.3.1 release; this rolls them up.

### Highlights
- **Java 21 downloads work again** for users on CloudFlare WARP and
  similar VPNs. The launcher now adds a real-browser User-Agent on
  the JDK fetch and falls back to Adoptium / GitHub releases when
  BellSoft's CloudFlare CDN refuses the request. Affects launching
  Create and any other 1.21.x pack.
- **"Move data directory" button works** again on every platform.
  The release-build shrinker was culling FileKit internals reached
  only from that one call site; a `keep` rule restores the affected
  overload and a localized error line now surfaces on the rare
  picker failure instead of a silent dead button.
- **April Fools debug panel auto-scrolls into view** when unlocked
  by the 5-tap Diagnostics title gesture. Previously the panel did
  open but rendered below the visible scroll area on most window
  sizes, which read as "the click did nothing but jiggle the list".

## [2.3.1] - 2026-05-24

Maintenance release focused on the Windows 11 installer bug that
broke OneDrive users, plus a sweep of UI polish on the Style
variant infrastructure that landed in 2.3.0's wake.

### Highlights
- **Windows 11 installer no longer breaks under OneDrive.** New
  installs land in `%LocalAppData%\Nexira\Programs\` instead of the
  OneDrive-synced Roaming tree, so `jvm.dll` stays materialised on
  disk and the "Invalid Image" crash no longer triggers. Existing
  Roaming installs are uninstalled silently when you run this
  installer over them.
- **Style variant infrastructure.** Settings now offers Celestia
  (rounded, glassy, motion-rich) and Brut (sharp, flat, no glow,
  no motion) as live-switchable UI looks. No restart required.
- **Two-column Settings and Profile.** Vertical category navigation
  on the left, selected section's form on the right. Form state
  persists when you switch categories.
- **Portable build ships a README** inside the `Nexira\` folder
  explaining that `Nexira.exe`, `app\`, and `runtime\` must stay
  together. Bilingual (EN / RU). Heads off the very common "copy
  just the EXE to Desktop" mistake.

## [2.3.0] - 2026-05-20

Rebrand release. The launcher is now called **Nexira**; the underlying
service it targets (SMARTYcraft) is unchanged, and so is the wire
protocol, the auth flow, and the file-sync semantics. Existing Aura
data is preserved through a mandatory migration UI on first Nexira
launch.

### Highlights
- **Aura is now Nexira.** Window title, executable, install dir, data
  dir, AppStream id, .desktop entry, GitHub repo and docs URL all
  change. SmartyCraft compatibility is byte-identical to 2.2.16.
- **Mandatory data migration on first launch.** When Nexira detects an
  Aura-era data directory it shows a full-screen modal with size /
  file count and a single "Migrate now" button. The copy runs with a
  determinate progress bar; on completion the launcher asks for a
  restart. The old Aura folder is left in place as a backup -- delete
  manually once you've confirmed Nexira loads your settings.
- **2FA accounts now cleanly rejected.** SMARTYcraft's two-factor
  flow is not part of the documented protocol and was never working
  reliably here. Nexira surfaces the limitation up-front instead of
  failing at game launch.

## [2.2.16] - 2026-05-19

Bug-fix + size-cut release. The headline is a UI-freeze fix that bit
every user on every "Play" click — the tray library was making
blocking D-Bus calls on the EDT during launch state transitions,
holding up the whole window for seconds at a time. Alongside that,
the distribution size drops noticeably (~10% on AppImage / DMG,
similar on the Windows installer) thanks to a custom jlink + jpackage
pipeline that finally lands the flags (`--vm=server`, `--strip-debug`,
`--include-locales=en,ru,de`) that Compose Desktop's built-in
`nativeDistributions` block never exposed. Internal: the build
toolchain swaps from JetBrains Runtime to BellSoft Liberica, and the
packaging infrastructure moves into a `buildSrc/` convention plugin
so the AppImage shell script and the Windows / macOS jpackage path
share one configuration source.

### Highlights
- **No more freeze on Play click** — clicking "Play" used to lock the
  launcher window for several seconds while the system-tray library
  made blocking D-Bus calls on the UI thread. Tray status updates are
  now off the EDT entirely; the window stays responsive through the
  whole launch flow. Affects every Linux user under
  KDE / Hyprland / GNOME / Cinnamon.
- **Smaller download across every platform.** The custom jlink runtime
  drops the unused HotSpot VM variants (client + minimal, ~22 MB),
  trims three unused JDK modules (`java.sql`, `java.naming`,
  `java.net.http`), restricts locale data to en/ru/de, and strips
  debug info. Compared to 2.2.15: AppImage and DMG drop by ~10 MB,
  the Windows installer by a similar amount. Inner jlink compression
  intentionally not applied; outer LZMA (Inno Setup) and squashfs-zstd
  (AppImage) compress a raw runtime image more tightly than they can
  a pre-compressed one (measured locally: a zip-9 inner pass costs
  8 MB on the AppImage path and ~13 MB on the LZMA path).
- **/diag endpoints for puppet** (developer-facing) — the puppet HTTP
  control surface gains read-only diagnostic endpoints
  (`/diag/threads`, `/diag/jvm`, `/diag/actions`, `/diag/snapshot`)
  for automated profiling and freeze diagnosis. Off
  `Dispatchers.Swing` by design so they do not perturb what they
  measure. Available only in puppet builds (`-PauraPuppetPort=N`).

## [2.2.15] - 2026-05-18

Network plumbing + UI responsiveness release. The "Force proxy mode"
toggle from 2.2.13 finally takes effect across every smartycraft.ru
request, not just the auth handshake -- skins, news images and pack
syncs now honour the user's choice and react to it without a
relaunch. Several "the launcher froze when I clicked X" reports trace
back to native `Desktop.open` / `Desktop.browse` calls running on the
Compose UI thread; every such call now dispatches to a daemon thread
so a wedged `xdg-desktop-portal` D-Bus can no longer hold up the
window. The integrity walk that hashes every file in a modpack now
emits progress while it works, so a cold launch on a 1000-file pack
no longer looks frozen for tens of seconds. Plus an architectural
sweep -- `LauncherController` moves to the right module, the chaos
subsystem hides behind a CompositionLocal, several long-standing
god-files and singleton patterns get cleaned up.

### Highlights
- **"Force proxy mode" actually does what it says** -- pre-fix the
  toggle only affected the auth handshake. Skins, news images and
  pack-file downloads stayed pinned to the SOCKS proxy regardless of
  the setting, so users in networks where `proxy.smartycraft.ru:58613`
  is unreachable saw login work but everything else silently fail.
  Every smartycraft.ru request now reads the toggle freshly per call;
  flipping it in Settings takes effect on the next request without a
  restart.
- **News strip can retry after network recovery** -- the news feed
  used to fetch exactly once on startup; a single failure stuck it
  in the empty state for the rest of the session. The empty state
  now has a Retry button that bypasses the in-memory cache, and the
  feed re-fetches automatically on a force-proxy or SSL-bypass
  toggle.
- **Click handlers don't freeze the launcher anymore** -- `Desktop.open`
  and `Desktop.browse` (Open folder, View on GitHub, Report on GitHub,
  news links, register button, ...) now dispatch to a daemon thread.
  A stuck `xdg-desktop-portal` D-Bus or misconfigured `xdg-open`
  on Linux can no longer hold up the EDT.
- **Integrity walk shows progress** -- when the launcher hashes every
  file in a 1000-file modpack before deciding what to download, the
  progress bar now advances visibly through that phase instead of
  freezing at 20% for tens of seconds.
- **Custom upstream version pin** -- new opt-in field in Settings
  (Experimental section) lets users override the version string the
  launcher sends to the upstream handshake, in case the upstream pins
  a newer version before the next Aura release ships. Persisted across
  restarts; applied without one.

## [2.2.13] - 2026-05-15

Security, concurrency, and platform-completion release. The auto-updater
now refuses to install bytes it cannot integrity-verify against a manifest
hash. The mod-pack file sync gained a sample-existence sanity gate that
catches the case where the manifest cache says "synced" but the actual
files are gone (the bug behind the empty-classpath crash on cold launches).
Two-factor authentication finally works in the launcher itself instead of
locking out 2FA-enabled accounts. macOS Apple Silicon joins Linux and
Windows on the OS-keyring path. Conduit pillar — the network-layer
refactor — is feature-complete; the `Network.BASE_URL` constant is no
longer reached by production code.

### Highlights
- **TOTP 2FA login** — accounts with two-factor authentication enabled
  in SmartyCraft can now sign in directly from Aura. A 6-digit code
  prompt appears after the password step; wrong codes re-prompt
  inline; expired sessions surface a clear "log in again" message
  instead of getting stuck in a verify loop. Russian / English /
  German strings shipped.
- **Auto-update refuses unverified installers** — every released asset
  now requires a SHA-256 entry in `release-manifest.json` before the
  launcher will install it. The pre-fix path silently treated an empty
  hash as success, which would have driven arbitrary bytes through the
  updater if anyone had edited a release page out from under it. Older
  releases that pre-date the manifest convention require manual
  reinstall — the auto-updater will refuse them rather than guess.
- **Cold-launch reliability fixes** — three classes of "click Play,
  game dies" reports addressed: (a) the manifest cache no longer lies
  when the client directory has been wiped between syncs (e.g. after a
  data-dir move or manual `rm`); (b) the natives-folder validity gate
  now requires the actual `lwjgl` library, not just any `.so` file
  (jinput-only directories used to pass and crash the game with
  `UnsatisfiedLinkError`); (c) `mods/*.jar` files are spot-checked
  for ZIP integrity even when their MD5 matches, catching the rare
  corrupt-bytes-with-correct-hash case that NeoForge would otherwise
  surface as "invalid CEN header" mid-launch.
- **macOS keyring (Apple Silicon)** — the third platform on the OS
  keyring path, after Linux libsecret and Windows DPAPI. Passwords
  and access tokens land in the user's login Keychain via the modern
  `SecItem*` API (Project Panama bindings to Security.framework).
  Falls back to the per-machine AES-GCM file when Keychain isn't
  reachable, identical to the Linux/Windows flow.
- **macOS Intel as community-tier** — Apple Silicon stays tier-1 (built
  on every release tag); Intel macOS now ships asynchronously via a
  manual `workflow_dispatch` build and is named
  `*-x86_64-community.dmg` so the support shape is obvious from the
  filename. The README has a new "Platform support tiers" section
  spelling out what tier-1 vs community means.

## [2.2.12] - 2026-05-14

Security and platform-completion release. Passwords and login tokens now
live in your OS keyring instead of an AES-GCM file (Vault — Linux libsecret
and Windows Credential Manager wired up; macOS pending). The "accept SSL
warning" flow stops being all-or-nothing: each bypass is per-host and
expires. Bridge pillar gets the missing UI for moving the data directory
without env-var hackery. macOS finally ships proper dual-architecture
DMGs with a real app icon. Plus a continuous AppImage portability check
in CI to catch "works on my distro" regressions before users do.

### Highlights
- **OS keyring integration** (Vault): launcher credentials now persist
  to GNOME Keyring / KWallet via libsecret on Linux and to Credential
  Manager (DPAPI) on Windows. Falls back to a per-machine AES-GCM file
  if no keyring is reachable, so nothing breaks on minimal desktops or
  headless installs. Both the password and the access token are
  protected — previously only the password was. macOS keyring impl is
  the next chunk.
- **Per-host SSL bypass with expiry**: when you accept a certificate
  warning, the bypass is now scoped to that host and ends when you say
  it does — session-only by default, with optional 1 hour / 1 day /
  7 days. Previous behaviour granted "trust every HTTPS call this
  process makes" until the launcher restarted. Settings → Network lists
  every active bypass with a Revoke button.
- **Move data directory** without touching `AURA_DATA_DIR`. Settings →
  Data directory → pick a new location → "Quit now" or schedule for
  next launch. The picker uses your desktop's native dialog
  (xdg-desktop-portal on Linux, AppKit on macOS, Win32 on Windows)
  instead of the Swing JFileChooser that looked broken on Hyprland and
  several KDE themes.
- **macOS dual-architecture DMGs** — separate builds for Apple Silicon
  (`*-aarch64.dmg`) and Intel (`*-x86_64.dmg`). Auto-updater now reads
  `os.arch` and downloads the correct one; previously the first DMG
  asset wins, which on a dual-arch release produced a 50/50 wrong-arch
  install. Plus a proper `.icns` app icon — the default Compose K-folder
  placeholder is gone.
- **Daily AppImage portability check**: a CI matrix downloads the latest
  released AppImage on Fedora / Arch / Debian-stable containers and
  verifies the app actually starts. Catches glibc / GTK / Skiko-loader
  regressions on distros the maintainer doesn't run day-to-day.

## [2.2.11] - 2026-05-12

Infrastructure-heavy release focused on debuggability when something goes
wrong: a proper logging pipeline (Pulse), a one-click diagnostic bundle
(Beacon), the actual fix for the KDE/GNOME tray hover-title bug, and a
better unauthenticated dashboard state. Plus three audit-driven fixes
that catch regressions before users see them.

### Highlights
- **Centralised logging pipeline** (Pulse): launcher now writes
  structured rolling log files to the platform-correct data directory
  — `launcher.log`, `network.log`, `game.log` and `crash.log`, each
  with size + age caps. Game stdout/stderr persists automatically (no
  more "I forgot to save the console before the crash"). Crash forensics
  survive 30 days in `crash.log` even when active logs roll faster.
- **Per-launch tagging in logs**: every line carries
  `[sessionId/launchId]` — shipping a 200 MB log dump for support and
  needing only the last Play attempt? `grep launchId=abcd1234 *.log`
  slices to that one launch.
- **Token / password / UUID redaction** before any log line hits disk
  or the in-app console — screenshots and copy-pastes from the console
  for support are safe to share without manually scrubbing the
  `accessToken=...` lines.
- **One-click diagnostic bundle** (Beacon): Settings → Diagnostics →
  "Create diagnostic bundle" → ZIP with system info, the action history
  ring, all redacted log files, and every crash report — open the
  containing folder so you can attach the file to a support message
  in one motion.
- **"Report on GitHub" buttons** on the crash dialog and next to the
  diagnostic-bundle button — opens a browser at a pre-filled
  `github.com/issues/new` URL with the crash report (or a body asking
  you to drag-attach the bundle ZIP) already in the editor. Nothing
  leaves your machine until you review and click Submit on github.com;
  the launcher itself never POSTs anything. Designed as the principled
  alternative to telemetry — convenient for both sides without a
  phone-home codepath in the binary.
- **Action history ring buffer** behind the scenes: the last 64
  user/lifecycle events with timestamps. Replaces the old
  `lastAction = "..."` (one global string, only ever the most recent
  thing). Crash reports now include the full trail leading up to the
  crash, not just the last entry.
- **KDE/GNOME tray hover now actually says "Aura Launcher"** instead
  of "SystemTray". The previous tooltip-removal in 2.2.10 didn't fix
  the underlying cause — AppIndicator's hover text comes from the
  constructor argument to `SystemTray.get()`, not from `setTooltip()`.
- **Sign-in screen no longer shows a vacant spinning indicator**:
  when the launcher is waiting on user login, the main panel now
  shows an explicit "Sign in to see servers" message with a hint
  pointing at the right-side login form. Previously, both the brief
  startup-loading state AND the stable unauthenticated state rendered
  the same tiny spinner, making it look like servers were forever
  trying to load.

## [2.2.10] - 2026-05-12

UX polish chunk anchored on the new visual JVM Args Builder — a Compose
dialog for picking GC algorithm and tuning flags so users no longer
have to hand-type Aikar's recipe to get smooth modded MC. Plus the
usual round of stability fixes, a saner default heap size, full
Console-window localisation that was previously hardcoded English,
and a new gothic dark-red theme.

### Highlights
- **Visual JVM Args Builder** (experimental opt-in): pick GC (G1 / ZGC
  / Shenandoah / ParallelGC / SerialGC), tune G1 region size and pause
  targets via sliders, enable AppCDS or JFR profiling — all without
  memorising `-XX:+UnlockExperimentalVMOptions`. Six curated presets
  cover Aikar's flags (canonical modded MC), Heavy modded (GTNH-class),
  Vanilla G1 (stock baseline), ZGC and Shenandoah for huge heaps, plus
  ParallelGC throughput. Live preview at the bottom shows the composed
  arg string. Enable under Settings → Experimental features.
- **Auto-sync installed packs on launch** (experimental opt-in): the
  launcher quietly refreshes every server pack you've already installed
  at startup. Useful if you hop between multiple servers and want
  fresh state without clicking each one. Sequential to avoid bandwidth
  contention. Cheap when nothing changed — the 2.2.9 manifest cache
  short-circuits the integrity walk.
- **NeoForge `--fml.*` args auto-detect**: launcher now reads the
  required NeoForge / FML / NeoForm version values directly from the
  populated `libraries-{mc}/` directory and the universal jar's
  manifest. Removes the recurring "smrt-deco bumped, Aura's hardcoded
  version doesn't match, NeoForge fails to register the `neoforge`
  mod and every dependent mod shows `[MISSING]`" failure mode. Baked-
  in values stay as a safety-net fallback.
- **Default heap bumped 4 → 6 GB** for new per-server profiles: 4 GB
  was borderline tight for the SmartyCraft modpack class (50-70 mods).
  RamSelector still caps choices at 75 % of detected system RAM, so
  the default scales down gracefully on low-RAM machines.
- **Blood Rain theme**: first warm-dark gothic option in the theme
  picker. All accents stay inside the dark-red family (no cool
  counterpoint) for a "blood rain on a moonless night" mood. Sits
  opposite the existing cool-electric presets (Cyberpunk / Vaporwave
  / Synthwave / Neon Dreams).
- **Console window fully localised** (EN / RU / DE): window title,
  filter labels, action tooltips, search placeholder, jump-to-bottom
  button — all previously hardcoded English. Three i18n keys
  (`consoleTitle`, `consoleCopyAll`, `consoleClear`) had existed in
  `AppStrings` since an earlier refactor but were never wired to the
  screen; fixed alongside the new keys.
- **RAM custom-value field no longer clips its placeholder**: the
  `OutlinedTextField` had been forced to 48 dp height, below the
  Material3 default ~56 dp the placeholder layout assumes. The
  placeholder digit appeared to "fall through" the bottom border.
- **Server settings bottom buttons unified**: Open Folder, Reset
  Client, and Return to Spawn now all render in the same outlined
  Celestia style. Open Folder and Spawn Reset were previously
  `AprilFoolsButton` with a transparent-container hack that made them
  read as floating text instead of buttons.
- **Tray init race fix**: the close-request callback treats a close
  as "minimise" while the tray subsystem is still initialising.
  Previously, on systems where dorkbox/SystemTray takes up to a
  minute to fall back to the GTK status icon, the launcher could
  exit before the tray ever appeared — silently, with no error.
- **Offline launches now rebuild the classpath**: per-server
  `ManifestCache` persists the full manifest content alongside its
  hash, so `LauncherController`'s offline branch has the data it
  needs. Previously the cache stored only the hash and offline mode
  produced an empty classpath that failed with a confusing
  class-not-found error.

## [2.2.9] - 2026-05-10

Stability sweep — four user-visible reliability fixes that ride on the
infrastructure shipped in 2.2.8. Targeted at the failure classes observed
in production logs: mid-stream HTTP/2 resets on the SOCKS-proxied
SMARTYcraft channel, downloads restarting from byte 0 on every flake,
duplicate auth requests on the dashboard → Play flow, and the
single-instance gate failing to actually raise the existing window on
KDE / Hyprland / GNOME.

### Highlights
- **Cold-start much faster after a clean session**: when the server
  manifest hasn't changed since the last successful sync (TTL 7 days),
  the launcher skips the per-file MD5 integrity walk. On a 1000-file
  modpack this collapses multi-second checks into a single hash compare.
- **Orphan files now actually leave**: when the upstream modpack
  removes a mod, the corresponding local file is pruned on next sync
  (was: lingered forever, often causing mismatch crashes on join).
- **User-extendable protected-paths list**: drop a mod into
  `dataDir/protected-paths.json` and the launcher will never overwrite
  configs under that directory, even when the manifest says they're
  stale. Defaults shipped with the file on first run.
- **SMARTYcraft channel pinned to HTTP/1.1**: h2 multiplexing over the
  upstream SOCKS proxy was dropping mid-stream on long bodies. 1.1 with
  parallel connections trades multiplexing for resilience. Direct channel
  (GitHub releases, BellSoft JDKs, Maven Central) is unaffected.
- **Auth and downloads now retry on transient resets** (3 attempts, 1 s /
  3 s / 9 s backoff). Auth-rejection responses and SSL cert errors are
  explicitly *not* retried — those need user attention, not a silent loop.
- **Downloads resume via `Range:`** instead of restarting from byte 0.
  A 100 MB asset that drops at 70 % now costs seconds to recover instead
  of restarting the whole transfer.
- **Per-server session cache** in `AuthService`: dashboard list refresh
  and the actual server-launch auth used to fire two back-to-back logins
  for the same server. The second one now returns the 30-second-cached
  session without hitting the network — fewer requests, fewer chances to
  trip the upstream's "sessions don't dedup" race.
- **Single-instance gate raises the existing window**: second-launch
  attempts previously only flipped `visible = true`, leaving the window
  minimised or buried under other windows on KDE / Hyprland / GNOME.
  Now un-minimises and pulses `isAlwaysOnTop` to force a true raise.
  Lock file also stores the holder PID for diagnostics
  (`cat ~/.local/share/aura-launcher/.lock`).

## [2.2.8] - 2026-05-10

Update Channels chunk — gives the launcher two new tools for surviving the
upstream cadence: a server-controlled mandatory-update floor (so the launcher
refuses to start when the protocol breaks compat with installed builds), and
an opt-in pre-release channel (so RC builds reach users before the next
stable cut). Both gated by a master "Experimental features" toggle. Shipped
as a non-prerelease so existing 2.2.7-rc3 users actually receive it — older
launchers ignore prereleases by GitHub API contract.

### Highlights
- **Mandatory updates**: launcher refuses to start when the installed version
  drops below `mandatory_min_version` published in `meta/update-channel.json`.
  No new server infra — the file lives on the `stable` branch and is updated
  via PR. Triggers a non-dismissable dialog with "Install" or "Quit".
- **Pre-release update channel**: opt in to receive RC and beta builds before
  the next stable. Currently ON by default while the upstream protocol is a
  moving target; expected to flip to OFF once cadence stabilises.
- **Experimental features master toggle** in Settings — gates both knobs
  above with a single switch for users who want a calm upgrade story.
- **Near-real-time mandatory rollouts**: a long-running launcher session
  polls `update-channel.json` every 5 minutes (cheap, no GitHub API quota),
  so when an emergency upgrade is published the user sees the blocking
  dialog within ~5 minutes — no need to restart the launcher to pick it up.
  Routine release checks stay on the existing 12 h cadence.
- Strict version comparison in the update flow: `1.3.0 > 1.3.0-rc3`,
  `rc1 < rc2 < rc3`, `alpha < beta < rc`. Without this the prerelease channel
  would consider RC bumps within the same base "the same version".

## [2.2.7-rc3] - 2026-05-10

Release candidate for [2.2.7], superseding rc2 with the freshly-rotated
upstream version pin (smrt-deco 3.6.5, pushed 2026-05-10) and a runtime
knob to ride out the *next* upstream rotation without waiting for a
launcher release. CI internals also got a couple of paper-cut fixes —
metainfo injection now uses `xmlstarlet` instead of regex-on-XML, and
the AppImage assembly bash moved from inline yaml into a shell script.

### Highlights
- Mimicked launcher version bumped to **SMARTYcraft 3.6.5** (rc2 was 3.6.4).
  No protocol bytes changed beyond the version string; proxy creds, AES
  params and salt are all unchanged.
- New **experimental override** for the mimicked version: pass
  `-Dsmrt.mimic.version=X.Y.Z` on the JVM command line to claim a different
  launcher version without rebuilding. Useful when upstream rotates the
  pin and a launcher update has not shipped yet.

## [2.2.7-rc2] - 2026-05-07

Release candidate for [2.2.7]. Same code; canary tag for catching install
regressions on Windows / macOS / Linux before the public bump. (rc1 failed
on Inno Setup `VersionInfoVersion` strict-version validation; fixed by
stripping the pre-release suffix in setup.iss the same way build.gradle.kts
already does for Compose's `packageVersion`.)

### Highlights
- **Required upgrade** once promoted: SMARTYcraft 3.6.4 protocol sync, plus a
  new direct HTTP channel that keeps auto-update alive when the upstream
  proxy is unreachable. See [2.2.7] below for the full notes.

## [2.2.7] - 2026-05-07

### Highlights
- **Required upgrade**: SMARTYcraft 3.6.5 protocol sync — proxy credentials
  rotated upstream, so anything older than this build cannot authenticate.
- Auto-updater and JDK/natives downloads now bypass the SMARTYcraft proxy,
  so the launcher can still update itself when the upstream is unreachable.
- Window icon and WM_CLASS render correctly on KDE Plasma, Hyprland and
  GNOME — workspace overviews show the proper hi-res launcher icon instead
  of a generic "broken file" glyph, on every JDK vendor.
- Per-OS data directory with automatic migration from `~/.aura`; relocate
  via the `AURA_DATA_DIR` env var.
- Update dialog reads a tidy "What's new" summary from a published
  `release-manifest.json` instead of scraping the raw changelog body.
