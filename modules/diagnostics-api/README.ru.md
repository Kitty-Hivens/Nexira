# diagnostics-api

Отчёт о падении и пакет, который человек отправляет вместе с жалобой.

## Как пользоваться

```kotlin
dependencies {
    implementation(project(":modules:diagnostics-api"))
}
```

Записать падение. Службы для этого не нужны, поэтому работает и до их запуска:

```kotlin
val reports = CrashReports.found

Thread.setDefaultUncaughtExceptionHandler { thread, thrown ->
    val report = reports?.write(thrown, thread)
}
```

Дать человеку собрать пакет:

```kotlin
val bundle by rememberSource(DiagnosticsKeys.Bundle)
val make = rememberAction(DiagnosticsKeys.MakeBundle)

Button(onClick = make, enabled = !bundle.making)
```

| Ключ           | Что несёт                                                                     |
|----------------|-------------------------------------------------------------------------------|
| `Folders`      | Где лежат логи и отчёты о падениях.                                           |
| `Bundle`       | Собирается ли пакет, последний собранный и почему не вышла последняя попытка. |
| `MakeBundle`   | Собирает пакет и показывает папку, где он лежит.                              |
| `ReportBundle` | Копирует путь к нему и открывает в браузере новый issue о нём.                |

## Что важно знать

- **Прочитайте `CrashReports.found`, пока процесс здоров.** Умирающий может уже не загрузить класс.
- **`write` бросает исключение, если файл не записать.** В обработчике его надо поймать, иначе обработчик вызовут из-за него самого.
- **`issueUrl` несёт отчёт в самом адресе.** GitHub получает его, как только открылась страница, ещё до Submit. Открывайте его, только когда человек попросил.
- **Пакет принадлежит приложению, а не странице.** Он дособерётся, если человек ушёл, и найдётся, когда он вернётся.

## Кто отвечает

Модуль [`diagnostics`](../diagnostics/README.ru.md). Модуль вне этого дерева называет API в своём манифесте как `nexira.diagnostics=1.0`.
