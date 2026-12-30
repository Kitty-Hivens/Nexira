# account-sessions-api

Who a game is played as, for whoever starts one: `nexira.accounts.sessions` 1.0. The [`accounts`](../accounts/README.md) module answers it. The launch reads it, and the packs do.

## Using it

`GameSessions` is asked once by the launch, and signs the person in for the game:

```kotlin
when (val answer = sessions.open(need?.provider, pack.displayName)) {
    is SessionAnswer.Ready -> start(answer.session, answer.terms)
    is SessionAnswer.Failed -> startOffline(sessions.known(provider))   // cause: refused, not reached, or neither
    is SessionAnswer.NoAccount -> askToSignIn(answer.name, answer.licence)
    SessionAnswer.NoProvider -> refuse()                   // this build signs nobody in with it
    SessionAnswer.GivenUp -> Unit                          // the person was asked for a code and changed their mind
}
```

A game that gets no token is played as an account too. `known` answers with the one that is kept, and signs nobody in:

```kotlin
val account = (sessions.known(need?.provider) as? SessionAnswer.Ready)?.session ?: return refuse()
```

`LaunchSessions` says who is signed in at this moment.

## What to know

- **Null for a provider asks for a licence of the game**, whoever gives one.
- **The call takes as long as the person does**, and cancelling it takes the question away.
- **Nobody plays offline without a sign-in confirmed before**, with the provider the pack needs. `known` answers for an account that holds a token of it, run out or not, and says what the game is started with.
- **`Failed` is no reason to start nothing.** A launch that could not reach a provider goes on without a token.
- **Both services are handed under `nexira.host.auth`**, since a session carries its token. A jar cannot ask for that gate.
- **What a game is given of a session is yours to decide.** The accounts say who it is and what their provider wants the game started with.
