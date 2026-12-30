# Gowo Desktop

Неофициальный клиент Gowo для macOS на Rust и Tauri. Открывает каталог [Gowo](https://gowo.io/) в WebKit и включает сетевую и косметическую блокировку рекламы по правилам из Jitsi Companion.

## Установка

Скачайте архив для Apple Silicon из [Releases](https://github.com/VolodyaGG/gowo-desktop/releases), распакуйте и переместите `Gowo Desktop.app` в «Программы». Требуется macOS 12.3 или новее. Пакет подписан локальной подписью и не нотарифицирован Apple.

- **⌘1** открывает каталог.
- **⌘R** обновляет страницу.
- **⌘⇧V** открывает HTTPS-приглашение Gowo из буфера обмена.
- Полноэкранный режим плеера разворачивает видео внутри окна. **Esc** возвращает обычный вид.

Данные входа принимает сайт Gowo. В приложении поддерживается вход по email и паролю. Всплывающие окна Google OAuth отключены.

## Сборка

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
