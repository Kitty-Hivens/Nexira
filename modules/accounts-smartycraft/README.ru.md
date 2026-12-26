# accounts-smartycraft

Аккаунты SmartyCraft за контрактами [`account-provider-api`](../account-provider-api/README.ru.md). Модуль говорит с мостом, а мост говорит со SmartyCraft. Он есть в той сборке, где модуль лежит на пути классов, `runtimeOnly(project(":modules:accounts-smartycraft"))`, и больше его никто не называет.

| Класс                     | Что делает                                                                                                                                     |
|---------------------------|------------------------------------------------------------------------------------------------------------------------------------------------|
| `SmartyCraftAuthProvider` | Входит по имени и паролю и проводит через второй фактор.                                                                                       |
| `SmartyCraftAppearances`  | Говорит, где лежит скин игрока и можно ли аккаунту носить плащ.                                                                                |
| `SmartyCraftSkinUpload`   | Надевает скин или плащ.                                                                                                                        |
| `SmartyCraftNews`         | Новости сайта, которые модуль приносит каналом.                                                                                                |
| `SmartyCraftModule`       | Приносит всё это: аккаунты как `AccountProviderContribution`, новости каналом и ответ за [`smartycraft-api`](../smartycraft-api/README.ru.md). |
| `SmartyCraftGameTerms`    | С чем запускают игру, чтобы зайти на их серверы, в том числе [агент](../accounts-smartycraft-agent/README.ru.md) из ресурсов этого модуля.     |
| `BridgeConfig`            | Где находится мост, из `server-config.json` в папке данных.                                                                                    |

## Что важно знать

- **Второй фактор это исключение, но не ошибка.** `login` бросает `TwoFactorRequiredException`, и его `continuation` возвращается в `completeTwoFactor` без изменений.
- **Не входите заново за спиной человека.** Новый вход гасит прежнюю сессию, в том числе только что открытую кодом. Об этом говорит `SessionData.twoFactor`.
- **Загрузки подписываются `SessionData.uid`.** Это билет моста, и он такой же секрет, как токен.
- **Баланс и клан приходят только вместе со входом.** Последний ответ держит в памяти `SmartyCraftStandings`, а модулям его отдаёт `SmartyCraftKeys.Standings`.
- **Оба переключателя настроек живут здесь.** `SmartyCraftSettingsDomain` держит их в `settings/smartycraft.json`, забрал их из `settings.json` и пишет их туда для старых сборок лаунчера. На страницу настроек их приносит `SmartyCraftSection`.
- **Игрока знают по имени.** Спросить по uuid здесь нельзя.
