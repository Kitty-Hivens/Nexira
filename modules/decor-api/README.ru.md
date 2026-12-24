# decor-api

То, чем модуль меняет вид интерфейса: экранный эффект или поле частиц. И то и другое рисует `decor`.

## Использование

Назовите `nexira.decor` в манифесте и впишите класс в сервисный файл его интерфейса.

**Экранный эффект** получает весь интерфейс и рисует его сам:

```kotlin
class Sepia : ScreenEffect {
    override val id = "sepia"
    override val label = "effect.sepia"
    override val settings = listOf(ModuleSetting.Amount("strength", "effect.strength"))

    @Composable
    override fun Apply(state: ScreenEffectState, content: @Composable () -> Unit) {
        Box(Modifier.drawWithContent { drawSepia(state.values.amount("strength")) }) { content() }
    }
}
```

**Поле частиц** отвечает только на один вопрос: где частица `i` в момент `t`. Оно становится виджетом модуля, `<модуль>.particles.<id>`.

## Что нужно знать

- **Эффект выключен, пока его не включат** на странице оформления. Там же, под переключателем, его настройки.
- **`Apply` вызывает `content` ровно один раз.**
- **`reducedMotion` значит замереть.** Эффект, который движется, должен остановиться.
- **`moteAt` вызывается для каждой частицы на каждом кадре.** Он должен быть дешёвым и без состояния.
