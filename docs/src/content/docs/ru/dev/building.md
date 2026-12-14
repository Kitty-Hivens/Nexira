---
title: Сборка из исходников
description: Как собрать и запустить Nexira локально.
---

## Требования

- Установленный JDK 25 любого поставщика. Демон Gradle обязан работать на нём, и Gradle находит его сам. Это 25, а не самый новый, потому что нативный образ собирается только против долгосрочных линий, и один тулчейн дешевле, чем второй ради нативного варианта.
- Обёртка `./gradlew` из репозитория, она приносит свой Gradle.
- Только для приложения под Android: Android SDK, который находится через `ANDROID_HOME` или `local.properties`. Без него модуль Android выпадает из сборки, остальное собирается как обычно.

## Клонирование и запуск

```bash
git clone https://github.com/Kitty-Hivens/Nexira.git
cd Nexira

# Запуск в режиме разработки
./gradlew :apps:legacy-app:run

# Тесты одного модуля
./gradlew :engine:client-launcher:test
```

Все модули с тестами перечислены в `.github/workflows/tests.yml`: это та самая команда, которую запускают проверки пул-реквестов.

## Сборка релизных артефактов

```bash
# Windows: образ приложения jpackage, из него Inno Setup (setup.iss) делает установщик
./gradlew :apps:legacy-app:customJpackageImage

# macOS: DMG
./gradlew :apps:legacy-app:customDmg

# Linux: uber JAR, который scripts/build-appimage.sh упаковывает в AppImage
./gradlew :apps:legacy-app:packageReleaseUberJarForCurrentOS

# Android: APK
./gradlew :apps:android-app:assembleRelease
```

Упаковка запускается на той системе, под которую собирается: образ для Windows собирается на Windows, DMG на macOS.

## CI / Pipeline релизов

Релизы собирает `.github/workflows/build_release.yml` при пуше тега (`v*.*.*`).

Процесс:
1. Запуск тестов. Сборка падает, если хоть один тест не прошёл.
2. Параллельная сборка установщика и Portable ZIP для Windows, AppImage для Linux, DMG для macOS и APK для Android.
3. Генерация контрольных сумм SHA256.
4. Публикация релиза GitHub с описанием из `CHANGELOG.md`.

Ночные сборки делает `.github/workflows/nightly.yml`, каждую ночь из ветки разработки.

## Библиотека resvg

Векторные картинки, а это каждый значок в описании сборки или мода, рисует resvg через `java.lang.foreign`, и библиотека едет вместе с лаунчером, а не ожидается на машине. Сборка под ту платформу, для которой собирают, кладётся в jar самого `:modules:vector-resvg` и при первом обращении распаковывается в системный каталог кеша.

```bash
# Собрать библиотеку для этой машины и упаковать её вместо выложенной
tools/build-resvg.sh /tmp/resvg
./gradlew :apps:legacy-app:run -PresvgBundleDir=/tmp/resvg

# Не класть библиотеку вовсе, пусть лаунчер ищет копию на машине
./gradlew :apps:legacy-app:run -PresvgBundle=off

# Проверить, что сборка её действительно несёт. Релизные задания спрашивают это до упаковки.
./gradlew :modules:vector-resvg:verifyResvgBundle
```

Выкладываемые сборки делает `.github/workflows/resvg-natives.yml`: запускается руками, прогоняет каждый бинарник через живой пробник самого провайдера на той платформе, где он будет работать, и выкладывает в скользящий релиз `resvg-natives-<версия>`. После пересборки запусти `./gradlew :modules:vector-resvg:refreshBundleChecksums` и прочитай диф `bundle-checksums.txt`: сдвинувшаяся строка это изменившаяся библиотека.

Откуда берётся библиотека во время работы, по порядку: путь из `nexira.resvg.library` (или `NEXIRA_RESVG_LIBRARY`), сборка внутри jar, затем то, что установлено на машине. Лаунчер, собранный без неё, на машине без своего resvg векторных картинок не рисует и говорит об этом одной строкой в логе.

## Замечания по платформам

:::note[AppImage на Linux]
Собирается скриптом `scripts/build-appimage.sh` через `appimagetool` с рантаймом от `jlink`, а не встроенной упаковкой Compose. Смотри job `build-linux` в `build_release.yml`.
:::

:::note[Рантайм на Windows]
`jlink` берёт нативные файлы рантайма из jmods JDK без подписи. Сборка заменяет каждый из них подписанной копией из `bin` того же JDK, если это тот же файл без учёта подписи, поэтому рантайм уходит с подписями поставщика JDK.
:::
