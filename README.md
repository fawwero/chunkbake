# ChunkBake

[![Minecraft](https://img.shields.io/badge/Minecraft-26.x%20(26.4)-brightgreen.svg)](https://www.minecraft.net/)
[![Loader](https://img.shields.io/badge/Loader-Fabric-blue.svg)](https://fabricmc.net/)
[![License](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

Мод для **Minecraft (Fabric)** для быстрой спиральной предпрогрузки **1024 чанков** вокруг игрока по нажатию одной клавиши (**`F8`**), с поддержкой одиночной игры, LAN и выделенных Fabric-серверов.

---

## Возможности (RU)

- **Одна клавиша — `F8`** (переназначается в настройках управления, категория `ChunkBake`).
- **Экран блокировки во время генерации:** при запуске блокируется управление (включая `ESC`, активна только `F8`), камера опускается ровно в пол (`pitch = 90°`), клиентская прорисовка временно падает до `2` чанков, а на экране отображается плашка **«Не двигайтесь, майнкрафт прогружает чанки»** с прогрессом, счётчиком новых/готовых чанков и таймером.
- **Безопасная спиральная генерация:** до `4` чанков за тик с лимитом `25 мс/тик` — сервер и клиент не зависают, а повторное нажатие **`F8`** мгновенно останавливает генерацию, сохраняет уже готовые чанки и возвращает управление.
- **Работает на серверах (`environment: "*"`):** использует пакеты `chunkbake:toggle` (C2S) и `chunkbake:status` (S2C) через `fabric-networking-api-v1`. На выделенных серверах запускать предпрогрузку могут только **операторы (OP)**.
- **Потолок прорисовки: 128 чанков.**

### Установка

1. Установи **Fabric Loader** (`>= 0.19.0`) и **Fabric API**.
2. Положи `chunkbake-fabric-26.x.jar` в папку `mods`.
3. **Для мультиплеера:** установи **этот же JAR** и в папку `mods` сервера, затем перезапусти сервер.

### Совместимость с версиями 26.x

В `fabric.mod.json` указан диапазон `"minecraft": ">=26.1"`, но код скомпилирован и проверен на **Minecraft 26.4 (JDK 25)**. В `ChunkBake` используются новые GUI-методы 26.4 (`GuiGraphicsExtractor`, `Minecraft#setScreenAndShow`), поэтому на более старых `26.1`–`26.3` может потребоваться отдельная сборка через ветку или Stonecutter.

### Сборка из исходников

```bash
gradle build
```

Требуется **JDK 25** и **Gradle 9.8+**. Готовый файл появится в `build/libs/`.

---

## Features (EN)

- **Single hotkey (`F8`, rebindable):** locks controls, tilts camera straight down (`pitch = 90°`), drops client render distance to `2` during baking, and shows a live progress overlay.
- **Throttled outward spiral pre-generation** of `1024` chunks (`4 chunks/tick`, `25 ms/tick` budget) so pressing `F8` always cancels cleanly and saves completed chunks immediately.
- **Client + Dedicated Server support** via Fabric Networking (`chunkbake:toggle` / `chunkbake:status`). Restricted to OPs on dedicated servers.
- **128-chunk render distance cap.**

### License

MIT © [fawwero](https://github.com/fawwero)
