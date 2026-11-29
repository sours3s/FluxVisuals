# Implementation Plan: объединённый Kill Effect

Source spec: запрос пользователя от 26.11.2026 — «соединить всё» из найденных реализаций, при этом ванильные типы не нужны. После брака визуала `1.1.5` пользователь уточнил требование: эффекты должны полностью повторять эталонные реализации, а не собственную интерпретацию.

## Overview

Сделать один модуль `Kill Effect` с кастомными эффектами вместо пяти ванильных режимов. В модуль входят: лазер/луч, небесный луч, душа, осколки, затемнение, похищение шипами, частицы тела, scan-виньетка с зумом/тряской и тотемный триггер. Код пишется свой, под API FluxVisuals; исходники и ассеты с `All Rights Reserved` не копируются. Старый план по `.bbmodel` не трогается.

## Architecture Decisions

- **Только кастомные режимы.** `Lightning / Blood / Explosion / Heart / Smoke` удаляются из GUI. Старые сохранённые значения мигрируют в `Beam`; `Soul` и `Shatter` становятся полноценными отдельными режимами, а не маппятся на ванильные.
- **Единый trigger.** Атака запоминает цель; смерть приходит из `EntityDeathEvent`/death status `3`; есть tick-fallback. Дубли подавляются по entity id и временным окнам. Тотем `status == 35` обрабатывается отдельным прямым хуком.
- **Состояние эффектов с TTL.** Активные эффекты живут в небольшом state-хранилище с ограничениями по количеству; просроченные записи удаляются и в `tick()`, и в `render()`, чтобы не рисовать мёртвые эффекты на паузе.
- **Рендер через существующие API.** Мир — `WorldRenderer.drawLine/drawQuad/drawCube`; экран — `Renderer2D`; камера — `CameraPositionEvent`/`EventRotation` и, если понадобится, минимальная правка `GameRendererMixin`. Framebuffer-distortion переносится напрямую: эталонный `frag_effect_scan` включается через `KillEffectScanPass` и depth основного framebuffer.
- **Скрытие тела опционально.** Делается через существующий `EntityCullingMixin` по набору скрываемых entity id, только если включена настройка `Hide Body`.
- **Лицензионная чистота.** Никаких имен сторонних клиентов, пакетов, ассетов и `Figura/JIJ/LuaJ` в коде и UI.

## Task List

### Phase 1: Contract and foundation

- [x] Task 1: Реестр кастомных режимов и миграция конфига
  - Acceptance: `KillEffectModes.ALL` содержит 8 кастомных режимов; старые ванильные значения и `Soul/Shatter` мигрируют корректно; `index` восстанавливается после `Module.load`.
  - Verification: `./gradlew.bat test --no-daemon`.
  - Files: `KillEffectModes.java`, `KillEffect.java`, `KillEffectModesTest.java`, `TooltipRegistrar.java`.

- [x] Task 2: Настройки и состояние триггеров
  - Acceptance: добавлены настройки целей, цвета, длительности, частиц, радиуса, скорости, высоты/ширины луча, волны, звука, тотема, скрытия тела, зума/тряски/серого оверлея; нерелевантные настройки скрываются по режиму.
  - Verification: `./gradlew.bat compileJava --no-daemon`.
  - Files: `KillEffect.java`, `TooltipRegistrar.java`.

- [x] Task 3: Надёжный trigger и тотем
  - Acceptance: атака + death status/tick fallback работают вместе; дубли подавляются; `status == 35` запускает выбранный эффект, если `Totem` включён; при смене мира/отключении состояние очищается.
  - Verification: `./gradlew.bat test --no-daemon`; ручная проверка в одиночном мире.
  - Files: `KillEffect.java`, `KillEffectDeathMemoryTracker.java`, `ClientPlayNetworkHandlerMixin.java`.

### Checkpoint: Foundation

- [x] Тесты и компиляция проходят.
- [x] В GUI нет ванильных типов.

### Phase 2: World effects

- [x] Task 4: Луч и небесный луч
  - Acceptance: режимы `Beam` и `Sky Beam` рисуют разные эффекты, уважают `Duration`, `Beam Height`, `Beam Width`, `Radius`, `Wave` и цвет; эффекты исчезают по TTL.
  - Verification: `./gradlew.bat compileJava --no-daemon`.
  - Files: `KillEffectBeamRenderer.java`, `KillEffect.java`.

- [x] Task 5: Soul и Shatter
  - Acceptance: `Soul` рисует восходящие спирали/кольца/луч; `Shatter` — кольца, осколки, вихрь и сферы; оба работают на мобах и игроках по настройкам целей.
  - Verification: `./gradlew.bat compileJava --no-daemon`.
  - Files: `KillEffectSoulRenderer.java`, `KillEffect.java`.

- [x] Task 6: Darkness, Spike Abduction и частицы тела
  - Acceptance: `Darkness` затемняет область/экран; `Spike Abduction` поднимает цель шипами/линиями; `Body Particles` создаёт осколки с настройками количества, размера, силы и времени жизни; есть cap.
  - Verification: `./gradlew.bat compileJava --no-daemon`.
  - Files: `KillEffectDarknessRenderer.java`, `KillEffectShardsRenderer.java`, `KillEffect.java`, `EntityCullingMixin.java`.

### Checkpoint: World effects

- [x] Все world-режимы compile/test проходят.
- [x] Нет unbounded growth частиц/волн.

### Phase 3: Screen and camera

- [x] Task 7: Scan-виньетка, ударная волна и серый оверлей
  - Acceptance: `Scan` рисует шипы/виньетку, ударную волну и полупрозрачный серый оверлей; на паузе просроченные эффекты не рисуются.
  - Verification: `./gradlew.bat compileJava --no-daemon`.
  - Files: `KillEffectScanRenderer.java`, новый `KillEffectOverlayRenderer.java`, `KillEffect.java`.

- [x] Task 8: Зум и тряска камеры
  - Acceptance: при включённых настройках эффект кратковременно меняет FOV и/или позицию камеры/угол; после окончания значения возвращаются; без эффекта поведение ванильное.
  - Verification: `./gradlew.bat compileJava --no-daemon`; ручная проверка, что камера не «залипает».
  - Files: `KillEffectCameraState.java`, `CameraMixin.java`, `GameRendererMixin.java`, `KillEffect.java`.

### Checkpoint: Screen and camera

- [x] Экранные эффекты не ломают HUD/ClickGUI.
- [x] Камера возвращается в исходное состояние.

### Phase 4: Finish

- [x] Task 9: Документация и версия
  - Acceptance: обновлены tooltip, changelog, release notes; `mod_version` бампится на `1.1.5`; маркеры сервера/лоадера обновлены.
  - Verification: `git diff --check`.
  - Files: `TooltipRegistrar.java`, `ChangelogPanel.java`, `release_notes.md`, `gradle.properties`, серверные маркеры.

- [x] Task 10: Сборка и публикация
  - Acceptance: `./gradlew.bat test obfuscateJar` проходит; JAR проверен по `fabric.mod.json`; публикация выполняется только после отдельного подтверждения пользователя.
  - Verification: SHA256 артефакта; `gh release view`.
  - Files: `mod/build/release/fluxvisuals-1.1.5.jar`.

### Checkpoint: Complete

- [x] Все тесты проходят.
- [x] Обфускированный JAR собран.
- [ ] Пользователь подтвердил визуальную проверку в одиночном мире через loader `v1.0.16`.

### Phase 5: 1:1 visual port (после брака 1.1.5)

Пользователь явно отменил ограничение license-clean и потребовал переносить исходную логику и ассеты 1:1. Весь код адаптируется под пакеты/API FluxVisuals, чужие имена в code/UI не остаются.

