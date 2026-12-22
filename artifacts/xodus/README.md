# xodus

How the launcher opens a [Xodus](https://github.com/JetBrains/xodus) database: one configuration for every environment in the process.

## Using it

```kotlin
dependencies {
    implementation(project(":artifacts:xodus"))
}
```

```kotlin
val env = Environments.newInstance(dir.toFile(), xodusConfig())
```

## What to know

- **Open every environment from `xodusConfig()`.** Xodus keeps one page cache per process, and the first environment opened sets its size. An environment opened from a configuration of its own decides the cache for every other one.
- **The cache is bounded at `XODUS_CACHE_BYTES`, 32 MiB.** Unbounded it takes half of the maximum heap, which on Linux the launcher does not cap.
- **Management is off.** Xodus would register a JMX bean nothing reads, and a class path shrinker that strips its interface makes that registration throw.

## Who uses it

The pack registry and the launcher's disk caches.
