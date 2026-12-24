# file-picker-api

Просит человека выбрать файлы или папку и читает выбранное.

## Использование

```kotlin
val pick = rememberScopedCommand(FilePickerKeys.Pick)

scope.launch {
    val picked = pickFiles(pick, FileRequest(title = title, extensions = listOf("zip"))).getOrElse { failure ->
        // Диалог не открылся. Об этом нужно сказать.
        return@launch
    }
    val file = picked.firstOrNull() ?: return@launch
}
```

Назовите `nexira.file.picker` в том, чем модуль пользуется. На десктопе отвечает `file-picker`, на телефоне `file-picker-android`.

## Что нужно знать

- **Пустой список это отмена, а ошибка это диалог, который не открылся.**
- **`pick` равен null, если сборка не открывает диалогов.** Кнопку нужно выключить.
- **У выбранного файла может не быть пути**, например на телефоне. Читайте его через `openStream()` или положите на диск через `PickedCopies`.
- **Отмена вызвавшего прекращает ожидание, а не диалог.** Ни одна система не умеет забирать диалог обратно.