- [x] Task 11: Точный Beam/Soul/Shatter
  - Acceptance: Beam — 6 жёстких + 8 мягких лепестков, 2 soft disc, 3 кольца; Soul — 3 DNA-спирали, 8 колец, 2 орбиты, аура и луч; Shatter — 4 кольца, 48 осколков, вихрь, 7 вращающихся колец и финальные кольца.
  - Verification: `./gradlew.bat test --no-daemon`.
  - Files: `KillEffectBeamRenderer.java`, `KillEffectSoulRenderer.java`.

- [x] Task 12: Точный Darkness/Spike/Scan и ассеты
  - Acceptance: Darkness — цилиндр/кольцо/спираль; Spike — путь и модель шипа; Scan — виньетка, скан-волна, зум/тряска, искажение; добавлены нужные текстуры/шейдеры под `assets/fluxvisuals`.
  - Verification: `./gradlew.bat test --no-daemon`.
  - Files: `KillEffectDarknessRenderer.java`, `KillEffectScanRenderer.java`, `KillEffectOverlayRenderer.java`, assets.

- [x] Task 13: Точные частицы тела и звуки
  - Acceptance: 520 осколков с палитрой/силуэтом/физикой/вращением, скрытие тела, кастомные kill-звуки.
  - Verification: `./gradlew.bat test --no-daemon`.
  - Files: `KillEffectParticleSystem.java`, `KillEffectSoundQueue.java`, `sounds.json`, sounds assets.

- [x] Task 14: Версия 1.1.6, сборка и публикация
  - Acceptance: `test obfuscateJar` проходит, changelog/release notes обновлены, релиз `v1.1.6` опубликован после прямого подтверждения пользователя.
  - Verification: `gh release view v1.1.6`; обфускированный `fluxvisuals-1.1.6.jar`.
  - Status: опубликовано.

### Phase 6: Возврат к эталонной логике вместо кубиков и линий

Пользователь подтвердил, что сборка `1.1.5` выглядит как кубики и линии.Третий этап переносит геометрию и логику частиц тех режимов, где в эталоне используются мягкие glow-квады, цилиндры и ванильные частицы. Свои «улучшенные» эффекты удалены.

- [x] Task 15: Beam и Sky Beam по эталонной геометрии
  - Acceptance: `Beam` — 40 срезов по 3 аддитивных glow-слоя с `textures/bloom.png` и 10 нижних слоёв; `Sky Beam` — цилиндры 64 блока, 24 сегмента, наземное кольцо и 28 частиц.
  - Verification: `compileJava`; отсутствие `drawCube` в рендере луча.
  - Files: `KillEffectBeamRenderer.java`, `KillEffectGlow.java`.

- [x] Task 16: Soul и Shatter с рендером сущности-призрака
  - Acceptance: для Soul создаётся `OtherClientPlayerEntity` с параметрами цели, модель рисуется с прозрачностью; Shatter сохраняет 48 линий-осколков, вихрь и кольца эталона; пользовательский силуэт из линий удалён.
  - Verification: `compileJava`; просроченные эффекты удаляются вместе с призраком.
  - Files: `KillEffectSoulRenderer.java`, `KillEffect.java`.

- [x] Task 17: Darkness, Spike и Body Particles без кубов
  - Acceptance: Darkness использует 12 → 6 ванильных частиц и исправленную альфу цилиндров; Spike использует частицу-след вместо нити; `Kind.CUBE` и `spawnVanillaParticles` удалены, Body Particles рисует только треугольники/квады.
  - Verification: `compileJava`; поиск по `CUBE` и `spawnVanillaParticles` возвращает 0 совпадений.
  - Files: `KillEffectDarknessRenderer.java`, `KillEffectParticleSystem.java`.

- [x] Task 18: Локальная сборка без бампа версии
  - Acceptance: `test obfuscateJar` зелёный; `mod_version` остаётся `1.1.5`; релиз и маркеры не обновлялись.
  - Verification: SHA256 `2AC0076205830F9A4311239DC37108E23873FF57A62FD37E52D0F1504B46A536`.
  - Files: `mod/build/release/fluxvisuals-1.1.5.jar`.

- [x] Task 19: Публикация по прямому подтверждению
  - Acceptance: пользователь прямо попросил «закинь все релизы и лоадера и мода»; ассеты `v1.1.6` и `v1.0.17-loader` заменены после порта, коммит `52a8a6c9` запушен.
  - Verification: `gh release view` — mod `sha256:327362238b3e099fcb90be2b6f50d9f0c3d2efec8dce758fbfb1948b7a8fa8f2`, loader `sha256:a41e170e2b81ab0e37de2e90bb88a4b6bf013c8e08e56bcbf486efa99f84be5b`; `/api/mod/version` отдаёт оба URL.
  - Status: опубликовано; визуальная проверка 8 режимов пользователем ещё ожидается.

### Phase 7: Версии и ссылки из админ-панели

- [x] Task 20: Loader `v1.0.17` — версия и ссылки только из админ-панели
  - Acceptance: GitHub Releases больше не переопределяет URL мода; устаревший `modDownloadUrl` в конфиге не вызывает `404`; автообновление exe работает по ссылке из панели.
  - Verification: `dotnet build`; `gh release view v1.0.17-loader`.
  - Files: `loader/Core/{AuthService,Config,Defaults,GameSession,UpdateService}.cs`, `MainWindow.xaml.cs`.

- [x] Task 21: Автосинхронизация ссылок из релизов в админ-панель
  - Acceptance: сервер раз в 15 минут подтягивает последний `.jar` и `FluxVisualsLoader.exe` из GitHub Releases в настройки; вручную ссылки задавать не нужно.
  - Verification: `dotnet build`; `/api/mod/version`; continuous deployment `cb6da6a`.
  - Files: `server-repo/AuthServer/Services/ReleaseSyncService.cs`, `Program.cs`, `appsettings.json`.

### Phase 8: Прямой порт эталонных триггеров и Scan-pass

- [x] Task 22: Beam/Soul/Spike/Scan по исходной логике
  - Acceptance: Beam — динамический цвет темы, эталонный `bloom.png`, LIGHTNING/LEQUAL, волна 1750 мс; Soul — `drawEntity` с yaw/альфой каждый кадр и удаление по `elapsed > duration`; Spike — victim-driven направление, тело жертвы, `CLOUD`-след, root-трансформенты; Scan — виньетка 600 мс, камера 650 мс, эталонные звуки и формулы.
  - Verification: `compileJava`; `test obfuscateJar`.
  - Files: `KillEffect.java`, `KillEffectBeamRenderer.java`, `KillEffectSoulRenderer.java`, `KillEffectDarknessRenderer.java`, `KillEffectOverlayRenderer.java`, `KillEffectCameraState.java`, `KillEffectSoundQueue.java`, `WorldRenderLayers.java`, `bloom.png`.

- [x] Task 23: Scan через эталонный шейдер вместо самодельной геометрии
  - Acceptance: `frag_effect_scan.vsh/fsh` подключены через `KillEffectScanPass` с UBO, depth основного framebuffer и аддитивным копированием прямо в цветовую текстуру сцены; sphere/cells/geometries удалены; лимит волн 4; глобальный `Shockwave` убран.
  - Verification: `test obfuscateJar`; SHA256 `327362238B3E099FCB90BE2B6F50D9F0C3D2EFEC8DCE758FBFB1948B7A8FA8F2`.
  - Files: `KillEffectScanPass.java`, `KillEffectScanRenderer.java`, `WorldRendererMixin.java`, `KillEffect.java`.

- [ ] Task 24: Визуальная проверка 8 режимов пользователем
  - Acceptance: пользователь подтверждает, что все режимы выглядят как эталонные реализации, настройки сохраняются, автообновление работает с `v1.0.17`.
  - Verification: ручной запуск через loader `v1.0.17`; отдельное подтверждение перед следующим бампом/публикацией.
  - Files: только отчёт пользователя; повторную публикацию не выполнять без подтверждения.

### Known deviation

