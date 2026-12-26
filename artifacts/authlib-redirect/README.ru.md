# authlib-redirect

Для провайдера входа, чей сервис стоит на месте сессий Mojang: агент, который направляет authlib игры к этому сервису, собранный из типизированных значений и вместе со своим jar.

```kotlin
dependencies {
    implementation(project(":artifacts:authlib-redirect"))
}
```

```kotlin
override fun gameTerms() = GameTerms(
    jvmArgs = listOf("-Dminecraft.api.session.host=https://sessions.example", /* и остальные */),
    agents = listOf(
        AuthlibRedirect(
            join = "https://sessions.example/join",
            hasJoined = "https://sessions.example/hasJoined",
            profile = "https://sessions.example/profile/",
            skinHost = "skins.example",
            skinDomains = listOf("skins.example"),
            unsignedTextures = true,
        ).agent(),
    ),
)
```

## Что важно знать

- **Адрес, который вы не назвали, остаётся адресом Mojang**, и чужой сервис вместо вашего не подставится. Токен сессии уходит на `join`, поэтому назовите его.
- **Свойства игры задаёте вы сами.** Начиная с Minecraft 1.16.4 authlib читает `minecraft.api.*.host`, все сразу или ни одного, а с 26.3 `minecraft.api.discovery.host`. Агент делает то, чего свойством не добиться.
- **Включайте `unsignedTextures` и `joinAnswersBody`, только если это правда о вашем сервисе.** С первым игра берёт скин с чьей угодно подписью, а второе прячет сорвавшийся по дороге вход, пока сервер не откажет игроку.
- **Агент есть в той сборке, где от этого проекта зависит один из провайдеров.** Больше его ничто не приносит. Провайдер в отдельном jar кладёт в него эти классы и лежащий рядом с ними jar.
- **Что делает агент и как записаны его параметры**, сказано в [`authlib-agent`](../authlib-agent/README.ru.md).
