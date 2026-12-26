# pack-ui-kit

Общее для страниц, где есть сборка: её картинки, кнопка запуска, метки и детали, из которых складывается её показ.

## Как подключить

```kotlin
dependencies {
    implementation(project(":pages:pack-ui-kit"))
}
```

```kotlin
val control = rememberLaunchControl(pack, session)   // что сейчас делает кнопка запуска, а если не запускает, то почему

PackColours(pack.id, pack.bannerUrl, Modifier.fillMaxSize())
BigLaunch(control)
SquareAction(NxIcon.FolderOpen, name, onClick)
PackFacts(lastPlayed, playtime, gameVersion, loader, loaderVersion, packVersion)
PackOperationLine(operation)                         // как идёт обновление, починка или удаление и чем кончилось
```

## Что важно знать

- **Можно ли запустить сборку, решает только `rememberLaunchControl`.** Страница рисует его ответ и своих условий не добавляет.
- **`installedBuildOf(builds, pack)` находит, на каком из билдов источника стоит сборка.** Один номер может быть у нескольких, поэтому номера руками не сравниваются.
- **Запуск, который стоит на входе дольше секунды, можно остановить** той же кнопкой, ждёт ли он человека или медленного провайдера.
- **`PackFacts` ничего не раскладывает.** Его вызывают внутри ряда, и если места не хватило, выпадают последние сведения, их спрашивают реже всего.
- **`PackColours` это баннер, запрошенный шириной в несколько десятков пикселей**, поэтому размытия на видеокарте нет. Текст поверх него пишется цветами `NxMedia`, а не цветом текста страницы.
- **У деталей два размера**, `StageControl` и `StageControlSmall`, и страница выбирает один на все по своему окну.