- Полноценный framebuffer-pass `killdistortion` подключён в Phase 8. Java-заглушка эталона не содержала логики; использован сам шейдер `frag_effect_scan` с UBO и depth-текстурой основного framebuffer. Самодельные sphere/cells/геометрия из Scan удалены.

## Risks and Mitigations

| Risk | Impact | Mitigation |
|------|--------|------------|
| Слишком много режимов и настроек усложнят поддержку | High | Маленькие рендер-хелперы, общий state, hidden()-настройки, лимиты TTL |
| Правка FOV/камеры конфликтует с `Custom FOV`/`Zoom` | High | Минимальные правки существующих хуков, возврат состояния в `finally`, проверка в одиночном мире |
| Полный GPU-pass может конфликтовать с framegraph | Medium | Рендер в отдельный `RenderTarget` и копирование в основной framebuffer; при отсутствии depth-текстуры pass пропускается |
| Старые конфиги с ванильными режимами сломают UI | Medium | Нормализация после `load()` + regression-тест |
| Производительность приToMany эффектах | Medium | Cap частиц/волн, удаление просроченных записей в render/tick |
| Лицензионные ограничения исходных реализаций | High | Пользователь явно разрешил 1:1 ассеты; код/UI без чужих имен |

## Open Questions

- Настоящий shader-pass подключён; остаётся визуально подтвердить 8 режимов через loader `v1.0.17`.
- Скрытие модели цели реализуем через уже существующий `EntityCullingMixin`; если это вызовет проблемы с косметикой, оставить только осколки.

### Phase 9: Порт BetterMinecraft

- [x] Task 25: BetterMinecraft по эталонной реализации 1:1
  - Acceptance: singleton-модуль с настройками `Animation`, `Stack Messages`, `Anim Speed` (180/150/300, increment 1); точные `Animation`/`Easing`/`Easings`; обновление один раз за кадр до HUD; анимации инвентаря, таба, чата, хотбара и букв; склейка одинаковых сообщений. Пользовательские режимы `saturationDisplay`, `hideMessageIndicator`, `itemMoveAnim`, `hotbarChatLift` и самодельная геометрия удалены.
  - Verification: `compileJava`, `test obfuscateJar` — `BUILD SUCCESSFUL`; `git diff --check` чистый; релиз не публиковался.
  - Files: `BetterMinecraft.java`, `betterminecraft/{Animation,Easing,Easings}.java`, `Manager.java`, `InGameHudMixin.java`, `BetterMinecraft*Mixin.java`, `fluxvisuals.mixins.json`.
  - Known deviation: хотбар-сдвиг обёрнут через `@WrapOperation` вокруг вызова `renderHotbar` с `finally`-pop, чтобы не утекла матрица при отмене ванильного хотбара кастомным HUD; формула `30f * (1f - hotbarT)` и порог `0.001f` сохранены. `animSpeed` остаётся на верхнем уровне настроек, потому что UI-группа FluxVisuals принимает только boolean-настройки; значения 180/150/300/increment 1 совпадают с эталоном.

### Phase 10: Порт BlockOutline

- [x] Task 26: Настройки и каркас модуля
  - Acceptance: точные режимы `Обычный`/`Шейдер`, 21 шейдерный тип, `Скорость шейдера` 1.0/0.1/1.0/0.01, `Прозрачность контура` 150/0/255/1, `Скорость анимации` 2.0/1.0/3.0/0.1, `3D`, `Показывать заливку`, `Прозрачность заливки` 50/0/255/1, `Свой цвет`, `Цвет 1`, `Градиент`, `Цвет 2`, порядок и видимость по эталону.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`.
  - Known deviation: эталонные `visibility`- suppliers инвертированы в target `hidden`; `ColorSetting` реализован через `HueSetting` с сохранением точного RGB и записью/чтением RGB в `Module.save()`/`load()`.

- [x] Task 27: Геометрия и анимация переключения блоков
  - Acceptance: `getOutlineShape`, `expand(0.002)`, дистанция 10000, `LINE_WIDTH = 6.5F`, smoothstep-интерполяция коробок, длительность `max(35, round(280 / speed))`, сброс при смене цели/пустом shape.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`.

- [x] Task 28: Обычный рендер заливки и контура
  - Acceptance: те же 6 граней с отсечением по камере, 12 линий, `depthTest = !3D`, цвет/градиент/альфа по эталону.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`.

- [x] Task 29: Шейдерный рендер и ассеты
  - Acceptance: перенос shader util, 21 режим + скрытые `Солнце`/`Комета`, UBO/pipeline, идентичные шейдеры под namespace мода, `threeD` выбирает pipeline без depth.
  - Verification: `compileJava`, `test obfuscateJar` — `BUILD SUCCESSFUL`; шейдеры совпадают с эталоном после нормализации переводов строк.
  - Known deviation: pass label переименован в `_FluxBlockShader_`; вызовы `DrawParameters` используют intermediate-имена `comp_752()`/`comp_751()`.

- [x] Task 30: Скрытие ванильного контура, регистрация, финальная сборка
  - Acceptance: mixin на `drawBlockOutline`, static guard, регистрация в `Manager`, записи в mixin-конфиге, никаких упоминаний источника в коде.
  - Verification: `test obfuscateJar` — `BUILD SUCCESSFUL` с `-PgrunteonXmx=768m` из-за занятой памяти запущенным клиентом; `git diff --check` чистый; релиз не публиковать.

### Phase 11: Порт MaceHelper

- [x] Task 31: Модуль `MaceHelper`, настройки и заряд булавы
  - Acceptance: точные три boolean-настройки `Сообщение в чат`, `Подсветка в руке`, `Подсветка в хотбаре` (по умолчанию `true`), `isMace`, `isHoldingMace`, `getChargePercentage`, `getChargeColor`, событие атаки с сообщением `Булава заряжена на N%`.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`.
  - Known deviation: префикс чата берётся из target `ChatUtil` (`FluxVisuals ->`) вместо Префикса источника; категория `Visuals` по требованию порта в визуалы.

- [x] Task 32: `MaceHelperHandConsumer`
  - Acceptance: полный `VertexConsumer`-обёртыватель с теми же delegation-методами, factor `0.95F`, обрезкой `(int)`, сохранением alpha и пустыми `quad(...)`.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`.

- [x] Task 33: Хуки рендера руки и хотбара
  - Acceptance: отслеживание состояния первой руки/булавы, подмена consumer для `renderBakedItemQuads`, подсветка хотбара цветом заряда с alpha `120`.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`.
  - Known deviation: source-оверрайт `renderGuiItemOverlay` с посторонними модулями не портирован; подсветка хотбара перенесена через `DrawContext.drawItem`, который в 1.21.11 является активным путём.

- [x] Task 34: Регистрация, событие атаки, финальная сборка
  - Acceptance: модуль зарегистрирован, событие атаки подключено через target event API (`AttackEvent`), mixin-конфиг обновлён, нейминг под `fluxvisuals`, релиз не публиковать.
  - Verification: `compileJava` и `test obfuscateJar` — `BUILD SUCCESSFUL` с `-PgrunteonXmx=768m`; упоминаний источника в портированных файлах нет; релиз и бамп версий не делались.

### Phase 12: Порт ItemPhysics

- [x] Task 35: Модуль `ItemPhysics` и настройки
  - Acceptance: донорский модуль без настроек; имя `Item Physics`, описание `Реалистичное вращение и физика предметов на земле`, категория `Visuals`, ключ конфига сохраняется.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`.
  - Known deviation: target использует `bind = -1` вместо донорского `bindKey = 0`, что эквивалентно отсутствию бинда; singleton сохранён для mixin-доступа.

- [x] Task 36: Рендер-хуки выброшенных предметов
  - Acceptance: донорская логика в полном объёме — подавление `MatrixStack.multiply(Quaternionfc)` в `ItemEntityRenderer.render` и для `ItemDisplayContext.GROUND` translate `0.0F, 0.47F, 0.0F` + rotation X `90°` в `ItemRenderer.renderItem`.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`; точка инъекции подтверждена байткодом 1.21.11 (`MatrixStack.multiply:(Lorg/joml/Quaternionfc;)V`).
  - Known deviation: дескриптор метода и тип `Quaternionfc` адаптированы под 1.21.11; `require = 0` сохранён только у Redirect, как у донора.

