# file-picker-android

Отвечает на `file-picker-api` на телефоне системным окном выбора.

## Использование

Добавьте в сборку `nexira.file.picker.android`. До первого выбора activity должна вызвать `FileKit.init(this)`.

## Что нужно знать

- **У файла от поставщика документов нет пути.** `path` равен null, а читается файл через `openStream()`.
