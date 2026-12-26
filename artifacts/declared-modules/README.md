# declared-modules

The modules an application was built with, read off the class path and made. The one place a module compiled in is made by its name.

## Using it

```kotlin
dependencies {
    implementation(project(":artifacts:declared-modules"))
}
```

```kotlin
val modules = DeclaredModules.of()
```

A module is in the list by being on the class path: it names its `CompiledModule` object in `META-INF/nexira/compiled-module`. An application that wants another set is another build, and one that takes only some filters the list by what they contribute.

## What to know

- **They come by their ids**, since a class path promises no order.
- **One that is declared and cannot be made stops the start**, by its name.
- **What is made is made once.** Each is an `object`, so asking twice gives the same ones.