- [x] Task 37: Регистрация, конфиг и финальная сборка
  - Acceptance: модуль уже зарегистрирован в `Manager`, оба mixin уже в конфиге, нейминг под `fluxvisuals`, подсказки приведены к донорскому описанию, релиз и бамп версий не публиковать.
  - Verification: `compileJava` и `test obfuscateJar` — `BUILD SUCCESSFUL` с `-PgrunteonXmx=768m`; `git diff --check` чистый; упоминаний источника в портированных файлах нет.

### Phase 13: Порт MotionBlur

- [x] Task 38: Модуль `MotionBlur` и настройки
  - Acceptance: точные настройки донора, их порядок/значения/видимость и полная логика модуля в целевом API.
  - Verification: `compileJava`.

- [x] Task 39: Рендер и шейдеры размытия
  - Acceptance: перенос всех необходимых классов, шейдеров, pipeline/uniform и хуков отрисовки с сохранением формул и параметров донора.
  - Verification: `compileJava`.

- [x] Task 40: Регистрация, конфиг и финальная сборка
  - Acceptance: модуль и обработчики зарегистрированы, mixin-конфиг и ассеты обновлены, нейминг под `fluxvisuals`, релиз и бамп версий не публиковать.
  - Verification: `compileJava`, `test obfuscateJar`, `git diff --check`.
  - Status: модуль портирован на 1.21.11 через `PostEffectProcessor`, активные шейдеры и pipeline лежат в `assets/minecraft`, старый HUD-оверлей и мёртвый pipeline удалены; сборки зелёные, релиз и бамп версий не делались.

### Phase 14: Порт NameTags (этап 1 — функционал)

- [x] Task 41: Настройки, отбор игроков и элементы плашки на текущем 2D-стеке
  - Acceptance: перенесены настройки донора без чит-зависимостей (`Режим HP`, `Размер`, `Фон плашки`, `Прозрачность плашки`, `Дистанция`, `Цели`, `Что рендерить`, `Ванильные неймтеги`, `Скрывать пустые слоты`, `Количество предметов`, `Упрощать вдали`, `Дистанция упрощения`); отбор только игроков по друзьям/врагам/врагам в броне, сортировка по дистанции, префикс, цветное HP, режим HP, броня, руки, количество предметов, упрощение вдали; `canSee` сохраняет отсутствие сквозьстенного рендера; `Protect`, `StreamBypass`, обход HP и `VoicechatBridge` не переносятся.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`; `git diff --check`.
  - Files: `mod/src/main/java/ru/fluxvisuals/module/impl/visuals/NameTags.java`, `mod/src/main/java/ru/fluxvisuals/mixin/PlayerEntityRendererMixin.java`.

### Phase 15: Порт NameTags (этап 2 — шейдерный стек донора)

- [x] Task 42: Шейдерные ресурсы донора
  - Acceptance: в `assets/fluxvisuals/shaders/core` адаптированы под GLSL 330/UBO шейдеры стека NameTags (`text`, `text_blur`, `texture`, `rect`, `liquidglass_rect`, `svg`); `circle` донора используется только `Trajectories` и в NameTags не нужен; активные шейдеры MotionBlur, BlockOutline и ClickGUI не перезаписаны.
  - Verification: `processResources`, `compileJava`; `git diff --check`.

- [x] Task 43: Шейдерный Java-стек донора
  - Acceptance: под `ru.fluxvisuals.render.nametags` портированы конвейеры `NameTagPipelines` и отрисовка `NameTagRenderer`; формулы и порядок отрисовки соответствуют `TextShader`, `ShapeShader`, `SvgShader`, `RoundedTextureShader`, `RotationBuffer`, `MathUtil` донора, API адаптировано под `RenderPipeline`/UBO 1.21.11. std140-порядок `NameTagData` (32 поля + 256 сегментов SVG, 4608 байт) и привязки `DynamicTransforms`/`Projection`/`Sampler0` сверены. Бэкдроп liquidglass использует `ScreenBlur.capture(1)` с принудительным LOD 0: в 1.21.11 нет API генерации mip-уровней для `GpuTexture`, поэтому донорская mip-цепочка не воспроизводится.
  - Verification: `compileJava`, `test obfuscateJar`.

- [x] Task 44: Данные, анимации и иконки NameTags
  - Acceptance: портированы `NameTagData`, `NameTagAnimations`, `NameTagFont` (атласы `a/aa/c/cc`), `NameTagSvg` (`close.json`/`friends.json`), кэш спрайтов предметов; геометрия плашки, гистерезис упрощения и кривые анимации соответствуют донору; `VoiceIcon` остаётся `NONE`.
  - Verification: `compileJava`.

- [x] Task 45: NameTagCache с безопасной видимостью
  - Acceptance: компоновка и отрисовка плашки портированы, но `disableDepthTest`/`glDepthFunc(519)` исключены, конвейеры используют `LEQUAL_DEPTH_TEST` и `depthWrite(false)`, кандидаты фильтруются по `canSee` с кэшем на тик; `FramebufferSwap` не переносится; ничего не рисуется сквозь стены или блоки.
  - Verification: `compileJava`; поиск по портированному коду не находит выключения depth test и сквозьстенных хуков.

- [x] Task 46: Переход рендера на 3D и финальная сборка
  - Acceptance: рендер идёт через `EventRender3D` с камерой и матрицей мира; при отказе инициализации шейдеров работает fallback на `render2DLegacy(EventScreen)`; настройка `Ванильные неймтеги` управляет подавлением ванильного лейбла; релиз и бамп версий не публиковать.
  - Verification: `compileJava`, `test obfuscateJar`, `git diff --check`; в портированных файлах нет упоминаний источника и сторонних clients.

### Phase 16: Порт FakePlayer

- [x] Task 47: Модуль `FakePlayer` и настройки донора
  - Acceptance: полный порт `FakePlayer` из `D:\сурсы\Pulse`: имя/описание/категория `Utils`, настройки `Name`, `Look At Player`, `Totem`, `Copy Equipment`, `Health` (20/1/40/1) в том же порядке; спавн копии игрока, случайный `GameProfile`, ID `-42069`, позиция на 2 блока позади, поворот на игрока, копирование экипировки и тотем.
  - Verification: `compileJava`; `git diff --check`.

- [x] Task 48: События тика, клика и смены мира
  - Acceptance: `ClientTickEvent`, `MouseButtonEvent` (ЛКМ по фейковому игроку с отменой ванильного удара), `EventChangeWorld`; расчёт урона, криты, звуки, ХП, тотем и респавн после смерти полностью по донорской логике.
  - Verification: `compileJava`.

- [x] Task 49: Регистрация и финальная сборка
  - Acceptance: модуль добавлен в `Manager`, конфиг по имени `FakePlayer` сохраняется, нейминг под `fluxvisuals`, релиз и бамп версий не публиковать без подтверждения.
  - Verification: `compileJava`, `test obfuscateJar`, `git diff --check`.

### Phase 17: Лаунчер и исправление модулей

- [x] Task 59: Поиск в «Моих файлах» и выбор версии Fabric Loader
  - Acceptance: во вкладке «Мои файлы» есть фильтр по имени; версия Fabric Loader выбирается в UI, сохраняется в конфиг и реально используется при запуске; мод FluxVisuals 1.1.6 для Minecraft 1.21.11 сохраняет работоспособность при выборе более старой или более новой версии загрузчика (явная проверка/предупреждение о несовместимости вместо тихого краша).
  - Verification: сборка лаунчера, ручная проверка UI и запуска с несколькими версиями Fabric Loader.

- [x] Task 60: Восстановление работы `Zoom`
  - Acceptance: модуль включается, назначенная клавиша/настройка реально меняет FOV и возвращает его при отпускании; конфликты с `Custom FOV` устранены.
  - Verification: `compileJava`, `test`, ручная проверка в клиенте.

- [x] Task 61: Восстановление работы `DynamicLights` как в одноимённом моде
  - Acceptance: модуль реально подсвечивает источники света в руке/наGround; настройка дальности действия удалена из UI и конфига; используется фиксированная дальность и VALUES как в моде Dynamic Lights, без настраиваемого «читерского» радиуса.
  - Verification: `compileJava`, `test`, ручная проверка в клиенте.

- [x] Task 62: Бесплатная обфускация managed-кода лаунчера
  - Acceptance: добавлен собственный IL-обфускатор на `dnlib` (MIT) с переименованием безопасных internal/private типов, методов и полей и шифрованием всех `ldstr` через рантайм-декодер; публичный API, XAML-члены, JSON-контракты, `[JsonPropertyName]`, `DllImport` и имена embedded-ресурсов сохранены; обфускация встроена в Release-сборку до `publish`, VMProtect/Dotfuscator/Obfuscar не используются; релиз и загрузка ассета не выполнялись.
  - Verification: `dotnet build -c Release` и `dotnet publish -c Release -r win-x64 --self-contained true` — BUILD SUCCESSFUL; 1516 из 1516 строковых литералов заменены вызовами декодера, открытых URL в IL нет; smoke-run `FluxVisualsLoader.exe` показал окно `FluxVisuals` и корректно закрылся; `config.json` после запуска валиден. Локальный артефакт `C:\Temp\opencode\obf-publish\FluxVisualsLoader.exe`, `72600593` байт, `sha256:ce09ceddc571086503a1da046be2007720bd5584458f011fb41ae08aedbdbf97`.

- [x] Task 63: Анти-дебаг и непрозрачные ветвления в обфускаторе лаунчера
  - Acceptance: в точке входа добавлена проверка `Debugger.IsAttached` с выходом при подключённом отладчике; в безопасные приватные методы без exception handlers и async-машин состояний добавлены консервативные непрозрачные ветвления `Environment.TickCount & 0`; полная control-flow virtualization не включалась из-за риска для WPF/WebView2. Оригинальная сборка в `obj` восстанавливается после build/publish, поэтому повторные инкрементальные сборки работают; обфускированная DLL попадает в `bin`, обычный publish и single-file bundle с правильным именем файла.
  - Verification: `dotnet build -c Release`, `dotnet publish -c Release -r win-x64 --self-contained true`, повторный `dotnet build` — зелёные. В финальной DLL: 1516 decode-вызовов на 1516 литералов, 1 вызов `Debugger.IsAttached`, 1 `Environment.TickCount`, 1 `Environment.Exit`, открытых URL в IL нет. В несжатом single-file открытый `https://app.local/index.html` отсутствует, но присутствует его XOR-вариант. Smoke-run: окно `FluxVisuals`, корректное закрытие, валидный `config.json`. Артефакт `C:\Temp\opencode\obf-publish\FluxVisualsLoader.exe`, `72600593` байт, `sha256:ce09ceddc571086503a1da046be2007720bd5584458f011fb41ae08aedbdbf97`. Пользователь подтвердил оставить версию `1.0.18`; релиз `v1.0.18-loader` создан и ассет загружен. Коммит `0310da0e`, тег `v1.0.18-loader`, ассет `https://github.com/sours3s/FluxVisuals/releases/download/v1.0.18-loader/FluxVisualsLoader.exe`, размер и SHA256 совпадают с локальным артефактом. Ветка `master` обновлена; ветка `main` в репозитории остаётся ранее удалённым снимком и не перезаписывалась.

