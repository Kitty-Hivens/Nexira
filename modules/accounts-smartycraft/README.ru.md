# accounts-smartycraft

Аккаунты SmartyCraft за контрактами [`account-provider-api`](../account-provider-api/README.ru.md). Модуль говорит с мостом, а мост говорит со SmartyCraft. Он есть в той сборке, где модуль лежит на пути классов, `runtimeOnly(project(":modules:accounts-smartycraft"))`, и больше его никто не называет.

| Класс                     | Что делает                                                                                                                                               |
|---------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------|
| `SmartyCraftAuthProvider` | Входит по имени и паролю и проводит через второй фактор.                                                                                                 |
| `SmartyCraftAppearances`  | Говорит, где лежит скин игрока и можно ли аккаунту носить плащ.                                                                                          |
| `SmartyCraftSkinUpload`   | Надевает скин или плащ.                                                                                                                                  |
| `SmartyCraftNews`         | Новости сайта, которые модуль приносит каналом.                                                                                                          |
| `SmartyCraftModule`       | Приносит всё это: аккаунты как `AccountProviderContribution`, новости каналом и ответ за [`smartycraft-api`](../smartycraft-api/README.ru.md).           |
| `SmartyCraftGameTerms`    | С чем запускают игру, чтобы зайти на их серверы, в том числе [агент](../../artifacts/authlib-redirect/README.ru.md), который направляет authlib к мосту. |
| `BridgeConfig`            | Где находится мост, из `server-config.json` в папке данных.                                                                                              |

## Что важно знать

- **Второй фактор это исключение, но не ошибка.** `login` бросает `TwoFactorRequiredException`, и его `continuation` возвращается в `completeTwoFactor` без изменений.
- **Не входите заново за спиной человека.** Новый вход гасит прежнюю сессию, в том числе только что открытую кодом. Об этом говорит `SessionData.twoFactor`.
- **Жива ли сессия, говорит мост.** `check` спрашивает `/v1/session/check` и читает `stands` или `over`. Всё остальное это `CANNOT_TELL`. Как об этом спрашивают SmartyCraft и что он отвечает, знает мост.
- **Загрузки подписываются `SessionData.uid`.** Это билет моста, и он такой же секрет, как токен.
- **Баланс и клан приходят только вместе со входом.** Последний ответ держит `SmartyCraftStandings`, в том числе в `standings.json` из папки модуля: старт с живой сессией обходится без входа. А модулям его отдаёт `SmartyCraftKeys.Standings`.
- **Игрока знают по имени.** Спросить по uuid здесь нельзя.
