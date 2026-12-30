# pack-mods-api

То, что лежит в сборке рядом с её составом: моды, ресурспаки и шейдеры. В какие сборки встанет проект и как поставить его туда вместе с тем, без чего он не работает.

## Как пользоваться

```kotlin
dependencies {
    implementation(project(":modules:pack-mods-api"))
}
```

Назовите `nexira.pack.mods` среди того, чем пользуется ваш модуль, и берите службу там, где она есть:

```kotlin
val installs = services.find<PackInstalls>() ?: return

val target = installs.targetOf(packId) ?: return
val build = installs.newest(target, builds.of(projectId)) ?: return
val outcome = installs.install(target, builds, build)
```

`builds` это `ProjectListing.builds` источника, который нашёл проект. Всё, что приносит установка, берётся из него же.

| Что узнать                           | Что спросить                                  |
|--------------------------------------|-----------------------------------------------|
| Что сборка запускает и что принимает | `targetOf`, дальше `PackTarget.runs`, `kinds` |
| Какая версия проекта встанет         | `newest`                                      |
| Что из источника в сборке уже есть   | `present`                                     |
| Менялось ли что-нибудь в её папках   | `stampOf`, сравнить с прошлым                 |
| Куда проект вообще можно поставить   | `candidates`, все сборки с ответом            |

## Моды, которые сборка оставляет на выбор

`OptionalChoices.choose` записывает выбор в сборку и переключает файлы. Каждый раз передавайте выбор целиком:

```kotlin
val next = contents.switched(switches, entry.path, on = true)
val written = choices.choose(pack, contents, contents.toggles(next))
if (!written.await()) showThatItWentBack()
```

Запись доходит до диска, даже если экран уже закрыли.

## Что нужно знать

- **`landed` говорит о той версии, которую вы просили.** В `missing` перечислены зависимости, которые с ней не пришли, и без них игра мод не примет. Покажите это.
- **Отказ это не ошибка.** `InstallProblem.Refused` значит, что идёт игра или сборка занята другой работой. Повтор сработает позже, а не сейчас.
- **`present` отправляет источнику хэши файлов сборки.** `candidates` не отправляет никому ничего.
- **`PackTarget` описывает сборку на момент чтения.** После обновления сборки прочитайте его заново.

## Кто отвечает

[`pack-mods`](../pack-mods/README.ru.md). Модуль вне этого дерева называет API в манифесте как `nexira.pack.mods=1.0`.