### Phase 19: Правки лаунчера по запросу 28.11.2026

Новые задачи только здесь и в `tasks/todo-killeffect.md`. Бамп версии, тег, публикация релиза и замена ассета — только после отдельного подтверждения. Сохранять обфускацию, WPF/WebView2/IPC, JSON-контракты и работоспособность текущего адреса `fluxvisuals.fvls.workers.dev`.

Перед релизом пользователь попросил убрать админ-панель из лаунчера: вкладка `admin`, админ-IPC и просмотр логов удалены из `loader`. Серверные admin-only API и админка на сайте остаются.

- [x] Task 64: Предпроверка `depends.fabricloader` у установленных модов
  - Acceptance: лаунчер читает `depends.fabricloader` из `fabric.mod.json` установленных модов (строка или объект с `version`), понимает базовые ограничения версий (`>=`, `>`, `<=`, `<`, `=`, `*`), сравнивает с выбранной версией Fabric Loader и показывает предупреждение до запуска; при несовместимости запуск блокируется понятным сообщением с именем мода и требуемой версией.
  - Verification: `dotnet build -c Release`, `node --check loader/Web/js/app.js`, ручная проверка UI с совместимой и несовместимой версией.
  - Files: `loader/Core/FabricDependencyService.cs`, `loader/Core/ModMetaService.cs`, `loader/Core/CoreBackend.cs`, `loader/Web/js/app.js`, `loader/Web/index.html`, `loader/Web/css/style.css`.
  - Status: реализовано; `>=`, `>`, `<=`, `<`, `=`, `!=`, `^`, `~`, `*`, несколько условий и `auto` обрабатываются; конфликты приходят IPC-событием `loaderDeps`, показываются до запуска и блокируют его. `dotnet build -c Release` и `node --check` зелёные. Ручная проверка двух версий в UI ещё не проводилась.

- [x] Task 65: Админ-вкладка в лаунчере только для `admin`
  - Acceptance: новая вкладка `admin` в WebView скрыта по умолчанию и видна только при `role === 'admin'` / `isAdmin`; для не-админа она не создаёт и не запрашивает админ-данные; все админ-команды IPC проверяются в C# по роли, а не по слову из JS.
  - Verification: `dotnet build -c Release`, `node --check`, smoke-run под admin и обычным аккаунтом.
  - Files: `loader/Web/index.html`, `loader/Web/js/app.js`, `loader/Web/css/style.css`, `loader/Core/CoreBackend.cs`.
  - Status: снято с релиза по прямому указанию пользователя. Вкладка и секция `admin` полностью удалены из `loader/Web`, вместе с `applyRoleVisibility()` и админ-IPC. Обновление роли из ответа сервера оставлено как данные аккаунта (например, для контекста Catal), но прав в лаунчере оно не даёт. Админка на сайте остаётся.

- [x] Task 66: Управление пользователями и поиск по нику в админ-вкладке
  - Acceptance: администратор видит список пользователей с ролью/доступом, ищет по никнейму, выдаёт/снимает доступ и меняет роль через существующие серверные admin-only API; токен и привилегии остаются в C#; не-админ получает отказ.
  - Verification: `dotnet build -c Release`; проверка admin/non-admin; `git diff --check`.
  - Files: `loader/Core/AdminApiService.cs`, `loader/Core/CoreBackend.cs`, `loader/Web/js/app.js`, `loader/Web/index.html`, `loader/Web/css/style.css`.
  - Status: снято с релиза по прямому указанию пользователя. `loader/Core/AdminApiService.cs` удалён; команды `adminUsers`, `adminLogs`, `adminUpdateUser`, `launcherLogs` и их рендер удалены. Управление пользователями осталось только на сайте через серверные admin-only API.

