---
title: The look, axis by axis
description: How Nexira is drawn, how to answer one part of it without touching the rest, and how a pack ties the answers together.
---

How the launcher looks is not one setting and not one theme file. It is split into **axes**, each a module of its own, and a module can add one. Colour is an axis. So are motion, shape, stroke, surface, timing, feedback, type, icon, cursor and sound.

That split is the point. Somebody who wants rounder corners should not have to ship a colour scheme, and somebody who wants their own palette should not be dragged into deciding how long a tooltip waits.

## The three parts

| Part           | What it is                                                                                 |
|----------------|--------------------------------------------------------------------------------------------|
| **an axis**    | a question, published as its own API: what a widget may ask of colour, of motion, of shape |
| **a provider** | one answer to one axis, belonging to a **family** by name                                  |
| **a pack**     | a family named per axis, which is what a person actually picks                             |

A widget asks the axis, never a provider. The launcher's own design system reads the axes and knows no theme, and `look/manager` picks a provider per axis and knows no axis.

## What a widget asks

A widget asks by **role**, which is what it is doing, not by value. There is no place to write a hex colour or a number of milliseconds into a widget.

- colour by what the thing means, not by the colour it should be
- motion by what is moving and why
- shape by what the corner belongs to
- type by what the text is, never by a size
- cursor by what the pointer is doing there, which a provider may decline to answer
- timing by what a tooltip is for

Every axis ships base answers of its own, used when no provider is chosen for it: colourless and dark, square corners, hairline strokes, flat planes, Compose's own families. **A launcher with no look modules at all still draws.**

## Writing a provider

A provider answers one axis for one family. It implements `LookProvider<A>` for that axis's answers and contributes it:

```kotlin
object DuskColour : LookProvider<ColourAnswers> {
    override val axis: String = Colour.id
    override val family: String = "dusk"
    override val contract = ColourApi.VERSION
    override val label: String = "dusk.colour.provider"

    override fun open(context: LookContext): LookAnswers<ColourAnswers> = ...
}
```

Then declare it from your module and require that axis:

```kotlin
object DuskModule : CompiledModule {
    override val id: String = "com.example.dusk"
    override val name: String = "dusk.name"
    override val requires = mapOf(LookApi.ID to LookApi.VERSION, ColourApi.ID to ColourApi.VERSION)
    override val contributions = listOf(DuskColour)
}
```

Four things the manager promises, which are worth knowing before you write one:

- **Only the chosen providers are opened.** A provider the person has switched away from is closed. Yours costs nothing while nobody has picked it.
- **It is opened by a worker of the manager's own, never on the drawing thread.** You may read a file.
- **A provider that fails costs only itself**, a cancellation included. The axis falls back to its base answers and everything else carries on.
- **Your settings are yours.** The manager knows none of them. An axis's answers are provided under that axis's own composition local, which the axis does not choose, so no module can reach the locals the host provides.

## Writing a pack

A pack names a family per axis, by name, and knows neither a provider nor an axis:

```kotlin
object DuskPack : LookPack {
    override val id: String = "dusk"
    override val label: String = "dusk.pack"
    override val providers: Map<String, String> = mapOf(
        "colour" to "dusk",
        "surface" to "dusk",
        "motion" to "nx",
    )
}
```

An axis your pack does not name draws the default pack's family, and failing that the axis's base answers. So a pack that only wants to change the colours names one axis and leaves the rest alone.

The default pack is `nexira`: the nx family on every axis but two: the corners are the `rounded` ones, and the icons are Google's Material Symbols Rounded. Only a module compiled into the launcher may bring the default pack.

## Where a person's choice lives

Per axis, in the look's own settings domain, resolved in this order:

1. the family the person chose for that axis by hand
2. the family their chosen pack names for it
3. the family the default pack names for it
4. the axis's base answers

A subtree can ask for the look a person would have if they chose another, which is how a preview of a pack is drawn without applying it.

The size of the interface is kept beside it, as `LookChoice.scale` in percent, and is no axis: a widget measures in dp and sp and has nothing to ask. A subtree is drawn at the size of the window around it.

## Themes are a provider's business, not an axis

Worth saying plainly, because it reads backwards the first time: **colour is the axis, and themes are one provider's idea.** The themes module is the nx answer to the colour axis. It owns the library of themes, which one is in use, whether it is dark, and whether the person, the system or the wallpaper's brightness decides that.

So a provider of colour that has no concept of a theme is perfectly ordinary, and the design system cannot tell the difference.

## Adding an axis of your own

Publish an API with the question and the answers, declare `LookAxis` for it, and contribute that. From then on any module can answer your axis, a pack can name a family for it, and the manager will pick one without knowing what your axis is about. Nothing in the launcher is edited to make room.

## Next

- [What a module is](/Nexira/modules/), for the manifest, the versions and what else a module can bring.
- [Writing a widget module](/Nexira/dev/widgets/), for a widget that reads these axes.
- [Words of your own](/Nexira/translations/), since a provider shows its label and its settings in words, and words are translated the same way everywhere.
