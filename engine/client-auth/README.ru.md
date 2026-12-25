# client-auth

Что такое провайдер входа и где хранятся аккаунты. Сами провайдеры лежат рядом: [`client-auth-smartycraft`](../client-auth-smartycraft/README.ru.md) и [`client-auth-microsoft`](../client-auth-microsoft/README.ru.md). Всё, что выше, читает [`accounts-api`](../../modules/accounts-api/README.ru.md), а не этот модуль.

## Как написать провайдера

Реализуйте `AuthProvider` и рядом то из списка, что есть у сервиса:

| Интерфейс                 | Когда                                                                                             |
|---------------------------|---------------------------------------------------------------------------------------------------|
| `AuthProvider`            | Всегда. Id, имя, что он умеет и вход по имени и паролю.                                           |
| `DeviceCodeAuthProvider`  | Он выдаёт код, который вводят в браузере. Тогда `login` бросает исключение.                       |
| `NameAuthProvider`        | Ему хватает имени, и он ничего не доказывает.                                                     |
| `RefreshableAuthProvider` | Он продлевает сессию, не спрашивая человека.                                                      |
| `AccountAppearances`      | Он знает, что надето на аккаунте: скин, надетый сейчас плащ, можно ли плащ, какие плащи он выдал. |
| `SkinUploader`            | Он принимает скин или плащ либо даёт выбрать один из своих плащей.                                |

Затем добавьте его в `AuthProviderRegistry`, а последние два ещё и в `AppearancesByProvider` и `SkinUploaders` под тем же ключом. В лаунчере всё это делается в `engine/client-launcher`, в `Modules.kt`.

## Кем играют

`GameSessions` это то, что запуск спрашивает один раз, а отвечает модуль [`accounts`](../../modules/accounts/README.ru.md):

```kotlin
when (val answer = sessions.open(need.provider, need.server, pack.displayName)) {
    is SessionAnswer.Ready -> start(answer.session)
    is SessionAnswer.Failed -> startOffline(answer.name)   // cause: отказ, не дошли или ни то ни другое
    SessionAnswer.NoAccount -> askToSignIn(need.provider)
    SessionAnswer.NoProvider -> startOffline(shown.playerName)
    SessionAnswer.GivenUp -> Unit                          // у человека спросили код, и он передумал
}
```

Вызов длится столько, сколько думает человек, а его отмена убирает вопрос.

## Что важно знать

- **`gameUserType` это то, чем игре называют аккаунт**, её `--userType`. Для сервиса, который стоит на месте Mojang, оставьте `mojang`, в остальных случаях назовите свой.
- **Провайдер это бекенд.** Он говорит со своим сервисом и отдаёт значения. Он ничего не рисует и не разбирает картинок: узкие ли у скина руки, ему говорят в `upload`, а неподходящий размер отклоняет сам сервис.
- **`bare` это не то же, что «ничего не известно».** Аккаунт, про который известно, что скина у него нет, рисуется в стандартном. Если сервис не ответил, оставьте `bare` равным false.
- **`Permitted.Unknown` это ответ.** Отдавайте его, а не `No`, когда спросить сервис не удалось.
- **`SessionData` никогда не сериализуется.** Его `toString` прячет секреты, а `CredentialsManager` держит их в хранилище секретов.
- **Обновление сразу говорит новый токен.** `RefreshableAuthProvider.refresh` отдаёт сменившийся refresh token в `rotated` раньше любого шага, который ещё может сорваться, а отказ, на который ответит только человек, это `RENEWAL_REFUSED`.
- **Ошибка не цитирует ответ.** Сообщение `AuthException` попадает в лог и на экран, а в ответе на вход лежит токен. Исключение декодера тоже отбросьте: оно цитирует то, что читало.
- **Второй фактор принадлежит аккаунту.** `markTwoFactor` и `clearTwoFactor` принимают, чей он, и не трогают другие аккаунты провайдера.
- **Первый аккаунт провайдера и есть активный.** Этот порядок держит `CredentialsManager`, меняет его `setActive`.
