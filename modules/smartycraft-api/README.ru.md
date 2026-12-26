# smartycraft-api

То, что есть только у аккаунта SmartyCraft: баланс и клан. В аккаунте из `accounts-api` их нет, потому что у других провайдеров их не бывает.

## Как пользоваться

```kotlin
dependencies {
    implementation(project(":modules:smartycraft-api"))
}
```

```kotlin
val standings = rememberScopedSource(SmartyCraftKeys.Standings).valueOrNull().orEmpty()

standings[account.uuid]?.let { BalanceCard(it.balance) }
```

| Ключ        | Что несёт                                                   |
|-------------|-------------------------------------------------------------|
| `Standings` | Баланс и клан каждого аккаунта, по uuid игрока без дефисов. |

## Что важно знать

- **Если аккаунта нет, это не нулевой баланс.** SmartyCraft сообщает баланс и клан только при входе, между запусками они не хранятся. Для такого аккаунта не рисуйте ничего.
- **Данные того же возраста, что и вход.** Потраченное на сайте после него сюда не попадёт.
- **`SmartyCraftApi.PROVIDER` это ключ таких аккаунтов** в `accounts-api`. Сравнивайте с ним `providerKey`, прежде чем рисовать что-то из этого.
- **`SmartyCraftApi.TOP_UP_URL` это страница для браузера.** Открывайте её системной командой.

## Кто отвечает

[`client-auth-smartycraft`](../../engine/client-auth-smartycraft/README.ru.md). Модуль вне этого дерева называет API в своём манифесте как `nexira.smartycraft=1.1`.
