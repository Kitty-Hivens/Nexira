---
title: Как написать модуль виджета
description: Как собрать модуль виджетов для Nexira и заставить лаунчер его загрузить.
---

Модуль виджетов это обычный проект на Kotlin и Compose, собирающийся в jar. Лаунчер находит его в папке виджетов при запуске и спрашивает у него виджеты. Против модуля лаунчер не компилируется.

Полностью рабочий пример лежит в [`examples/widget-pixelplayer`](https://github.com/Kitty-Hivens/Nexira/tree/dev/examples/widget-pixelplayer). Он рисует всё сам и не зависит ни от чего в лаунчере, кроме ядра виджетов. Ваш модуль должен выглядеть так же.

:::caution[Ядро ещё не опубликовано]
`module-api`, `scope`, `widget-api`, `widget-model`, `services` и `widget-processor` пока не лежат в публичном Maven-репозитории, поэтому единственный способ собраться против них сегодня это склонировать репозиторий лаунчера и положить свой модуль внутрь. Публикация запланирована. До неё считайте написанное ниже описанием формы, а не рецептом, который заработает из пустой папки.
:::

## Виджет

Виджет это composable-функция верхнего уровня с одним параметром:

```kotlin
@Widget(id = "example.clock", displayName = "Часы")
@Composable
fun ClockWidget(instance: WidgetInstance) {
    Text(remember { LocalTime.now().toString() })
}
```

`id` должен быть уникален среди всего, что работает в этом лаунчере, включая чужие модули. Ставьте впереди id своего модуля. Столкновение решается отбрасыванием более позднего, так что совпадение со встроенным виджетом означает, что ваш просто никогда не появится. В лог при этом пишется, чей виджет проиграл.

Необязательные аргументы `@Widget`:

- `displayName` -- как виджет называется в редакторе. По умолчанию имя функции.
- `removable` -- поставьте false, чтобы спрятать кнопку удаления. Для виджетов, без которых поверхность ломается.
- `slots` -- идентификаторы мест, куда можно класть вложенные виджеты. Только для контейнеров.
- `propsClass` -- `@Serializable` data-класс с настройками. У каждого поля должно быть значение по умолчанию. Редактор строит по нему форму, виджет читает значения через `instance.rememberProps<T>()`.

Неправильная сигнатура ломает сборку с диагностикой, а не всплывает в рантайме.

## Сборка

От любого другого проекта на Compose модуль виджетов отличают две вещи.

**Назовите свой реестр.** Процессор аннотаций генерирует объект-реестр, и два модуля с одинаковым полным именем столкнутся на classpath: один потеряет свои виджеты, и никто об этом не скажет. Возьмите имена, которые никто не займёт:

```kotlin
ksp {
    arg("widgetRegistryPackage", "com.example.mymodule.generated")
    arg("widgetRegistryName", "MyModuleWidgetRegistry")
}
```

**Представьтесь в манифесте.** Это то, что лаунчер читает раньше, чем откроет хоть один класс:

```kotlin
tasks.jar {
    manifest {
        attributes(
            "Nexira-Widget-Api" to 10,
            "Nexira-Module-Id" to "mymodule",
            "Nexira-Module-Name" to "My Module",
        )
    }
}
```

`Nexira-Widget-Api` должен совпадать с `dev.hivens.widget.api.WidgetApi.VERSION` того лаунчера, под который вы собираетесь. Модуль с другим числом не будет загружен, и в лог попадут оба числа. Так сделано намеренно: виджет несёт в себе сгенерированные компилятором вызовы в рантайм Compose, и модуль, собранный против другого рантайма, может слинковаться и вести себя неправильно. Разбираться с этим дороже, чем с модулем, который не загрузился по названной причине.

`Nexira-Module-Id` это то, под каким именем вы видны в логах, а со временем и в списке модулей внутри лаунчера. Не меняйте его от версии к версии.

Файл сервисов, по которому лаунчер вас находит, генерируется сам в `META-INF/services`, под именем `dev.hivens.widget.api.WidgetContribution`. Писать его руками не нужно.

:::note[Переход со старых лаунчеров]
То, чем модуль **является**, ушло из ядра виджетов в `module-api`, который о виджетах ничего не знает: `CompiledModule`, `ModuleContribution`, `ModuleStrings`, `ModuleSetting`, `ModuleValues`, `ModuleList`, `TakenContribution`, `TakenContributions`, `BringIn`, `HostFiles`, `BootContext` и `BootFiles` теперь лежат в `dev.hivens.module.api` с теми же членами. Поменяйте импорты. Дерево уровней, `ScopeLevel`, поехало в обратную сторону, из `dev.hivens.widget.model` в `dev.hivens.services`, который отвечает в тех же уровнях.

Чем является **ключ**, тоже ушло из ядра, в `scope` (`dev.hivens.scope`), и типы по дороге переименованы, потому что виджетами они не были никогда: `WidgetScope` это `LevelScope`, `WidgetDataRegistry` это `SourceRegistry`, `WidgetCommandRegistry` это `CommandRegistry`, `WidgetDataSource` это `DataSource`, `WidgetCommand` это `Command`. `SourceKey`, `CommandKey`, `KeyContribution`, `ModuleKeys`, `BootAnswers`, `BootValues` и все чтения вида `rememberScopedSource` переехали вместе с ними, изменился только пакет.

Виджет это одна из вещей, которые модуль приносит, а не член самого модуля. Файл сервисов jar-а теперь называется `dev.hivens.widget.api.WidgetContribution` вместо `WidgetRegistry`, и процессор пишет его за вас, так что пересборки достаточно.
:::

## Зависимости

Зависьте от ядра и от того, что вам действительно нужно. Чего делать нельзя, так это рассчитывать, что будет использована ваша копия общего рантайма:

```kotlin
dependencies {
    api(project(":kernel:widget-model"))
    api(project(":kernel:widget-api"))
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
}
```

Каждый модуль загружается собственным загрузчиком классов поверх лаунчерского, и делегирование идёт сначала родителю. Если ваш jar притащит с собой Compose, стандартную библиотеку Kotlin или widget-api, использованы будут копии лаунчера, а ваши проигнорированы. Именно это заставляет composable в вашем модуле разговаривать с тем же рантаймом Compose, что и всё остальное. По-настоящему свои зависимости, которых у лаунчера нет, грузятся из вашего jar как обычно.

Модули не видят классов друг друга. Два модуля могут нести класс с одинаковым именем и не мешать друг другу.

Пользоваться дизайн-системой лаунчера вы не обязаны, и пример намеренно ей не пользуется: он объявляет собственную палитру и рисует собственные элементы. Оба пути нормальны.

## Раздел в настройках

То, что человек может менять в вашем модуле, может стоять отдельным разделом в настройках лаунчера. Компилируйтесь с `:pages:settings-page-api`, назовите `nexira.settings.page` в `Nexira-Module-Uses` и принесите `SettingsSectionContribution`:

```kotlin
class ClockSection : SettingsSectionContribution {
    override val id = "mymodule.clock.section"
    override val label = "clock.name"          // ключ в ваших словах, в списке и над разделом
    override val icon = "schedule"             // имя из Material Symbols
    override val settings = listOf(ModuleSetting.Toggle("seconds", "clock.seconds", hint = "clock.seconds.hint"))
    override val values = ClockKeys.Values     // SourceKey<Map<String, String>>, по ключу настройки
    override val change = ClockKeys.Set        // CommandKey<SettingValue>
}
```

Страница рисует для каждой из `settings` переключатель, ползунок или ряд вариантов и сама ничего не хранит. Выбранное лежит в домене настроек вашего модуля: `values` отдаёт его так, как пишет `ModuleValues.encode`, а `change` получает ключ и новое значение. Раздел есть, пока есть модуль.

## Аккаунты сервиса

Через кого можно войти, приносят модули, по одному на сервис. SmartyCraft и Microsoft поставляются двумя такими, а ваш сервис будет третьим рядом с ними. Ни один сервис в лаунчере по имени не назван.

Чтобы принести свой, назовите в манифесте `nexira.accounts.provider` и `nexira.accounts`, компилируйтесь с `:modules:account-provider-api` и реализуйте `AccountProviderContribution`:

```kotlin
class Example : AccountProviderContribution {
    override val id = "example.accounts"
    override val label = "example.name"         // ключ в ваших словах: example.name=Example
    override val provider = "example"           // так его навсегда называют аккаунты и сборки

    override fun open(services: LevelServices, kept: KeptSessions) = AccountProvider(ExampleSignIn())
}

class ExampleSignIn : AuthProvider {
    override val id = "example"
    override val displayName = "Example"
    override val capabilities = AuthCapabilities(supports2FA = false)

    override suspend fun login(username: String, password: String): SessionData {
        val answer = ask(username, password)    // ваш запрос к вашему сервису
        if (answer.refused) throw AuthException(AuthStatus.WRONG_PASSWORD, "the service refused the password")
        return SessionData(playerName = answer.name, uuid = answer.uuid, accessToken = answer.token)
    }
}
```

и перечислите его в `META-INF/services/dev.hivens.accounts.provider.api.AccountProviderContribution`. Формы входа предложат его рядом с остальными, полученный аккаунт сохранится вместе с другими, а сборка, которая называет `example`, запустится от него.

Сервис, в который входят по коду на странице, реализует ещё и `DeviceCodeAuthProvider`, а тот, что продлевает сессии, `RefreshableAuthProvider`. `AccountProvider` берёт ещё два ответа: как аккаунт выглядит и как надеть скин. `gameTerms` это то, с чем запускают игру, чтобы ваши серверы приняли сессию, в том числе ваш Java-агент.

Отказ это `AuthStatus`, и лаунчер скажет о нём на языке человека. Сообщение `AuthException` идёт в лог: ответа сервиса в нём быть не должно, потому что в ответе на вход лежит токен.

В `kept` вам отдают сохранённые сессии ваших аккаунтов и ничьих больше. Идентификатор, который принёс вкомпилированный модуль, занят, а из двух модулей с одним идентификатором его держит первый. Аккаунт переживает модуль, с которым пришёл: он остаётся в списке, никем не играет, и его можно удалить.

## Загрузчики модов

Загрузчик модов приносит модуль, и в самом лаунчере по имени не назван ни один. Чтобы принести свой, назовите в манифесте `nexira.launch`, собирайтесь с `:engine:launch-api` и реализуйте `LoaderContribution`:

```kotlin
class Unheard : LoaderContribution {
    override val id = "unheard"
    override val label = "Unheard"      // имя, как он пишет себя сам
    override val loader = "unheard"     // имя, под которым он записан в сборке, навсегда

    override val alsoCalled = setOf("unheard-loader")      // в .mrpack
    override val look = LoaderLook(0xFF7FB2A0)

    // Кроме своих запускает моды Fabric и сам закрывает свой API
    override fun mods(mcVersion: String) =
        LoaderMods(builds = listOf("unheard", "fabric"), manifests = listOf("fabric"), satisfies = setOf("unheard_api"))

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = UnheardResolver(setup)
}
```

и перечислите его в `META-INF/services/dev.hivens.launch.api.loader.LoaderContribution`. Сборки на нём запускаются, каталог предлагает им подходящие версии модов, лаунчер проверяет, чего модам не хватает, и показывает имя, знак и цвет. Резолвер говорит, что должно лежать на диске и как стартует игра, а библиотеки сам не скачивает. У всего, кроме имён и `open`, есть значение по умолчанию «ничего особенного», а каждый ответ разобран в [README launch-api](https://github.com/Kitty-Hivens/Nexira/blob/dev/engine/launch-api/README.ru.md).

Манифест внутри мода читается, если он от Forge, NeoForge, Fabric или Quilt. Чего мод требует в манифесте другого формата, неизвестно.

## Установка во время работы

```kotlin
tasks.register<Copy>("installWidget") {
    from(tasks.jar)
    into(providers.gradleProperty("widgetsDir").orElse(
        providers.systemProperty("user.home").map { "$it/.local/share/nexira/widgets" },
    ))
}
```

Дальше `./gradlew installWidget` и перезапуск лаунчера. Модули сканируются один раз при старте, так что каждая правка стоит перезапуска.

## Чего лаунчер не делает

Песочницы нет. Ваш модуль работает с тем же доступом, что и лаунчер: файлы, сеть, всё, до чего дотягивается JVM. Лаунчер это не ограничивает и ничего не спрашивает у пользователя. Вместо этого он называет ваш модуль в логе, а со временем и в списке, который пользователь увидит и сможет выключить.

Ничего не подписывается и не проверяется. Модулю доверяют потому, что человек сам положил файл.

## Распространение

Прикладывайте jar к релизу в своём репозитории. Магазина, куда надо подавать заявку, нет, и одобрения тоже. Общий каталог модулей запланирован; пока его нет, способ распространения это ссылка.
