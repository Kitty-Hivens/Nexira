# playback-skinema

Отвечает на `playback-api` через skinema. Положите его в runtime classpath сборки вместе с нативными библиотеками skinema для платформы. Его находит `PlaybackEngine.found`, больше его никто не называет.

Звук уходит через `audio-api`. Если провайдера звука нет, skinema открывает свою линию.
