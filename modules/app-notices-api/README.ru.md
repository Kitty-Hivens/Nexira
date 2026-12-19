# app-notices-api

Что приложение везёт от других и под какими лицензиями, в виде контракта: библиотеки classpath сборки, шрифты, иконки и нативные библиотеки её модулей, тексты их лицензий и лицензия самого приложения. Отвечает [`app-notices`](../app-notices/README.ru.md).

```kotlin
val notices = AppNotices.found ?: return          // null: сборка не принесла провайдера
notices.shipped.libraries.forEach { library ->
    val name = notices.licenseName(library.license)  // "Apache License 2.0 / GNU LGPL 2.1 or later"
    val family = notices.family(library.license)     // вид условий, для своих слов
    val text = notices.text(library)                 // suspend: свой файл или стандартный текст
}
val gpl = notices.ownLicense()
```

| Имя                      | Что это                                                                            |
|--------------------------|------------------------------------------------------------------------------------|
| `AppNoticesApi.ID`       | `nexira.app.notices`, по нему модуль называет манифест.                            |
| `AppNoticesApi.VERSION`  | Версия контракта. Минорный шаг только добавляет.                                   |
| `AppNotices.found`       | Провайдер на classpath или null, если сборка его не принесла.                      |
| `Shipped`                | Библиотеки, по одной на проект, и компоненты, которые несут модули.                |
| `Library`, `Component`   | Имя, выражение лицензии SPDX, адрес и то, что из этого едет.                       |
| `LicenseFamily`          | Вид условий лицензии, с `copyleft` для тех, что требуют распространять так же.     |

Слов в контракте нет: что семейство позволяет и требует, говорит тот, кто его показывает, своими словами.
