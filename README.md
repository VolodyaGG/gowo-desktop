# Gowo Desktop

Неофициальный клиент Gowo для macOS на Rust и Tauri. Открывает каталог [Gowo](https://gowo.io/) в WebKit и включает сетевую и косметическую блокировку рекламы по правилам из Jitsi Companion.

## Установка

Скачайте архив для Apple Silicon из [Releases](https://github.com/VolodyaGG/gowo-desktop/releases), распакуйте и переместите `Gowo Desktop.app` в «Программы». Требуется macOS 12.3 или новее. Пакет подписан локальной подписью и не нотарифицирован Apple.

- **⌘1** открывает каталог.
- **⌘R** обновляет страницу.
- **⌘⇧V** открывает HTTPS-приглашение Gowo из буфера обмена.
- Полноэкранный режим плеера разворачивает видео внутри окна. **Esc** возвращает обычный вид.

Данные входа принимает сайт Gowo. В приложении поддерживается вход по email и паролю. Всплывающие окна Google OAuth отключены.

## Android TV

[APK для Android TV](https://github.com/VolodyaGG/gowo-desktop/releases/tag/android-tv-v0.1.4) рассчитан на Android 6.0 и новее с системным WebView. Установите APK вручную или через ADB, затем откройте **Gowo TV** в списке приложений телевизора.

```bash
adb install -r gowo-tv-0.1.4.apk
```

- **Каталог** возвращает на главную страницу Gowo.
- **Приглашение** открывает поле ввода ссылки на комнату.
- **Курсор** включает указатель для веб-элементов, которые не получают фокус. Стрелки перемещают указатель, **OK** нажимает, **Назад** выключает режим.
- **Назад** закрывает полноэкранный плеер или возвращает к предыдущей странице.

ТВ-оболочка на Java использует Android WebView и тот же встроенный список блокировки, что и клиент на Rust для macOS. Android WebView применяет сетевые правила к исходным запросам ресурсов и запросам service worker на Android 7.0+. Перехват не видит URL назначения после перенаправления.

Для сборки нужны JDK 17, Gradle 8.13, Android SDK Platform 36 и Build Tools 35.0.0. Укажите путь к SDK через `ANDROID_HOME`.

```bash
gradle -p android-tv :app:testReleaseUnitTest :app:assembleRelease
```

Неподписанный APK появится в `android-tv/app/build/outputs/apk/release/`. Для локальной установки можно собрать `:app:assembleDebug` с отладочной подписью.

## Сборка macOS

Нужны macOS, Rust 1.93+, Xcode Command Line Tools и Python 3.

```bash
cargo test --locked
./build-macos.sh
```

Приложение появится в `dist/Gowo Desktop.app`. Исполняемый файл находится в `Contents/MacOS/gowo-desktop` внутри пакета.

Для локальной сборки с расширенным списком укажите папку распакованного AdBlock. Сборка перенесёт совместимые сетевые правила и их лицензии в пакет приложения.

```bash
GOWO_ADBLOCK_RESOURCES=/path/to/unpacked/adblock ./build-macos.sh dist/with-adblock
```