- [x] Task 67: Улучшенные логи входов и просмотр логов в лаунчере
  - Acceptance: сервер пишет структурированную причину неудачного входа (неверный пароль, нет доступа, HWID mismatch, истёк доступ, блокировка) без паролей/токенов; admin-only endpoint отдаёт последние логи с фильтром по нику; админ-вкладка показывает их с причиной и временем.
  - Verification: `dotnet build`; тестовый вход с неверным паролем и без доступа; запись и отображение причины.
  - Files: `AuthServer/Controllers/AuthController.cs`, `AuthServer/Controllers/LaunchController.cs`, `AuthServer/Controllers/AdminController.cs`, `AuthServer/Models/Models.cs`, `AuthServer/Program.cs`, `loader/Core/CoreBackend.cs`, `loader/Web/js/app.js`, `loader/Web/index.html`.
  - Status: серверная часть реализована и остаётся: `AuthLog.Reason`, CREATE/ALTER для Postgres и SQLite, причины `unknown_user`, `account_disabled`, `invalid_password`, `hwid_mismatch`, `no_access`, для `launch` — `ex.Code`; `GET /api/admin/logs` поддерживает поиск, причину и `limit` 1..500. Просмотр логов в лаунчере удалён вместе с админ-вкладкой. Сборки зелёные; тестовые входы и запись в БД не выполнялись — `auth.db` не трогался.

- [x] Task 68: Поиск по нику и улучшенные логи на сайте
  - Acceptance: в админ-панели сайта есть поиск пользователей по никнейму; причины failed-логинов видны в админском логе; доступ к админке и данным остаётся только у `role === 'admin'`.
  - Verification: сборка/деплой сервера по обычному процессу без публикации без подтверждения; ручная проверка в браузере.
  - Files: `AuthServer/wwwroot/admin/index.html`, серверные endpoint'ы из Task 67.
  - Status: реализовано локально; searches users/logs через `/api/admin/users?search=` и `/api/admin/logs?...&search=`, подписи причин failed-логинов, `checkAuth`/логин проверяют `isAdmin`. API защищены JWT-политикой `admin`; сама статическая страница `/admin/` сервером не закрыта и держится только на JS-проверке. Сборка зелёная, inline-JS проходит `node --check`; деплой и проверка в браузере не выполнялись.

- [x] Task 69: Безопасные действия Catal после подтверждения
  - Acceptance: Catal может вернуть структурированный список предлагаемых действий; UI показывает карточку с точным действием и путём и требует явного подтверждения; C# выполняет только whitelist действий и только с путями внутри `GameDir`, отклоняет произвольные пути/команды/сетевые вызовы; обычный чат работает как раньше.
  - Verification: `dotnet build -c Release`, `node --check`, ручная проверка: предложение → отмена (ничего не изменилось) → подтверждение (действие выполнено), попытка выйти за `GameDir` отклонена.
  - Files: `loader/Core/AiClient.cs`, `loader/Core/AiActionService.cs`, `loader/Core/CoreBackend.cs`, `loader/Core/ModManager.cs`, `loader/Web/js/app.js`, `loader/Web/index.html`, `loader/Web/css/style.css`, `server-repo/AuthServer/Services/AiChatService.cs`, `server-repo/AuthServer/Controllers/AiController.cs`.
  - Status: реализовано; сервер разбирает блок ```flux-actions, нормализует пути и пропускает только `toggle_mod`/`remove_mod`/`open_folder` внутри `mods`/`resourcepacks`/`shaderpacks`; лаунчер повторно проверяет whitelist, `Path.GetFullPath` внутри `GameDir`, символические ссылки и одноразовый `id` предложения. UI показывает карточки с «Подтвердить»/«Отмена», старые предложения сгорают при новом вопросе. Обычный чат без действий работает как раньше. Сборки и `node --check` зелёные; ручной сценарий подтверждение/отмена ещё не проводился.

- [x] Task 70: Финальная проверка без публикации
  - Acceptance: `dotnet build -c Release`, `node --check loader/Web/js/app.js`, `git diff --check`, smoke-run лаунчера; бамп/тег/релиз/замена ассета не выполняются без отдельного подтверждения.
  - Verification: вывод команд и отсутствие новых тегов/релизов.
  - Status: `dotnet build -c Release` в `loader` — 0 warnings/0 errors, обфускация сработала; сборка `AuthServer` — 0 errors, только 6 уже существующих предупреждений NU1902/NU1903 по пакетам; `node --check` обоих JS — OK; `git diff --check` в scoped-путях — чисто. Перед релизом исправлен шаг обфускации: восстановление `.orig.dll` перенесено перед компиляцией, иначе свежая DLL затиралась старой версией 1.0.18. По прямому подтверждению пользователя версия бампнута до `1.0.19`; артефакт `C:\Temp\opencode\obf-publish-1.0.19\FluxVisualsLoader.exe`, `72621073` байт, `sha256:3d6f4b385a9ba6f068fd39054e4f07d6555fa02927249da93e338d3246cd06c1`, `FileVersion=1.0.19.0`. Smoke-run этого exe: окно `FluxVisuals`, корректное закрытие, `exitCode=0`. Коммит `b4990b51`, тег `v1.0.19-loader`, ветка `master` запушены. Релиз создан: https://github.com/sours3s/FluxVisuals/releases/tag/v1.0.19-loader; ассет `https://github.com/sours3s/FluxVisuals/releases/download/v1.0.19-loader/FluxVisualsLoader.exe` скачан повторно — размер и SHA256 совпадают с локальным. повторная проверка `https://fluxvisuals.fvls.workers.dev/api/mod/version` подтвердила `loaderVersion=1.0.19` и прежний мод `1.1.6`. CI PR `is-a-dev/register#63370`: `Tests`, `Template`, `Label` — success, `mergeable=MERGEABLE`, `mergeStateStatus=BLOCKED`; PR всё ещё открыт, домен `fluxvisuals.is-a.dev` ещё не резолвится.

### Phase 20: Визуальные правки мода без релиза

Все правки этой фазы сделаны локальными коммитами поверх `673de3d4`; ветка `origin/master` не обновлялась, новый бамп/тег/релиз и замена ассета `v1.1.6` не выполнялись.

- [x] Task 71: Стабилизация HUD при открытом чате
  - Acceptance: один оверлей на кадр вместо накопления прорисовок, флаг сбрасывается в `FluxVisualsClient.onRender()`, двойной `AnimationSystem.tick()` убран, read/draw framebuffer bindings в `GlState` исправлены.
  - Verification: `.\gradlew.bat compileJava --console=plain` — `BUILD SUCCESSFUL`; scoped `git diff --check` чистый.
  - Files: `FluxVisualsClient.java`, `HudRenderBridge.java`, `GlState.java`.
  - Status: локальный коммит `84ace418`, не запушен; визуальная проверка в клиенте ожидается.

- [x] Task 72: Custom FOV не меняет руки и предмет в руке
  - Acceptance: world-проекция использует выбранный FOV, а отдельная проекция рук получает ванильное значение; `Zoom`, Kill Effect FOV и Aspect Ratio сохраняются; подсказки обновлены.
  - Verification: байткод 1.21.11 подтвердил отдельный `ProjectionMatrix3.set` для рук; `compileJava` — `BUILD SUCCESSFUL`.
  - Files: `GameRendererMixin.java`, `TooltipRegistrar.java`, `TooltipManager.java`.
  - Status: локальный коммит `360d113d`, не запушен; требуется визуальная проверка, что мир меняет FOV, а руки остаются ванильными.

