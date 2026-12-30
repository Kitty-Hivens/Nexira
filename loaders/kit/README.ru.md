# loaders/kit

То, что нужно больше чем одному загрузчику модов и не принадлежит ни одному: общие ответы загрузчиков на FML от Forge, аргументы профиля launchwrapper, контрольная сумма библиотеки, у которой профиль её не даёт, и релизы репозитория GitHub как список версий. Сам он загрузчика не приносит.

## Как пользоваться

```kotlin
dependencies {
    implementation(project(":loaders:kit"))   // вместе с ним приходит :engine:launch-api
}
```

Загрузчик на FML для Minecraft 1.12.2 и старше берёт ответы семейства:

```kotlin
object MyLoader : LoaderContribution {
    override val id = "myloader"
    override val label = "My Loader"
    override val loader = "myloader"

    override fun mods(mcVersion: String): LoaderMods = ForgeFamily.launchwrapperMods()

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = MyResolver(setup)
}

// в резолвере
override fun start(mcVersion: String, profile: LoaderProfile): LoaderStart = LoaderStart(
    bootsThrough = ForgeFamily::bootsThrough,
    splash = ForgeFamily.SPLASH,
    codeProperties = ForgeFamily.CODE_PROPERTIES,
    remade = ForgeFamily.remadeByLaunchwrapper(mcVersion),
)
```

## Что внутри

| Имя                                 | На что отвечает                                                                                   |
|-------------------------------------|---------------------------------------------------------------------------------------------------|
| `ForgeFamily.launchwrapperMods`     | Версии модов и манифест Forge, id, которые закрывает FML, и библиотеки, которые он распаковывает. |
| `ForgeFamily.IDS`                   | Только id, которые закрывает FML: для загрузчика, у которого остальное своё.                      |
| `ForgeFamily.CONTAINED_DEPS`        | Как FML раскладывает то, что несёт мод, до 1.12.2.                                                |
| `ForgeFamily.bootsThrough`          | launchwrapper и ASM, которые стоят перед клиентом.                                                |
| `ForgeFamily.CODE_PROPERTIES`       | Свойства, которые загружают код: в запуске с сессией от них отказываются.                         |
| `ForgeFamily.remadeByLaunchwrapper` | Что FML до 1.12.2 хранит от модов: перед запуском с сессией это убирается.                        |
| `ForgeFamily.REMADE`                | То же для 1.13 и новее, вместе с тем, что хранит Connector.                                       |
| `ForgeFamily.SPLASH`                | Ключ, которым выключается заставка на LWJGL 2.                                                    |
| `ForgeFamily.ANY_CLIENT_SIGNATURE`  | Аргумент, с которым FML стартует на клиенте с любой подписью.                                     |
| `extractTweakClassArgs`             | Пары `--tweakClass` из аргументов профиля.                                                        |
| `MOJANG_LIBRARIES`                  | Где у Mojang лежит библиотека, названная без адреса.                                              |
| `publishedSha1`                     | sha1, который maven публикует рядом с файлом: null, если не публикует.                            |
| `githubReleaseVersions`             | Релизы репозитория как версии.                                                                    |

## Что важно знать

- **Загрузчик отвечает за себя сам.** Из кита берут по имени в модуле загрузчика, и по id загрузчика он ничего не раздаёт.
- **Что нужно одному, остаётся у него.** Манифест, который NeoForge завёл с 1.20.5, и экраны современного Forge лежат в `loaders/forge`.

Зачем нужен каждый ответ, написано в [README launch-api](../../engine/launch-api/README.ru.md).
