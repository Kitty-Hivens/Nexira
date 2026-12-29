---
title: "Writing an API"
description: What an API is here, what answers it, what goes into one and what never does.
---

A part of the launcher that another part reads, or that somebody else could answer, is reached through an API: an artifact that says what there is and does none of it. This page is about writing one. What a module declares to use one is on [Writing a widget module](../widgets/#other-modules-apis).

## Three kinds of artifact

| Kind          | What it holds                                                                 | What it depends on                  | Example                                  |
|---------------|-------------------------------------------------------------------------------|-------------------------------------|------------------------------------------|
| API           | Interfaces, the plain values they speak in, keys, and functions of the values | Other APIs, and the kernel's        | `opener-api`, `news-api`, `accounts-api` |
| Provider      | One answer to an API                                                          | The API, and whatever it works with | `opener-sdl`, `accounts-microsoft`       |
| Any other one | Work of its own, reached by its keys or by its own API                        | The APIs it reads                   | `accounts`, `news-feed`, `rails`         |

A provider names no other provider. An application is an assembly: a list of the parts it is made of, and the one place that names a provider.

## The smallest one

`opener-api` hands an address to the system. It is one interface:

```kotlin
interface Opener {
    fun open(url: String)
    val opensFiles: Boolean get() = true
    fun open(path: Path): Unit = open(path.toUri().toString())

    companion object {
        /** The provider on the class path, or null where the assembly brings none. */
        val found: Opener? by lazy {
            ServiceLoader.load(Opener::class.java, Opener::class.java.classLoader).firstOrNull()
        }
    }
}
```

`opener-sdl` answers it on a desktop with one class, `opener-android` on a phone with another, and each names its class in `META-INF/services/dev.hivens.opener.api.Opener`. Neither knows the other. The assembly takes one:

```kotlin
runtimeOnly(project(":host:opener-sdl"))
```

`runtimeOnly` is the whole of it: the provider is there when the program runs, and no line of the application can name it. A caller writes `Opener.found?.open(url)` and compiles against the API.

A third system is a third artifact and a line in an assembly. Nothing else changes, and that is the test of an API.

## Who makes a provider

There are two ways, and a provider is made by reflection in no third place.

- **One answer for the program**, as the opener is: the companion of the interface finds it with `ServiceLoader`. `found` is null where the assembly brings none, or throws where nothing works without it.
- **Many answers side by side**, as news channels, pack sources and sign-in providers are: each is a contribution (`ModuleContribution`) of a module. The modules compiled in are made from the class names in `META-INF/nexira/compiled-module` by `:artifacts:declared-modules`, which every application takes, and those of a jar from its `META-INF/services`. The module that takes a kind of contribution is handed them all, as they come and go, by `TakenContributions`, and opens each with the services its own module may see.

Everything past that is an ordinary call. A class looked up by its name anywhere else is a dependency the build cannot see.

## What goes into an API

- An interface somebody else answers, with what it promises: what happens where there is no answer, what it throws, whether it may take long.
- The values it speaks in: data classes and enums, which hold no reference to anything that works.
- Keys, where widgets read it.
- Functions of those values that every reader would otherwise write alike, the uuid the game makes of a name say.
- The object with its id and version.

## What never does

- **Work.** A class that keeps, asks, retries or caches belongs to the module that does it, however many would like to call it. `accounts-api` has no store in it.
- **A default that names somebody.** No "SmartyCraft unless told otherwise": where nobody is named, there is nobody.
- **A name, an address, a file or a status of one provider.** What one service calls a clan is that service's. What only one has gets an API of its own, which a screen uses where it is there, as `smartycraft-api` is.
- **A sentence for a person.** An API says a fact, a code or a flag, and whoever draws says it in the person's language. The text of an exception is for the log.
- **Help for writing a provider.** It is a library beside the API, as `authlib-redirect` is, or the provider's own where one uses it.

Ask of every name in it: **would a third provider need it?** Where the answer is that only one does, it is that one's. Then try it: take every provider out of an assembly, put in one the API's author never heard of, and look at what else had to change.

## One API for one thing

Two readers with two needs are two APIs. The accounts have three:

| API                        | Who reads it                                                       |
|----------------------------|--------------------------------------------------------------------|
| `nexira.accounts`          | Whoever shows who is signed in. It carries no secret.              |
| `nexira.accounts.provider` | Whoever brings the accounts of a service. A session has its token. |
| `nexira.accounts.sessions` | Whoever starts a game.                                             |

In one artifact, a widget that shows a name would compile against tokens.

## Who is handed a service

A module's service is offered to every module that depends on it, by its id or an API it provides. Where that is too many, the declaration says who:

```kotlin
keys.service(ScopeLevel.App, Offer.Owner) { context -> Tokens(context.services.get()) }
```

| Offer              | Who finds it                                                |
|--------------------|-------------------------------------------------------------|
| `Offer.Dependents` | The modules that depend on this one. The default            |
| `Offer.Owner`      | This module alone                                           |
| `Offer.Under(api)` | The modules that declare that API, a gate of the host's say |
| `Offer.Everyone`   | Every module and every widget                               |

A service that holds a secret is `Owner`. This is what the launcher hands out and no sandbox: a jar runs in the launcher's own process, see [what the launcher does not do](../widgets/#what-the-launcher-does-not-do).

## Its version

An API has an id and a `major.minor` version. A minor step only adds. A major step removes or changes something, and a module built against another major is refused.

```kotlin
object ExampleApi {
    const val ID: String = "nexira.example"
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
```

A new API, or a step of one, is all of this:

1. the constant in the API object
2. the `nexira.<x>Api` line of `gradle.properties`, which module builds stamp their manifests from
3. the test that holds the two equal
4. `./gradlew updateKotlinAbi`, and then `./gradlew checkKotlinAbi` as a call of its own
5. the module that answers it names it in `provides`, and every module whose classes name it in `requires` or `uses`, at the version: `ModuleRequirementsTest` holds the two together
6. the README of the artifact, the table on [Writing a widget module](../widgets/#other-modules-apis) and [Architecture](../architecture/), in both languages

A method with a body added to an interface is a minor step, since who answers it goes on compiling. One without a body is a major step.

## What the build checks

Little of this. The root build fails where a provider of the host layer depends on another, and where anything but an assembly depends on an application. The dumps of `checkKotlinAbi` show that a published shape changed. That an API does no work and names nobody is seen by whoever reads it, so an API is written to be read: in as few files as it has subjects, from what a provider answers first to the values below it.
