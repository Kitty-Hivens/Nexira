---
title: What a module is
description: The one idea the rest of Nexira is built on, and what a module of your own has to say about itself.
---

The launcher is empty by default. What it draws, what it can install, how it looks and how it signs in are modules, and an assembly is what gathers some of them into an application. The launcher you download is one such assembly. Yours can be another.

A module is **one artifact that says what it is**. Not a folder, not a class the launcher knows about, not a line somebody adds to a list inside the launcher. A jar in the modules folder and a part compiled into the launcher are modules in the same sense and have the same rights, and the launcher cannot tell which is which once they are loaded.

## What it says about itself

A jar you drop into the modules folder declares itself in its **jar manifest**, which is a file your build already writes:

```kotlin
tasks.jar {
    manifest {
        attributes(
            "Nexira-Widget-Api" to "10",
            "Nexira-Module-Id" to "clock",
            "Nexira-Module-Name" to "Clock",
            "Nexira-Module-Version" to "1.0",
            "Nexira-Module-Requires" to "nexira.i18n=2.0",
            "Nexira-Module-Uses" to "nexira.notices=3.0",
        )
    }
}
```

| Attribute                    | What it means                                                                                                                                                        |
|------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `Nexira-Widget-Api`          | the widget kernel this was compiled against, one exact number. See below.                                                                                            |
| `Nexira-Module-Id`           | lower case letters, digits, dots and dashes. Stable across versions, because everything that names this module names it by this, saved interface documents included. |
| `Nexira-Module-Name`         | what a user is shown. A key into the module's own words, so it can be translated                                                                                   |
| `Nexira-Module-Version`      | this module's own version, with which it offers itself by its id                                                                                                     |
| `Nexira-Module-Requires`     | what it does not run without, as `id=major.minor` entries separated by commas                                                                                        |
| `Nexira-Module-Uses`         | what it takes where it is there and does without where it is not, in the same form                                                                                   |
| `Nexira-Module-Provides`     | APIs of its own, for other modules to compile against                                                                                                                |
| `Nexira-Module-Api-Packages` | which packages each of those APIs lives in, without which no jar could use it                                                                                        |

Nothing in reading that throws. A manifest that does not parse is a module that does not load, with a reason that can be shown to whoever installed it, which is a different thing from a launcher that will not start.

:::note[A second form, for the layer under the launcher]
The window host, the drawing, the input and the rest of the layer the launcher stands on are modules too, and they declare themselves in a plain `META-INF/nexira-module.properties` with the same fields in lower case, written by the `nexira.module` Gradle plugin. The build and the loader share one formatter there, so a build cannot write a manifest the loader cannot read. You will meet that form if you work on the launcher itself rather than extend it.
:::

## Requires, uses and provides

The vocabulary is a Linux distribution's, because the problem is the same one. `provides` is a name somebody else can ask for. `requires` is what must be there. `uses` is the soft form: taken where it is there, done without where it is not, which is what stops an optional integration from dictating what must load.

A **contract** is just a name. A **provider** is a module that provides it. The loader binds one to the other, and nothing in the launcher decides which provider wins by knowing its class.

One name cannot be in both `requires` and `uses`, since the two cannot both be true of it.

:::note[A module waits rather than fails]
A module whose requirements are not met is not an error. It waits, with the reason recorded, and comes up if what it needs turns up. A cycle is refused outright, because nothing in it could ever start.
:::

## Versions, and what refuses what

Every name is asked for at a version, written `major.minor`.

- **A minor step only adds**: a key, a field with a default, a value of a choice a reader treats as unknown. A module built against an older minor of the same major still finds everything it uses, so it loads.
- **A major step removes or changes something.** A module built against another major is refused.
- A module built against a **newer minor than the one present** is refused too, because it may use something this version does not have.

So `Nexira-Module-Requires: nexira.i18n=2.0` runs against 2.0 and 2.3, and is refused by 1.9 and by 3.0.

The widget kernel's own number is separate and is one exact figure, `Nexira-Widget-Api`, today **10**. It says whether a compiled widget can link against the Compose runtime at all, which is not a question with a minor step in it: a module built against another number is refused outright rather than found out on a frame.

## What a module can bring

A module does not declare "I am a widget module" or "I am a theme". It carries **contributions**, each of a kind, and a kind is read by whoever takes it. The widget kernel takes the widgets a module brings and the keys it answers. The look manager takes an axis, a provider or a pack. The catalogue takes a source of packs. The launch takes a mod loader.

That is why the list of what a module can be is not fixed anywhere: **a module's API can declare a kind of its own**, and from then on other modules can contribute to it without anything in the launcher knowing. Your module can be the thing other people extend.

What ships today, as examples of the same mechanism:

| Kind                     | Taken by          | What it is                                                 |
|--------------------------|-------------------|------------------------------------------------------------|
| a widget                 | the widget kernel | something drawn in a slot of the interface document        |
| a page                   | the pages module  | a destination with its own screen id                       |
| a source of packs        | the catalogue     | what it lists, a pack's page, its builds, and its installs |
| a mod loader             | the launch        | a family of loaders, with what reads its upstream          |
| an axis of the look      | the look manager  | colour, motion, shape and the rest                         |
| a provider of an axis    | the look manager  | one answer to one axis                                     |
| a background             | the backgrounds   | a wallpaper source a module brings                         |
| a language               | the language      | words for a tag, which a user can override                 |
| a style of a pack's page | the pack page     | how the page of an installed pack is drawn                 |

## What a module is handed

Through its own contract: its words, its settings domain, the files it keeps under the data directory, and what the host offers every module alike.

That is what it is *handed*. What it can *see* is everything, because a module compiled into the launcher sits on the launcher's own class path and reads every class there, and a jar shown less than that would be a second class of citizen in a scheme whose rule is that every module has the same rights. So the discipline is the declaration, not a wall: compile against the APIs you name, and the launcher's own copy of a class answers first, every time, which is what stops a module bringing a second Compose or a second Kotlin standard library into the process.

What a module reads of **another** module follows what it declared. A widget reads nothing of the graph at all, only keys.

## Where the jars go

Under the data directory, in `widgets`:

| System  | Path                                           |
|---------|------------------------------------------------|
| Windows | `%LOCALAPPDATA%\Nexira\widgets`                |
| macOS   | `~/Library/Application Support/Nexira/widgets` |
| Linux   | `~/.local/share/nexira/widgets`                |

They are read once, at startup. The player-facing side of this, including how to tell whether a module loaded and why one was refused, is on [Modules you add](/Nexira/widgets/).

:::caution[A module is not sandboxed]
It is ordinary code with the same access to the machine as the launcher itself. Nexira does not restrict what a module may do, and nobody should install one the way they would install a wallpaper.

In other words, in theory, a module could be a regular virus. Please check the modules.
:::

## Next

- **Using a module**, in the sidebar: how to use each part that has a README, with no need to know how it is made. The page is that README, so it is read the same on GitHub.
- [Writing a widget module](/Nexira/dev/widgets/), which is the shortest path from nothing to something on screen.
- [The look, axis by axis](/Nexira/look/), if what you want to change is how the launcher is drawn rather than what it draws.
- [Architecture](/Nexira/dev/architecture/), if you want the whole tree and the state every part of it is in.
