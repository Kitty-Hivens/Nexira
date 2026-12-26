# account-sessions-api

Кем играют, для того, кто запускает игру: `nexira.accounts.sessions` 1.0. Отвечает модуль [`accounts`](../accounts/README.ru.md), а читают запуск и модуль сборок.

## Как пользоваться

`GameSessions` запуск спрашивает один раз, и тот входит в аккаунт ради этой игры:

```kotlin
when (val answer = sessions.open(need?.provider, pack.displayName)) {
    is SessionAnswer.Ready -> start(answer.session, answer.terms)
    is SessionAnswer.Failed -> startOffline(answer.name)   // cause: отказ, не дошли или ни то ни другое
    is SessionAnswer.NoAccount -> askToSignIn(answer.name, answer.licence)
    SessionAnswer.NoProvider -> startOffline(shown.playerName)
    SessionAnswer.GivenUp -> Unit                          // у человека спросили код, и он передумал
}
```

`LaunchSessions` говорит, кто вошёл в эту минуту и кем играет одно только имя.

## Что важно знать

- **Null вместо провайдера просит лицензию игры**, кто бы её ни давал.
- **Вызов длится столько, сколько думает человек**, а его отмена убирает вопрос.
- **`Failed` не повод не запускать игру.** Если до провайдера не дошли, запуск идёт дальше без токена.
- **Оба сервиса стоят за `nexira.host.auth`**, потому что в сессии лежит её токен. Jar этот шлюз запросить не может.
- **Что из сессии получит игра, решаете вы.** Аккаунты говорят, кто это и с чем его провайдер просит запустить игру.
