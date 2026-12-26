# Contributing to Nexira

PRs and forks are welcome. Code is GPL-3.0 — take it and do whatever.

---

## ── Branch model ──

```
dev  →  (PR + tests + Lint)  →  stable
```

All changes go through PRs against `dev`. Direct pushes to `stable` are not allowed.  
Releases are tagged from `stable` via `build_release.yml`.

## ── Changelog ──

Two files, two audiences, and they are not two depths of the same text.

`CHANGELOG.md` is the engineering log. Name the classes, the files and the
mechanism, and the reason behind the change. A contributor reads it, and
nobody else has to.

`CHANGELOG_EN.md` is what the release means for the person using the launcher,
written in their terms: what changed on screen, what stopped going wrong, what
the launcher now refuses to do. `CHANGELOG_RU.md` and `CHANGELOG_DE.md` are
its translations. An entry can matter in one file and be invisible in the
other, in either direction. Keep the version headers and dates identical so an
entry can be matched across.

CI reads `CHANGELOG_EN.md` for the release page's "What's New" and freezes a
copy into `release-manifest.json`. The launcher prefers the reader's own
language read live off `stable`, so a note fixed after a release still reaches
them. `CHANGELOG.md` becomes the release page's "What's Changed". A release
with no player notes falls back to showing the engineering log in the update
dialog.

## ── Commit style ──

Scoped, minimal commits. No squash-merging noise.

```
fix(tray): catch Throwable instead of Exception in TrayManager.init
feat(update): add isCritical flag detection from release title
chore(deps): pin JNA to 5.18.1 on Windows
```

## ── AI tools ──

Use them if they help you. What you send is your work all the same: read it, run
it, and be ready to answer for every line of it.

- You are the author of your commits. No tool is named as an author or a
  co-author, so no `Co-Authored-By` for a model. Some tools add it by
  themselves, so look at `git log` before you push.
- No "Generated with" line and no link to a session, in a commit or in the
  description of a PR. Say what changed and why.
- The files of the tools (`CLAUDE.md`, `AGENTS.md`, `.cursor/` and the like) stay
  out of the repository. `.gitignore` lists them.

## ── Code quality ──

Every PR runs Android Lint over every module (`lint.yml`), on the Android and the
desktop targets alike. Warnings fail it as errors do, and its findings are marked on
the lines of the PR. Run it locally with `./gradlew lint :apps:android-app:lintRelease`.
The checks the project turns off are in `lint.xml`, each with its reason.

## ── Testing ──

```bash
./gradlew :engine:client-core:test :engine:client-launcher:test
```

Each module keeps its tests beside its sources, in `src/test/` for a plain JVM
module and `src/jvmTest/` (or `src/desktopTest/` for app) for a
multiplatform one: `engine/client-launcher/src/jvmTest/` holds `GameCommandBuilderTest`,
`modules/update/src/jvmTest/` the launcher's own update. The full list the pull requests
run is in `.github/workflows/tests.yml`.

Shared test fixtures are in the `client-core-testing` module.

After cloning, install the pre-push hook so failing tests block your push
before they hit CI:

```bash
./scripts/install-hooks.sh
```

Symlinks `hooks/pre-push` into `.git/hooks/pre-push`; future updates to the
hook script reach you automatically. Bypass with `git push --no-verify` if
you really need to push WIP, but please don't make a habit of it.

## ── Module structure ──

The launcher is modules, not a handful of folders: what a module is and where
every part sits are on the
[Architecture](https://kitty-hivens.github.io/Nexira/dev/architecture/) page.
A module names what it does not run without and what it makes use of, the
loader resolves that, and the compile graph is Gradle's. The root
`build.gradle.kts` fails the build where the app or the slowed launcher depends
on more than their lists name, where a provider of the host layer depends on
another, and where anything but an assembly depends on an application. It checks
nothing else: that a module depends on an API and not on who answers it, and
that an API does no work, is for whoever writes and reads the change to see.

## ── Changing an API ──

An `*-api` carries what others compile against: data, keys, pure functions, and
the interfaces another module answers, `Opener` or `AuthProvider` say. It never
carries an answer to one, nor a service that does work: those are a module's,
found by whoever reads the API and named by the assembly alone. A provider's own
vocabulary does not cross into shared ground either, so what one source calls a
clan stays with that source and only the capability crosses. A sentence for a
person does not either: an API says the fact, and who draws says it in words.

Ask of every name in it whether a third provider would need it.
[Writing an API](docs/src/content/docs/dev/apis.md) has the whole of it, with the
smallest API here as the example.

A minor step only adds. A major step removes or changes something, and a module
built against another major is refused.

Every change to a published API does all of this, in this order:

1. the version constant in the API object
2. the `nexira.<x>Api` line the build reads
3. the version test, so the two cannot drift
4. `./gradlew updateKotlinAbi`, then `./gradlew checkKotlinAbi` as a **separate**
   call, since one invocation does not see the dump the other wrote
5. **the documentation.** An API change that leaves the docs describing the old
   shape is not finished. The page that describes the part, and the
   [Architecture](docs/src/content/docs/dev/architecture.md) page where it names
   the API, are both in this repository and both in two languages, so they ship
   with the change rather than after it.

## ── Stack ──

Kotlin · Compose Multiplatform · Ktor · Skiko · libtray · Logback

## ── Platform notes ──

- **Windows**: native tray icon goes through `libtray` (in-house pure-Panama replacement for dorkbox/SystemTray, github.com/Kitty-Hivens/libtray). The previous JNA-pin requirement (`5.18.1` in app, `6.1.6` globally via `resolutionStrategy`) was a dorkbox 4.4 hardcoded version check; both pins have been dropped along with the dorkbox dependency.
- **Linux**: AppImage is assembled manually in CI (`build_release.yml`), not via Compose packaging.
- **macOS**: DMG via `:apps:legacy-app:packageReleaseDmg`.

---

## ── License ──

By contributing, you agree that your work will be licensed under [GPL-3.0-or-later](LICENSE).
