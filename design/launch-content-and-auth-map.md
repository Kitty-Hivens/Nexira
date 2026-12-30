# Launch: who decides what, and where

Covers a pack's launch, the content sweep and the sign-in, because the three
interact and the interaction is not obvious from any single file.

`launchPackInstance` is the one entry. It funnels into `launchInternal`, which
owns the abort token, the MDC, the spawn and the exit handling.

## Pack launch, in order

```
launchPackInstance(session shown, instance)
  |
  +-- resolveOrFetchManifest            manifest snapshot + instance write-back
  +-- clientDir exists?                 no -> LaunchError.OfflineNoClient
  |
  +-- serverBound = manifestSnapshot.authRequirement != null
  |     NOTE: the pack's OWN declaration. A pack that names nobody needs a
  |     licence, so the need itself is there for a solo pack as well and cannot
  |     be used to scope anything.
  |
  +-- if serverBound: ModRoster.enforce(clientDir)  -> RosterVerdict
  |     removed[]  -> ForeignContentRemoved event (console + notification)
  |     verified   -> false when there is no roster, or when a file refused to go
  |     not verified and online -> the pack's source repairs it, asked again
  |
  +-- session:
  |     bound, and offline mode or not verified  -> offline, nobody is asked
  |     else GameSessions.open(provider) -> see below
  |
  +-- spawn: launchPackClient(session, ..., terms = AuthProvider.gameTerms())
```

`offlineAs(name)` is the single place a launch loses its token: a new session
with the offline uuid of the name and nothing else, `--userType legacy`
downstream.

## What the sweep touches

`ModRoster` is one rule with several callers (a sync, an update through the
roster, a launch, the watch of a session):

- only `.jar` / `.zip` (`ModArchives.isLoadable`): a loader executes those and
  nothing else under `mods/`
- dot-directories are not walked (`.connector` remapped jars, `.nexira-blocks`
  block maps). What a loader keeps of the mods and runs again is named by the
  loader, `LoaderStart.remade`, and a launch that carries a token removes it right
  before the last check, so the loader makes it anew. A dot-NAMED file in `mods/` is still swept, since the loader reads
  it like any other
- directories are never removed
- a delete that fails lands in `blocked`, which makes the verdict unverified:
  making a file undeletable is how one keeps it across a launch

The roster (`.nexira-mods`) is written by a sync and by an update, and by a
repair only when it left nothing unresolved.

## The sign-in

The accounts module answers, `LaunchSignIn`. On SmartyCraft a login mints a new
`uid` and retires the previous one, and the code call returns a bare status, so
the session to use is the one that arrived WITH the demand.

```
open(provider, label)
  the provider's own account, stored or signed in and not kept
  no password in it (Microsoft)           -> Ready, as it is stored
  the person chose to reuse sessions      -> Ready, as it is stored
  login()
    a session                             -> Ready, the store follows it
    a demand for a code                   -> the account is marked, the person asked
       wrong code                         -> asked again
       the sign-in ran out                -> login again, asked anew
       given up                           -> GivenUp, the launch ends with no error
    refused, not reached                  -> Failed, the launch goes on offline
```

One login is made for a launch. The launch holds at `PrepareStage.AUTH` for as
long as the person takes, and stopping it takes the question away.

`twoFactor` is persisted on the account, and stickily: an ordinary save cannot
clear it, only an explicit clear when a login succeeds without a demand. It
keeps the startup sign-in from logging in behind the person's back, since the
login itself is the damage.