- [x] Task 73: ItemPhysics — предмет лежит боком на земле
  - Acceptance: удалены дублирующий `translate(0, 0.47F, 0)` и поворот на `90°` в `ItemRendererPhysicsMixin`; остаётся подавление только вращения/pокачивания сущности и ванильный ground-трансформ модели.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`; `git diff --check` чистый.
  - Files: `ItemEntityRendererPhysicsMixin.java`, `ItemRendererPhysicsMixin.java` (удалён), `ItemPhysics.java`, `fluxvisuals.mixins.json`.
  - Status: локальный коммит `c0143fa7`, не запушен; визуальная проверка «лежит на земле» ожидается.

- [x] Task 74: NoRender без `Block Overlay` и с рабочим общим рендером
  - Acceptance: `Block Overlay` удалён из настроек и хуков; имена переключателей приведены к реальным (`Fire`, `Bad Effects`, `Rain`, `Warden Darkness`, `Armor Stands`); `getInstance()` null-safe через общий `isActive()`; удалены мёртвые туманные/block хуки и `worldRenderer.reload()` при любой смене настройки.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`; поиск по `Block Overlay`, `WaterFogModifierMixin`, `LavaFogModifierMixin`, `BlockRenderManagerMixin`, `NoRender.getInstance().enable` — 0 совпадений.
  - Files: `NoRender.java`, `InGameOverlayRendererMixin.java`, `BlindnessEffectFogModifierMixin.java`, `DarknessEffectFogModifierMixin.java`, `LightmapTextureManagerMixin.java`, `WeatherRenderingMixin.java`, `ArmorStandEntityRendererMixin.java`, `fluxvisuals.mixins.json`, tooltips.
  - Status: локальный коммит `de4766c6`, не запушен; визуальная проверка, что рендер мира/воды/блоков не ломается, ожидается.

- [x] Task 75: Удаление `SmoothCamera`
  - Acceptance: удалены модуль, регистрация в `Manager`, сглаживание камеры из `CameraMixin` и оба тултипа; камерные хуки Kill Effect (`EventRotation`, `CameraPositionEvent`, `CameraAccessor`) сохранены.
  - Verification: `compileJava` и полный `.\gradlew.bat build --console=plain` — `BUILD SUCCESSFUL`; поиск `SmoothCamera`/`Smooth Camera` в `mod/src/main` — 0 совпадений.
  - Files: `SmoothCamera.java` (удалён), `CameraMixin.java`, `Manager.java`, `TooltipRegistrar.java`, `TooltipManager.java`.
  - Status: локальный коммит `fea92f6d`, не запушен.

- [ ] Task 76: Визуальная проверка правок пользователем
  - Acceptance: пользователь подтверждает HUD в чате, отдельный FOV рук, лежащий на земле предмет, отсутствие `Block Overlay` и корректный общий рендер после удаления SmoothCamera.
  - Verification: ручной запуск через loader `v1.0.19`; новый бамп/тег/релиз или замена ассета — только после отдельного подтверждения.
  - Status: пользователь прямо попросил «сделай релиз новый»; публикация `1.1.7` выполняется по этому подтверждению, loader `1.0.19` не меняется.

### Phase 21: Релиз мода 1.1.7

- [x] Task 77: Бамп версии, ченджлог и release notes
  - Acceptance: `mod_version=1.1.7`, в `ChangelogPanel` и `release_notes.md` описаны исправления HUD/Custom FOV/ItemPhysics/NoRender и удаление SmoothCamera.
  - Verification: `git diff --check`; сборка и обфускация с явным JDK 25.
  - Files: `mod/gradle.properties`, `ChangelogPanel.java`, `release_notes.md`.
  - Status: готово к сборке.

- [x] Task 78: Сборка, тег и публикация релиза
  - Acceptance: `test obfuscateJar` зелёный, стабильный обфускированный JAR загружен в релиз `v1.1.7`, размер/SHA256 сверены, локальная копия обновлена, коммит и тег запушены.
  - Verification: `gh release view v1.1.7`; `/api/mod/version` после автосинхронизации `ReleaseSyncService`.
  - Status: `test obfuscateJar` зелёный; JAR `114405954` байт, `sha256:e7fe4b0dc3bb267294a48150467030537cc18dcd676431cf1e8db1fedec4b895`; локальная копия в `game/mods` обновлена. Коммит `61253414`, тег `v1.1.7` и коммит статусов `91153def` запушены. GH CLI-токен на время публикации стал невалидным (`HTTP 401`), после device-flow переавторизации релиз создан: https://github.com/sours3s/FluxVisuals/releases/tag/v1.1.7. Ассет `fluxvisuals-1.1.7.jar` загружен; GitHub показывает тот же размер и `sha256:e7fe4b0dc3bb267294a48150467030537cc18dcd676431cf1e8db1fedec4b895`. Появившийся при неудачной попытке черновик удалён. Корень текущей проблемы: аккаунт `sours3s` помечен GitHub (`This account is flagged, and therefore cannot authorize a third party application`); анонимные страницы/git/ассеты отвечают 404/401, публичный REST-список релизов пуст, хотя GraphQL с `orderBy` видит релизы. Видимость принудительно возвращена в `public`, но доступ не восстановлен. `/api/mod/version` остаётся `1.1.6`, лоадер получает 404 при скачивании.

- [x] Task 79: Восстановление аккаунта GitHub `sours3s`
  - Acceptance: GitHub снимает флаг, профиль/репозиторий/релизы снова публично доступны, прямые ссылки на ассеты отвечают 200, `/api/mod/version` подхватывает `1.1.7`, лоадер запускается без 404.
  - Verification: `gh release view v1.1.7`; анонимный `curl` на JAR; `/api/mod/version`; повторный запуск через loader `v1.0.19`.
  - Status: в браузере пользователя отправлен reinstatement-тикет GitHub Support **#5073263** (тема, GitHub, `sours3s, FluxVisuals`, причина «profile/contributions not visible», тип `normal`); после автоответа отправлены username, примерная локация (Ukraine / Europe-Kyiv), email `dreidteu@gmail.com` и контекст про 404. Доступ восстановлен без ответа support: репозиторий, страница релиза, anonymous git и ассет отвечают `200`, REST `/releases` снова показывает `v1.1.7`, `v1.0.19-loader`; `/api/mod/version` отдаёт `version=1.1.7`, `loaderVersion=1.0.19`. Публичное скачивание JAR сверено по размеру и SHA256; пользователь подтвердил запуск Minecraft. Тикет #5073263 остаётся открытым, новых внешних действий не предпринималось.

## Phase 22: Плавный зум колесом и устранение мерцания HUD в чате

- [x] Task 80: Переработка Zoom — плавный зум и управление колесом мыши
  - Acceptance: удержание клавиши включает плавный зум, колесо меняет силу зума без резких скачков, возврат к исходному FOV плавный; ctrl+колесо и прокрутка вниз при выключенном зуме не перехватываются; `compileJava`/`build` зелёные.
  - Verification: `./gradlew.bat compileJava`, `./gradlew.bat build`; scoped `git diff --check` по изменённым Java-файлам; ручная проверка в игре.
  - Status: добавлены `Wheel Step`, целевой множитель и состояние зума колесом; `getCurrentFov()` интерполирует к цели; `MouseScrollEvent` не отменяется для ctrl+колеса и для прокрутки вниз без активного зума. `compileJava` и `build` — `BUILD SUCCESSFUL`, scoped `diff --check` чистый. Ожидается визуальная проверка пользователем.

- [x] Task 81: Устранение мерцания HUD при открытом чате
  - Acceptance: при открытом `ChatScreen` не создаётся вложенный `RenderPass` жидкого стекла для HUD, панели чата не мерцают; оверлей HUD рисуется один раз за кадр.
  - Verification: `compileJava`/`build`; scoped `git diff --check`; ручная проверка с открытым чатом при включённом liquid glass/blur.
  - Status: в `HudRenderBridge` выставлен флаг `chatOverlayRendering` на время оверлея в чате; `Hud.isLiquidGlassStyle()` возвращает `false` под этим флагом; `InGameHudMixin` пропускает `captureHudFrame()` при открытом чате. `compileJava` и `build` — `BUILD SUCCESSFUL`. Ожидается визуальная проверка пользователем.

- [ ] Task 82: Визуальная проверка зума и HUD пользователем
  - Acceptance: пользователь подтверждает плавный зум клавишей и колесом, корректный выбор слота и масштабирование HUD ctrl+колесом, отсутствие мерцания HUD/чата.
  - Verification: ручной запуск через loader `v1.0.19` с текущей сборкой; бамп версии/новый релиз — только после отдельного подтверждения.
  - Status: изменения закоммичены `29b346e8` и запушены в `origin/master`, но не вошли в релиз `v1.1.7`; ожидается обратная связь из игры.

### Phase 23: Отдельный модуль Crit Effect

- [x] Task 83: Выделение крит-эффекта из `HitEffect` в самостоятельный модуль
  - Acceptance: `HitEffect` сохранён без изменений; новый `CritEffect` зарегистрирован в `Manager`; душа, волна по блокам, искры и 6 настроек перенесены полностью; подсказки перенесены на новый класс; бамп версии и релиз не выполняются.
  - Verification: `compileJava`, полный `build`, scoped `git diff --check`; визуальная проверка в игре.
  - Files: `CritEffect.java`, `Manager.java`, `TooltipRegistrar.java`.
  - Known deviation: внутренний boolean `Critical Effect` донорского порта удалён — включение/выключение модуля идёт через стандартный toggle FluxVisuals; ignore depth подключён через `WorldRenderLayers.POSITION_COLOR_QUADS_NO_DEPTH/LINES_NO_DEPTH`; цветовая интерполяция использует `lerpColor` вместо заглушенного `ColorUtils`.
  - Status: `compileJava` и `build` зелёные; scoped `diff --check` чистый; коммит `a6efadc5` запушен в `origin/master`. Бамп версии и новый релиз не выполнялись; визуальная проверка ожидается.

### Phase 24: Гибридный SwingAnimation

- [x] Task 84: Типизированный каркас с базовыми режимами
  - Acceptance: вместо строковых сравнений введён `enum`-тип режимов; сила/скорость/обе руки работают; текущий рендер руки и предмета не сломан; HMI не делается.
  - Verification: `compileJava`, scoped `diff --check`.
  - Status: старые 15 режимов удалены по прямому указанию пользователя; дефолт `Twist`; хуки и `push/pop` сохранены.

- [x] Task 85: Расширение набора режимов из доноров
  - Acceptance: тела режимов перенесены из `exclusivesrc1.21.11`, `Kimiko_Fix_Src`, `Nexgen` и `auravisual`; плавность зависит от `swingProgress`, без покадровых накоплений и `System.nanoTime`.
  - Verification: `compileJava`.
  - Status: режимы `Off`, `Chop`, `Twist`, `Smooth 2`, `Default`, `Jelly`, `Forward`, `Touch`, `Pander`, `BlockHit`, `Self`, `Self 2`, `Curt`, `Bonk`, `Custom`.

- [ ] Task 86: Редактор анимации, подсказки, конфиг и финальная сборка
  - Acceptance: добавлен экран редактора для выбранного режима: позиция/поворот/масштаб редактируются и сохраняются, есть сброс к умолчанию; настройки видны в GUI и сохраняются, упоминаний источника нет, бамп/релиз не делается.
  - Verification: `build`, scoped `diff --check`, коммит и пуш.
  - Status: `SwingPoseScreen` с 8 слайдерами и Save/Reset готов; скрытые настройки позы и `ButtonSetting` action подключены к обоим ClickGUI. `compileJava` и `build` зелёные; scoped `diff --check` чистый. Коммит `680ff0e5` запушен; визуальная проверка в игре ожидается.

### Phase 25: HandGlow с градиентом и шейдерами

- [x] Task 87: Шейдерный конвейер подсветки рук
  - Acceptance: маска до/после руки, blur и композит через `RenderPipeline`/UBO 1.21.11; основа — `blade`, без чужого hook-фреймворка.
  - Verification: `compileJava`.
  - Status: 11 шейдеров и `HandGlowRenderer` с GpuTexture-таргетами, маской, blur mips и всеми композит-ветками; имена сэмплеров/UBO сверены, `compileJava` зелёный.

- [x] Task 88: Цвет, перемешка цветов и градиент
  - Acceptance: обычный цвет, два цвета с `mix`, анимированный градиент из `SystemDLC`, настройки силы/радиуса/скорости; нет зависимости от чужих тем.
  - Verification: `compileJava`.
  - Status: модуль `HandGlow` с 18 настройками; градиент из SystemDLC, пламя/trail из Blade, режим `Theme` через акцент клиента.

- [x] Task 89: Хуки рендера, регистрация, сборка
  - Acceptance: работает в первом лице, не конфликтует с чатом/HUD и Iris; модуль зарегистрирован, подсказки добавлены; релиз не публикуется.
  - Verification: `build`, scoped `diff --check`, коммит и пуш.
  - Status: `@WrapOperation` в `GameRendererMixin` на `renderHand` из `renderWorld`, guards готовы; `Manager` и `TooltipRegistrar` обновлены; `compileJava`/`build` зелёные, scoped `diff --check` чистый; коммит `60b0f704` запушен. Визуальная проверка и новый релиз — только после подтверждения.

### Phase 26: Несколько стилей HUD

Research note: стиль уже есть в `ui.fluxgui.module.render.Hud` (`Основной` / `Жидкое стекло`, дефолт `Жидкое стекло`); реальная отрисовка — в `ui.fluxgui.client.gui.hud.Hud.panel()`. `Hud.blur HUD` принудительно выключен в `module.impl.visuals.Hud.onRender()`, поэтому `Glass` делать отдельной веткой `FluxGlassPipeline.drawBlurAt`, а не включением blur. Фикс чата держится на `!chatOverlayRendering` в `isLiquidGlassStyle()` и захвате кадра в `InGameHudMixin` — новый стиль обязан повторить guard.

- [ ] Task 90: Переключатель стилей и минимум три режима
  - Acceptance: настройка стиля с `Classic`, `Glass`, `Liquid Glass`; текущий дефолт и все существующие настройки сохранены; разные режимы реально меняют отрисовку панелей.
  - Verification: `compileJava`.

- [ ] Task 91: Сохранение фикса чата и шейдерного стекла
  - Acceptance: при открытом `ChatScreen` не создаётся вложенный `RenderPass`, панели не мерцают; liquid glass использует существующий захват кадра.
  - Verification: `build`, scoped `diff --check`.

- [ ] Task 92: Подсказки, конфиг и финальная сборка
  - Acceptance: стиль выбирается в GUI, сохраняется в конфиге, релиз/бамп не делается.
  - Verification: `build`, scoped `diff --check`, коммит и пуш.

### Phase 27: Общая палитра клиента

Пользователь попросил менять цвет всего клиента прямо в настройках HUD: палитра должна применяться к ClickGUI, HUD, ESP и к стилям HUD.

Research note: в клиенте пять независимых color-систем (`Theme` enum, `ui.fluxgui.theme.ThemeManager`, external `ThemeManager`, static UI-настройки, module `ColorSetting`). Безопасный минимум — 4 `ColorSetting` в `module.impl.visuals.Hud` + тонкий facade `ClientPalette`, точечная подстановка в HUD/ClickGUI/ESP/KillEffect. Per-element override из `HudElementStyleManager` остаётся приоритетнее палитры; `Renderer2D.ColorUtil` не переписываем.

- [ ] Task 93: Источник палитры и настройки в HUD
  - Acceptance: в `Hud` добавлены цветовые настройки палитры (основной/второй/акцент/фон/текст), они сохраняются в конфиге и доступны извне без прямого обращения к GUI.
  - Verification: `compileJava`, scoped `diff --check`.

- [ ] Task 94: Применение палитры к ClickGUI, HUD и ESP
  - Acceptance: смена палитры реально меняет цвета этих трёх систем; существующие настройки стилей не ломаются; новый стиль HUD использует ту же палитру.
  - Verification: `compileJava`.

- [ ] Task 95: Подсказки, конфиг и финальная сборка
  - Acceptance: подсказки обновлены, палитра остаётся после перезапуска, релиз/бамп не делается.
  - Verification: `build`, scoped `diff --check`, коммит и пуш.
