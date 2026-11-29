# Задачи: объединённый Kill Effect

Plan: `tasks/plan-killeffect.md`

## Phase 1: Contract and foundation

- [x] Task 1: Реестр кастомных режимов и миграция конфига
  - Acceptance: 8 кастомных режимов; ванильные значения и `Soul/Shatter` мигрируют; `index` восстанавливается после `load`.
  - Verification: `./gradlew.bat test --no-daemon`.
  - Files: `KillEffectModes.java`, `KillEffect.java`, `KillEffectModesTest.java`, `TooltipRegistrar.java`.

- [x] Task 2: Настройки и состояние триггеров
  - Acceptance: все настройки добавлены и скрываются по режиму.
  - Verification: `./gradlew.bat compileJava --no-daemon`.
  - Files: `KillEffect.java`, `TooltipRegistrar.java`.

- [x] Task 3: Надёжный trigger и тотем
  - Acceptance: attack + death/tick fallback + `status == 35`; дубли подавляются; состояние очищается.
  - Verification: `./gradlew.bat test --no-daemon`; ручная проверка.
  - Files: `KillEffect.java`, `KillEffectDeathMemoryTracker.java`, `ClientPlayNetworkHandlerMixin.java`.

### Checkpoint: Foundation

- [x] Тесты и компиляция проходят.
- [x] В GUI нет ванильных типов.

## Phase 2: World effects

- [x] Task 4: Луч и небесный луч
  - Acceptance: `Beam` и `Sky Beam` разные, уважают настройки и TTL.
  - Verification: `./gradlew.bat compileJava --no-daemon`.
  - Files: `KillEffectBeamRenderer.java`, `KillEffect.java`.

- [x] Task 5: Soul и Shatter
  - Acceptance: спирали/кольца/луч и осколки/вихрь/сферы.
  - Verification: `./gradlew.bat compileJava --no-daemon`.
  - Files: `KillEffectSoulRenderer.java`, `KillEffect.java`.

- [x] Task 6: Darkness, Spike Abduction и частицы тела
  - Acceptance: затемнение, похищение шипами, осколки с cap.
  - Verification: `./gradlew.bat compileJava --no-daemon`.
  - Files: `KillEffectDarknessRenderer.java`, `KillEffectShardsRenderer.java`, `KillEffect.java`, `EntityCullingMixin.java`.

### Checkpoint: World effects

- [x] Compile/test проходят.
- [x] Нет unbounded growth частиц/волн.

## Phase 3: Screen and camera

- [x] Task 7: Scan-виньетка, ударная волна и серый оверлей
  - Acceptance: шипы/виньетка/волна/оверлей; на паузе просроченные эффекты не рисуются.
  - Verification: `./gradlew.bat compileJava --no-daemon`.
  - Files: `KillEffectScanRenderer.java`, `KillEffectOverlayRenderer.java`, `KillEffect.java`.

- [x] Task 8: Зум и тряска камеры
  - Acceptance: временный FOV/сдвиг/угол; возврат состояния; без эффекта ванильное поведение.
  - Verification: `./gradlew.bat compileJava --no-daemon`; ручная проверка.
  - Files: `KillEffectCameraState.java`, `CameraMixin.java`, `GameRendererMixin.java`, `KillEffect.java`.

### Checkpoint: Screen and camera

- [x] HUD/ClickGUI не сломаны.
- [x] Камера возвращается в исходное состояние.

## Phase 4: Finish

- [x] Task 9: Документация и версия
  - Acceptance: tooltip/changelog/release notes обновлены; `mod_version=1.1.5`; маркеры обновлены.
  - Verification: `git diff --check`.
  - Files: `TooltipRegistrar.java`, `ChangelogPanel.java`, `release_notes.md`, `gradle.properties`, серверные маркеры.

- [x] Task 10: Сборка и публикация
  - Acceptance: `test obfuscateJar` проходит; артефакт проверен; публикация только после подтверждения.
  - Verification: SHA256; `gh release view`.
  - Files: `mod/build/release/fluxvisuals-1.1.5.jar`.

### Checkpoint: Complete

- [x] Все тесты проходят.
- [x] Обфускированный JAR собран.
- [ ] Пользователь подтвердил проверку в одиночном мире через loader `v1.0.16`.

## Phase 5: 1:1 visual port

- [x] Task 11: Точный Beam/Soul/Shatter
- [x] Task 12: Точный Darkness/Spike/Scan и ассеты
- [x] Task 13: Точные частицы тела и звуки
- [x] Task 14: Версия 1.1.6, сборка и публикация — REL-1.1.6 опубликован после прямого подтверждения
- [ ] Отступление: полный framebuffer-pass `killdistortion` — после визуальной проверки

## Phase 6: Возврат к эталонной логике вместо кубиков и линий

- [x] Task 15: Beam и Sky Beam по эталонной геометрии
  - Acceptance: 40 срезов × 3 glow-слоя, 10 нижних слоёв, цилиндры 64 блока, наземное кольцо, 28 частиц.
  - Verification: `compileJava`; нет `drawCube` в рендере луча.
  - Files: `KillEffectBeamRenderer.java`, `KillEffectGlow.java`.

- [x] Task 16: Soul и Shatter с рендером сущности-призрака
  - Acceptance: `OtherClientPlayerEntity` с параметрами цели и прозрачностью; пользовательский силуэт удалён; призрак удаляется вместе с эффектом.
  - Verification: `compileJava`.
  - Files: `KillEffectSoulRenderer.java`, `KillEffect.java`.

- [x] Task 17: Darkness, Spike и Body Particles без кубов
  - Acceptance: 12 → 6 ванильных частиц, исправленная альфа цилиндров, частица-след шипа, `Kind.CUBE` и `spawnVanillaParticles` удалены.
  - Verification: поиск по `CUBE` и `spawnVanillaParticles` — 0 совпадений.
  - Files: `KillEffectDarknessRenderer.java`, `KillEffectParticleSystem.java`.

- [x] Task 18: Локальная сборка без бампа версии
  - Acceptance: `test obfuscateJar` зелёный; `mod_version=1.1.5`; релиз не публиковался.
  - Verification: SHA256 `2AC0076205830F9A4311239DC37108E23873FF57A62FD37E52D0F1504B46A536`.
  - Files: `mod/build/release/fluxvisuals-1.1.5.jar`.

- [x] Task 19: Публикация по прямому подтверждению
  - Acceptance: пользователь попросил «закинь все релизы и лоадера и мода»; ассеты `v1.1.6` и `v1.0.17-loader` заменены после порта, коммит `52a8a6c9` запушен.
  - Verification: mod `sha256:327362238b3e099fcb90be2b6f50d9f0c3d2efec8dce758fbfb1948b7a8fa8f2`, loader `sha256:a41e170e2b81ab0e37de2e90bb88a4b6bf013c8e08e56bcbf486efa99f84be5b`; `/api/mod/version` отдаёт оба URL.
  - Status: опубликовано; визуальная проверка 8 режимов ожидается.

## Phase 7: Версии и ссылки из админ-панели

- [x] Task 20: Loader `v1.0.17` берёт версию и обе ссылки только из `/api/mod/version`; 404 устранён, автообновление работает по ссылке из панели.
- [x] Task 21: Сервер автосинхронизирует ссылки на мод и лоадер из GitHub Releases (интервал 15 минут); вручную задавать не нужно.

## Phase 8: Прямой порт эталонных триггеров и Scan-pass

- [x] Task 22: Beam/Soul/Spike/Scan по исходной логике
  - Acceptance: Beam — динамический цвет темы, эталонный `bloom.png`, LIGHTNING/LEQUAL, волна 1750 мс; Soul — `drawEntity` с yaw/альфой каждый кадр и удаление по `elapsed > duration`; Spike — victim-driven направление, тело жертвы, `CLOUD`-след; Scan — виньетка 600 мс, камера 650 мс, эталонные звуки и формулы.
  - Verification: `compileJava`; `test obfuscateJar`.
  - Files: `KillEffect.java`, `KillEffectBeamRenderer.java`, `KillEffectSoulRenderer.java`, `KillEffectDarknessRenderer.java`, `KillEffectOverlayRenderer.java`, `KillEffectCameraState.java`, `KillEffectSoundQueue.java`, `WorldRenderLayers.java`, `bloom.png`.

- [x] Task 23: Scan через эталонный шейдер вместо самодельной геометрии
  - Acceptance: `frag_effect_scan.vsh/fsh` подключены через `KillEffectScanPass` с UBO, depth основного framebuffer и аддитивным копированием прямо в цветовую текстуру сцены; sphere/cells/geometries удалены; лимит волн 4; глобальный `Shockwave` убран.
  - Verification: `test obfuscateJar`; SHA256 `327362238B3E099FCB90BE2B6F50D9F0C3D2EFEC8DCE758FBFB1948B7A8FA8F2`.
  - Files: `KillEffectScanPass.java`, `KillEffectScanRenderer.java`, `WorldRendererMixin.java`, `KillEffect.java`.

- [ ] Task 24: Визуальная проверка 8 режимов пользователем
  - Acceptance: пользователь подтверждает 8 эталонных эффектов, сохранение настроек и работу автообновления с `v1.0.17`.
  - Verification: ручной запуск через loader `v1.0.17`; перед следующим бампом/публикацией требуется отдельное подтверждение.
  - Status: ожидает пользователя; повторную публикацию не выполнять без подтверждения.

## Phase 9: Порт BetterMinecraft

- [x] Task 25: BetterMinecraft по эталонной реализации 1:1
  - Acceptance: singleton-модуль, точные `Animation`/`Easing`/`Easings`, настройки `Animation`, `Stack Messages`, `Anim Speed` (180/150/300, increment 1), анимации инвентаря, таба, чата, хотбара и букв, склейка сообщений. Самодельные режимы удалены.
  - Verification: `compileJava`, `test obfuscateJar` — `BUILD SUCCESSFUL`; `git diff --check` чистый.
  - Status: готово локально; хотбар обёрнут через `@WrapOperation` с безопасным pop матрицы; релиз не публиковался, ждём следующий модуль.

## Phase 10: Порт BlockOutline

- [x] Task 26: Настройки и каркас модуля
  - Acceptance: точные 12 настроек, порядок, значения и видимость по эталону; hidden-условия адаптированы под target API.
  - Files: `BlockOutline.java`, `ColorSetting.java`, `Module.java`.
  - Status: `compileJava` зелёный.

- [x] Task 27: Геометрия и анимация переключения блоков
  - Acceptance: `getOutlineShape`, `expand(0.002)`, дистанция 10000, smoothstep, длительность `max(35, round(280 / speed))`, объявленные `LINE_WIDTH`/`BASE_SWITCH_ANIMATION_MS` сохранены.
  - Files: `BlockOutline.java`.
  - Status: `compileJava` зелёный.

- [x] Task 28: Обычный рендер заливки и контура
  - Acceptance: 6 граней с отсечением по камере, 12 линий, `depthTest = !3D`, градиент и альфа по эталону.
  - Files: `BlockOutline.java`, `ColorUtil.java`.
  - Status: `compileJava` зелёный.

- [x] Task 29: Шейдерный рендер и ассеты
  - Acceptance: `BlockOutlineShaderUtil` с 21 режимом и скрытыми `Солнце`/`Комета`, UBO/pipeline под `fluxvisuals`, нейтральный pass label; шейдеры совпадают с эталоном.
  - Files: `BlockOutlineShaderUtil.java`, `assets/fluxvisuals/shaders/core/block_shader.vsh/.fsh`.
  - Status: `compileJava` и `test obfuscateJar` зелёные.

- [x] Task 30: Скрытие ванильного контура, регистрация, финальная сборка
  - Acceptance: `BlockOutlineMixin` с static guard, регистрация и mixin-конфиг без изменений, упоминаний источника нет.
  - Files: `BlockOutlineMixin.java`.
  - Status: готово локально; `git diff --check` чистый; релиз и бамп версий не делались.

## Phase 11: Порт MaceHelper

- [x] Task 31: Модуль `MaceHelper`, настройки и заряд булавы
  - Acceptance: три boolean-настройки `Сообщение в чат`, `Подсветка в руке`, `Подсветка в хотбаре` (по умолчанию `true`), точные `isMace`/`isHoldingMace`/`getChargePercentage`/`getChargeColor`, сообщение `Булава заряжена на N%` через `AttackEvent` и target `ChatUtil`.
  - Files: `MaceHelper.java`.
  - Status: `compileJava` зелёный.

- [x] Task 32: `MaceHelperHandConsumer`
  - Acceptance: точный `VertexConsumer`-обёртыватель, factor `0.95F`, обрезка `(int)`, alpha без изменений, пустые `quad(...)`.
  - Files: `MaceHelperHandConsumer.java`.
  - Status: `compileJava` зелёный.

- [x] Task 33: Хуки рендера руки и хотбара
  - Acceptance: `MaceHelperRenderState`, подмена consumer в `renderBakedItemQuads`, подсветка слота через `DrawContext.drawItem` цветом заряда с alpha `120`.
  - Files: `MaceHelperItemRendererMixin.java`, `MaceHelperHeldItemRendererMixin.java`, `MaceHelperDrawContextMixin.java`, `MaceHelperRenderState.java`.
  - Status: `compileJava` зелёный.

- [x] Task 34: Регистрация, событие атаки, финальная сборка
  - Acceptance: модуль уже зарегистрирован в `Manager`, событие атаки подключено, mixin-конфиг обновлён, нейминг под `fluxvisuals`, упоминаний источника нет.
  - Files: `fluxvisuals.mixins.json`.
  - Status: `compileJava` и `test obfuscateJar` зелёные (`-PgrunteonXmx=768m`); релиз и бамп версий не делались.

## Phase 12: Порт ItemPhysics

- [x] Task 35: Модуль `ItemPhysics` и настройки
  - Acceptance: донорский модуль без настроек, имя/описание/категория приведены к донорским, конфиг по имени `Item Physics` сохранён.
  - Files: `ItemPhysics.java`.
  - Status: `compileJava` зелёный.

- [x] Task 36: Рендер-хуки выброшенных предметов
  - Acceptance: подавление ванильного вращения и применение `translate(0, 0.47F, 0)` + `RotationAxis.POSITIVE_X.rotationDegrees(90.0F)` для `GROUND` с донорскими константами.
  - Files: `ItemEntityRendererPhysicsMixin.java`, `ItemRendererPhysicsMixin.java`.
  - Status: `compileJava` зелёный; точка инъекции подтверждена байткодом 1.21.11.

- [x] Task 37: Регистрация, конфиг и финальная сборка
  - Acceptance: регистрация и mixin-конфиг без изменений, подсказки обновлены, нейминг под `fluxvisuals`, релиз не публиковать.
  - Files: `TooltipRegistrar.java`, `TooltipManager.java`.
  - Status: `compileJava` и `test obfuscateJar` зелёные; `git diff --check` чистый; релиз и бамп версий не делались.

## Phase 13: Порт MotionBlur

- [x] Task 38: Модуль `MotionBlur` и настройки
- [x] Task 39: Рендер и шейдеры размытия
- [x] Task 40: Регистрация, конфиг и финальная сборка
  - Status: `compileJava` и `test obfuscateJar` зелёные; `git diff --check` чистый; релиз и бамп версий не делались.

## Phase 14: Порт NameTags (этап 1 — функционал)

- [x] Task 41: Настройки, отбор игроков и элементы плашки на текущем 2D-стеке
  - Status: настройки донора без чит-зависимостей, отбор друзей/врагов/врагов в броне, префикс, цветное HP, режим HP, броня, руки, количество предметов, упрощение вдали; `canSee` сохраняет отсутствие сквозьстенного рендера; `compileJava` зелёный.
  - Verification: `compileJava`, `git diff --check`.

## Phase 15: Порт NameTags (этап 2 — шейдерный стек донора)

- [x] Task 42: Шейдерные ресурсы донора
  - Status: шейдеры `nametag_text`, `nametag_text_blur`, `nametag_texture`, `nametag_rect`, `nametag_liquidglass_rect`, `nametag_svg` адаптированы под GLSL 330/UBO; `circle` не нужен (используется только `Trajectories` донора); чужие шейдеры не тронуты.
- [x] Task 43: Шейдерный Java-стек донора
  - Status: `NameTagPipelines`/`NameTagRenderer` на `RenderPipeline`/UBO; std140, uniform-имена, атрибуты и depth проверены; liquidglass использует Kawase-бэкдроп с LOD 0 вместо донорской mip-цепочки (нет API в 1.21.11).
- [x] Task 44: Данные, анимации и иконки NameTags
  - Status: `NameTagData`, `NameTagAnimations`, `NameTagFont` (`a/aa/c/cc`), `NameTagSvg`, кэш спрайтов портированы; метрики, кривые и гистерезис сверены с донором; `VoiceIcon` = `NONE`.
- [x] Task 45: NameTagCache с безопасной видимостью
  - Status: `LEQUAL_DEPTH_TEST`, `depthWrite(false)`, `canSee` с кэшем на тик; `disableDepthTest`/`glDepthFunc(519)`/`FramebufferSwap` не переносятся.
- [x] Task 46: Переход рендера на 3D и финальная сборка
  - Status: рендер через `EventRender3D`, fallback на 2D при ошибке шейдеров, `Ванильные неймтеги` управляет лейблом; `test obfuscateJar` зелёный.
  - Verification: `compileJava`, `test obfuscateJar`, `git diff --check`; релиз и бамп версий не делать.

## Phase 16: Порт FakePlayer

- [x] Task 47: Модуль `FakePlayer` и настройки донора
  - Status: класс создан, настройки и логика спавна перенесены из донорского модуля в API FluxVisuals.
  - Files: `mod/src/main/java/ru/fluxvisuals/module/impl/utils/FakePlayer.java`.

- [x] Task 48: События тика, клика и смены мира
  - Status: обработчики подключены через `EventInit`; урон/звуки/тотем/респавн перенесены без упрощений.
  - Files: `FakePlayer.java`.

- [x] Task 49: Регистрация и финальная сборка
  - Status: модуль добавлен в `Manager`; ожидают `compileJava`, `test obfuscateJar`, `git diff --check`.
  - Files: `mod/src/main/java/ru/fluxvisuals/module/api/Manager.java`

## Phase 17: ESP/неймтеги по визуалу донора, Ambient и оптимизации

- [x] Task 50: Отдельный `NameTags` удалён, functionality перенесена в `ESP`
  - Acceptance: один модуль `ESP`; настройки `Тип сущности`, `Показывать`, `Цвет`, `Размер текста` (1.3), `Ванильные неймтеги`; старый раздел конфига мигрируется; подавление ванильного лейбла работает через `ESP`.
  - Verification: `compileJava`, валидность `game/fluxvisuals/configs/cfg/default.json`.
  - Files: `ESP.java`, `Config.java`, `PlayerEntityRendererMixin.java`, `TooltipRegistrar.java`, `default.json`.

- [x] Task 51: 2D-слой лейблов вместо старого world-space рендера
  - Acceptance: вертикальная полоска HP с ghost-затуханием, consume badge, leader line, ряд экипировки, плашка с именем/HP/дистанцией на тёмной MICA-плашке; виртуальный экран `framebuffer / 2`, палитра и масштабирование по дистанции как у донора; 30 lane раскладки; старые шейдеры `nametag_*` и 2D-fallback со сквозной отрисовкой удалены.
  - Verification: `compileJava`, `git diff --check`.
  - Files: `module/impl/visuals/esp/EspLabels.java`, `EspProjection.java`, `EspLabelLayout.java`, `EspPalette.java`.

- [x] Task 52: Окклюзия лейблов
  - Acceptance: луч из камеры в три точки сущности в тике; метка не рисуется, если её закрывает блок; прицел форсирует фокус; `disableDepthTest` и `glDepthFunc(519)` не используются.
  - Verification: `compileJava`; визуальная проверка в мире ожидается.
  - Files: `EspLabels.java`.

- [x] Task 53: `Ambient` и оптимизации `MotionBlur`/`KillEffect`
  - Acceptance: три донорских mixin и настройки; шейдерный backend не изобретён; `MotionBlur` — CPU-gate и адаптивные сэмплы 1..24; `KillEffect` — без лишних reflection/аллокаций, матрицы и texture ID переиспользуются; UBO и длительности не тронуты.
  - Verification: `compileJava`.
  - Files: `Ambient.java`, три mixin, `MotionBlur.java`, `KillEffect.java`.

- [ ] Task 54: Финальная проверка и замена ассета `v1.1.6`
  - Acceptance: `runClient` без принудительного убийства; `test obfuscateJar`, `git diff --check`, `git status`; jar скопирован в `game/mods`, ассет `v1.1.6` заменён с сверкой digest; пользователь подтверждает ESP с окклюзией, MotionBlur, Kill Effect, Ambient и остальные порты.
  - Verification: логи `C:\Temp\opencode\runclient-esp2.log`; `ESP` включён, `InvalidInjection`/`Mixin transformation`/`C1102` — 0; `test obfuscateJar` BUILD SUCCESSFUL; ассет `v1.1.6` — `sha256:0e454092da00737617eba8123a26c2a75289027a7cdee5ced124b1c26ee124b0`, размер `114405142`.
  - Status: сборка и замена ассета выполнены; ожидает визуальной проверки; новый бамп/тег не делать без отдельного подтверждения..

## Phase 18: Объединение Shader Fog в Ambient

- [x] Task 55: Полное объединение модуля и шейдеров
  - Acceptance: отдельный `ShaderFog` удалён; его пять режимов и настройки перенесены в `Ambient`; сохранены исходные `ambient_sky*`, добавлены совместимые `.vsh/.fsh`; `Sky mode = Shader` реально рисует оба семейства шейдеров.
  - Verification: `compileJava`, `test` зелёные; `AmbientSkyShaderTest` проверяет упаковку ассетов и UBO.
  - Files: `Ambient.java`, `AmbientSkyPipeline.java`, `WorldRendererMixin.java`, `Manager.java`, `assets/fluxvisuals/shaders/shaders/ambient/*`, `ShaderFog.java` (удалён).

- [x] Task 56: Миграция конфига и ченджлог
  - Acceptance: старый раздел `Shader Fog` переносит включение, режим и настройки в `Ambient`; `Mode` превращается в `Sky shader = Fog <mode>` только если старый модуль был включён; упоминание объединения добавлено в ченджлог; новый бамп/тег не делается.
  - Verification: `compileJava`, `test`, `git diff --check` (только LF→CRLF warnings).
  - Files: `Config.java`, `ChangelogPanel.java`.

- [x] Task 57: Проверка клиента и повторная замена ассета `v1.1.6`
  - Acceptance: `runClient` без принудительного kill; нет `InvalidInjection`, `Mixin transformation`, `C1102`, shader compile errors; `test obfuscateJar`, `git status`, замена ассета `v1.1.6` с сверкой SHA256/размера; пользователь подтверждает визуал Ambient.
  - Verification: лог `C:\Temp\opencode\runclient-ambient2.log`; `gh release view v1.1.6`.
    - Status: пользователь сообщил, что ванильное небо просвечивало. Исправлено: HEAD-cancel для всех шейдерных режимов, облака скрываются, непрозрачный композит `ambient_sky_opaque.fsh`; `test` зелёный. `runClient` завершился `BUILD SUCCESSFUL`, визуал подтверждён пользователем: «Небо полностью заменено».

- [x] Task 58: Замена ассета `v1.1.6` после визуального подтверждения
  - Acceptance: `test obfuscateJar`, замена ассета через `gh release upload --clobber`, сверка SHA256/размера; новый бамп/тег не создаётся.
  - Status: `obfuscateJar` успешен с явным JDK 25 (`-PgrunteonJava`). После правок Fabric Loader/Zoom/DynamicLights ассет пересобран повторно: JAR 114414199 байт, `sha256:a6d486f71acc2ab7b9922f9990efdc56bb9a0f4b98b1c6f6b08444c23878fe63`. Ассет `fluxvisuals-1.1.6.jar` в релизе `v1.1.6` заменён через `--clobber`, размер и digest скачанной копии совпадают; локальная копия в `game/mods` обновлена. Новый бамп/тег не создавался.

## Phase 17: Лаунчер и исправление модулей

- [x] Task 59: Поиск в «Моих файлах» и выбор версии Fabric Loader
  - Acceptance: фильтр по имени в «Моих файлах»; версия Fabric Loader выбирается, сохраняется и используется при запуске; FluxVisuals 1.1.6 / MC 1.21.11 работает с более старой и более новой версией загрузчика через проверку совместимости.
  - Status: поиск добавлен в `#fileQuery` и фильтрует список по названию/описанию. В настройках появился список версий Fabric Loader (`auto` + версии из meta.fabricmc.net), значение сохраняется в `fabricLoaderVersion` и реально подставляется в classpath; зависимости загрузчика берутся из метаданных выбранной версии. Минимальная совместимая версия снижена до 0.17.3 (по Fabric API 0.141.6+1.21.11), несовместимые варианты отключены в UI и отклоняются при запуске понятной ошибкой; проверяется также MC 1.21.11. Сборка лаунчера зелёная, `node --check` зелёный.

- [x] Task 60: Восстановление работы `Zoom`
  - Acceptance: клавиша и настройка реально меняют FOV, отпускание возвращает ванильный FOV, нет конфликта с `Custom FOV`.
  - Status: исправлено — `getCurrentFov()` подключён к `GameRendererMixin` на RETURN, добавлен `BindSettings` с клавишей Z и hold-логикой через `KeyUtil.isKeyDown`. `compileJava`/`test` зелёные, `runClient` без миксин-ошибок.

- [x] Task 61: Восстановление работы `DynamicLights` как в одноимённом моде
  - Acceptance: подсветка источников света работает; настройка дальности удалена; фиксированные дальность/значения как в моде Dynamic Lights.
  - Status: переведено на client-side блоки `minecraft:light[level=N]` с ванильным пересчётом освещения; уровни 3/6/9/15 по данным донора, горящие сущности = 15. Удалены `Radius`/`Strength` и декоративный рендер крестов. `compileJava`/`test` зелёные, `runClient` без миксин-ошибок.

- [x] Task 62: Бесплатная обфускация managed-кода лаунчера
  - Acceptance: обфускация без платных и слабых инструментов; сохраняются работоспособность WPF/WebView2, публичный API, XAML, JSON-контракты и embedded-ресурсы; релиз не публикуется без подтверждения.
  - Status: добавлен `tools/LoaderObfuscator` на `dnlib 4.5.0` (MIT), встроенный в `FluxVisualsLoader.csproj` target'ом после компиляции до копирования в `bin` и `publish`. Переименованы безопасные internal/private типы, методы и поля; все 1516 `ldstr` зашифрованы XOR и декодируются рантайм-хелпером, который сам тоже получает случайное имя. Публичные типы/члены, XAML-поля и обработчики, JSON-ключи, `DllImport`, имена ресурсов оставлены без изменений. `dotnet build -c Release` и `dotnet publish -c Release -r win-x64 --self-contained true` зелёные; smoke-run показал окно `FluxVisuals` и корректно закрылся, `config.json` после запуска валиден. Локальный артефакт: `C:\Temp\opencode\obf-publish\FluxVisualsLoader.exe`, `72600593` байт, `sha256:ce09ceddc571086503a1da046be2007720bd5584458f011fb41ae08aedbdbf97`. Версия в csproj остаётся `1.0.18`; GitHub-релиз и загрузка ассета не выполнялись.
  - Files: `tools/LoaderObfuscator/LoaderObfuscator.csproj`, `tools/LoaderObfuscator/Program.cs`, `loader/Core/StringObfuscator.cs`, `loader/FluxVisualsLoader.csproj`.

- [x] Task 63: Анти-дебаг и непрозрачные ветвления в обфускаторе лаунчера
  - Acceptance: усилить обфускацию без слома WPF/WebView2; сохранить инкрементальные сборки и корректное имя DLL во всех режимах publish; не публиковать релиз без подтверждения.
  - Status: добавлены `Debugger.IsAttached` в entry point и `Environment.TickCount & 0` в отобранные приватные методы без exception handlers/async; control-flow virtualization не включалась. Исправлена интеграция в `FluxVisualsLoader.csproj`: original из `obj` копируется в `.orig.dll`, в `obj` под тем же именем остаётся obfuscated-версия, после build/publish original восстанавливается. Проверено: `dotnet build -c Release`, `dotnet publish ...`, повторный build зелёные; 1516 decode-вызовов, 1 `Debugger.IsAttached`, 1 `TickCount`, 1 `Environment.Exit`; в несжатом single-file открытый URL отсутствует, XOR-вариант присутствует; smoke-run и `config.json` в норме. Артефакт: `C:\Temp\opencode\obf-publish\FluxVisualsLoader.exe`, `72600593` байт, `sha256:ce09ceddc571086503a1da046be2007720bd5584458f011fb41ae08aedbdbf97`. Пользователь подтвердил оставить версию `1.0.18`; GitHub-релиз `v1.0.18-loader` создан, ассет загружен и проверен скачиванием: `72600593` байт, `sha256:ce09ceddc571086503a1da046be2007720bd5584458f011fb41ae08aedbdbf97`. Коммит `0310da0e`, тег `v1.0.18-loader`, ветка `master` запушена. Ветка `main` остаётся предварительно удалённым снимком и не перезаписывалась.

## Phase 19: Правки лаунчера (28.11.2026)

Перед релизом пользователь попросил убрать админ-панель из лаунчера: вкладка `admin`, админ-IPC и просмотр логов удалены из `loader`. Серверные admin-only API и админка на сайте остаются.

- [x] Task 64: Предпроверка `depends.fabricloader`
  - Acceptance: чтение `depends.fabricloader` из `fabric.mod.json` установленных модов, поддержка строки/объекта и базовых ограничений версии, предупреждение в UI и блокировка запуска при несовместимости с выбранной версией загрузчика.
  - Verification: `dotnet build -c Release`, `node --check`, ручная проверка двух версий.
  - Status: готово. `FabricDependencyService.Collect/Check` + `ModMetaService.ReadFabricLoaderDependency`, IPC `loaderDeps`, блокировка запуска в `LaunchAsync`, UI `#loaderDeps`/`renderLoaderDeps()`. Сборка и `node --check` зелёные; ручная проверка двух версий в UI ещё не проводилась.

- [x] Task 65: Админ-вкладка только для `admin`
  - Acceptance: вкладка `admin` скрыта по умолчанию, показывается только при `role === 'admin'`; админ-команды проверяются в C#, а не по слову из JS.
  - Verification: сборка, `node --check`, smoke-run под разными ролями.
  - Status: снято с релиза по прямому указанию пользователя. Вкладка/секция `admin`, `applyRoleVisibility()` и админ-IPC удалены из лаунчера. Роль по-прежнему приходит с сервера как данные аккаунта, но прав в лаунчере не даёт. Админка на сайте остаётся.

- [x] Task 66: Управление пользователями и поиск по нику в лаунчере
  - Acceptance: список пользователей, поиск по никнейму, выдача/снятие доступа, смена роли через admin-only API; не-админ получает отказ.
  - Verification: сборка, проверка admin/non-admin.
  - Status: снято с релиза по прямому указанию пользователя. `AdminApiService.cs` и все админ-команды/рендер удалены из лаунчера; управление пользователями осталось на сайте через серверные admin-only API.

- [x] Task 67: Логи failed-логинов и просмотр логов в лаунчере
  - Acceptance: сервер пишет причину неудачного входа без секретов; admin-only endpoint отдаёт последние логи с фильтром по нику; вкладка показывает причину и время.
  - Verification: тестовые входы с неверным паролем/без доступа, отображение причины.
  - Status: серверная часть готова и остаётся: `AuthLog.Reason`, CREATE/ALTER для Postgres и SQLite, причины failed-логинов, `GET /api/admin/logs` с поиском/причиной/`limit` 1..500. Просмотр логов в лаунчере удалён вместе с админ-вкладкой. Сборка зелёная; тестовые входы не выполнялись, `auth.db` не трогался.

- [x] Task 68: Поиск по нику и лучшие логи на сайте
  - Acceptance: поиск в админ-панели сайта, отображение причин failed-логинов, доступ только для `role === 'admin'`.
  - Verification: сборка сервера, проверка в браузере.
  - Status: готово локально. `wwwroot/admin/index.html`: поиск пользователей и логов, подписи причин failed-логинов, проверка `isAdmin` в `checkAuth`/логине. API под JWT-политикой `admin`; статическая страница `/admin/` сервером не защищена, только JS-проверкой. Сборка и inline `node --check` зелёные; деплой и проверка в браузере не выполнялись.

- [x] Task 69: Catal с безопасными действиями после подтверждения
  - Acceptance: structured actions от Catal, карточка подтверждения в UI, whitelist действий и пути только внутри `GameDir` в C#, отмена ничего не меняет.
  - Verification: сборка, `node --check`, ручная проверка подтверждения/отмены и попытки выхода за `GameDir`.
  - Status: готово. Сервер разбирает ```flux-actions и пропускает только `toggle_mod`/`remove_mod`/`open_folder` с путями внутри `mods`/`resourcepacks`/`shaderpacks`; лаунчер повторно проверяет whitelist, `Path.GetFullPath` внутри `GameDir`, симлинки и одноразовый `id`. UI показывает карточки «Подтвердить»/«Отмена», при новом вопросе старые предложения сгорают. Сборки и `node --check` зелёные; ручной сценарий подтверждение/отмена ещё не проводился.

- [x] Task 70: Финальная проверка без публикации
  - Acceptance: `dotnet build -c Release`, `node --check`, `git diff --check`, smoke-run; новый бамп/тег/релиз/замена ассета — только после отдельного подтверждения.
  - Status: проверки пройдены. Loader: 0 warnings/0 errors, обфускация сработала; AuthServer: 0 errors, 6 существующих NU1902/NU1903; `node --check` обоих JS — OK; scoped `git diff --check` — чисто. Исправлено восстановление `.orig.dll` до компиляции в `FluxVisualsLoader.csproj`: без этого в сборку попадала старая DLL 1.0.18. По подтверждению пользователя бамп `1.0.19`; артефакт `C:\Temp\opencode\obf-publish-1.0.19\FluxVisualsLoader.exe`, `72621073` байт, `sha256:3d6f4b385a9ba6f068fd39054e4f07d6555fa02927249da93e338d3246cd06c1`, `FileVersion=1.0.19.0`; smoke-run — окно `FluxVisuals`, `exitCode=0`. Коммит `b4990b51`, тег `v1.0.19-loader`, ветка `master` запушены. Релиз создан: https://github.com/sours3s/FluxVisuals/releases/tag/v1.0.19-loader; повторная загрузка ассета дала тот же размер и SHA256. повторная проверка `https://fluxvisuals.fvls.workers.dev/api/mod/version` подтвердила `loaderVersion=1.0.19` и мод `1.1.6`. CI PR `is-a-dev/register#63370`: `Tests`/`Template`/`Label` — success, `mergeable=MERGEABLE`, `mergeStateStatus=BLOCKED`; PR ожидает ревью, домен ещё не резолвится.

## Phase 20: Визуальные правки мода без релиза

Правки сделаны локальными коммитами поверх `673de3d4`; `origin/master` не обновлялся, новый бамп/тег/релиз и замена ассета `v1.1.6` не выполнялись.

- [x] Task 71: Стабилизация HUD при открытом чате
  - Acceptance: один оверлей на кадр, сброс флага в `FluxVisualsClient.onRender()`, без двойного `AnimationSystem.tick()`, исправлены framebuffer bindings в `GlState`.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`; scoped `git diff --check` чистый.
  - Status: локальный коммит `84ace418`, не запушен; визуальная проверка ожидается.

- [x] Task 72: Custom FOV не меняет руки и предмет в руке
  - Acceptance: мир использует выбранный FOV, руки — ванильный; Zoom, Kill Effect FOV и Aspect Ratio сохранены.
  - Verification: байткод 1.21.11 подтвердил отдельный `ProjectionMatrix3.set` для рук; `compileJava` — `BUILD SUCCESSFUL`.
  - Status: локальный коммит `360d113d`, не запушен; нужно проверить в клиенте, что руки остаются ванильными.

- [x] Task 73: ItemPhysics — предмет лежит боком на земле
  - Acceptance: удалены дублирующий подъём по Y и поворот на `90°`; остаётся ванильный ground-трансформ модели.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`; `git diff --check` чистый.
  - Status: локальный коммит `c0143fa7`, не запушен; визуальная проверка ожидается.

- [x] Task 74: NoRender без `Block Overlay` и с рабочим рендером
  - Acceptance: настройка и хук `Block Overlay` удалены; имена переключателей приведены к реальным; `getInstance()` заменён null-safe `isActive()`; удалены мёртвые хуки и `worldRenderer.reload()` при любой смене настройки.
  - Verification: `compileJava` — `BUILD SUCCESSFUL`; поиск по удалённым хукам/старой проверке — 0 совпадений.
  - Status: локальный коммит `de4766c6`, не запушен; визуальная проверка рендера ожидается.

- [x] Task 75: Удаление `SmoothCamera`
  - Acceptance: модуль, регистрация, сглаживание в `CameraMixin` и тултипы удалены; камерные хуки Kill Effect сохранены.
  - Verification: `compileJava` и полный `build` — `BUILD SUCCESSFUL`; поиск `SmoothCamera`/`Smooth Camera` — 0 совпадений.
  - Status: локальный коммит `fea92f6d`, не запушен.

- [ ] Task 76: Визуальная проверка правок пользователем
  - Acceptance: пользователь подтверждает HUD в чате, отдельный FOV рук, лежащий предмет, отсутствие `Block Overlay` и корректный общий рендер.
  - Verification: ручной запуск через loader `v1.0.19`; новый бамп/тег/релиз или замена ассета — только после отдельного подтверждения.
  - Status: пользователь прямо попросил «сделай релиз новый»; публикация `1.1.7` выполняется по этому подтверждению, loader `1.0.19` не меняется.

## Phase 21: Релиз мода 1.1.7

- [x] Task 77: Бамп версии, ченджлог и release notes
  - Acceptance: `mod_version=1.1.7`, ченджлог и release notes описывают визуальные исправления и удаление SmoothCamera.
  - Status: готово к сборке.

- [x] Task 78: Сборка, тег и публикация релиза
  - Acceptance: обфускированный JAR загружен в `v1.1.7`, digest сверен, коммит и тег запушены.
  - Status: сборка/обфускация зелёные, JAR `114405954` байт, `sha256:e7fe4b0dc3bb267294a48150467030537cc18dcd676431cf1e8db1fedec4b895`; коммит `61253414`, тег `v1.1.7` и коммит статусов `91153def` запушены. После переавторизации GH CLI релиз `v1.1.7` опубликован: https://github.com/sours3s/FluxVisuals/releases/tag/v1.1.7; ассет загружен, размер и digest совпадают. Черновик от неудачной попытки удалён. Корень проблемы: аккаунт `sours3s` помечен GitHub (`This account is flagged...`), публичные страницы/git/ассеты отвечают 404/401, REST-список релизов пуст. Видимость возвращена в `public`, доступ не восстановлен. `/api/mod/version` остаётся `1.1.6`, лоадер получает 404 при скачивании.

- [x] Task 79: Восстановление аккаунта GitHub `sours3s`
  - Acceptance: флаг снят, репозиторий и релизы снова публичны, ассеты отвечают 200, `/api/mod/version` подхватывает `1.1.7`, лоадер запускается без 404.
  - Status: отправлен reinstatement-тикет GitHub Support **#5073263** и ответ на авто запрос саппорта (username, локация, email, контекст про 404). Доступ восстановлен без ответа support: репозиторий/релизы/ассеты снова публичны, `/api/mod/version` отдаёт `1.1.7` и loader `1.0.19`. Тикет #5073263 остаётся открытым; новых внешних действий не предпринималось.

## Phase 22: Плавный зум колесом и устранение мерцания HUD в чате

- [x] Task 80: Переработка Zoom — плавный зум и управление колесом мыши
  - Acceptance: клавиша включает плавный зум, колесо меняет силу, возврат FOV плавный; ctrl+колесо и скролл вниз без зума не перехватываются; сборка зелёная.
  - Status: добавлены `Wheel Step`, целевой множитель и плавный возврат; `compileJava`/`build` — `BUILD SUCCESSFUL`, scoped `diff --check` чистый; ждём проверку в игре.

- [x] Task 81: Устранение мерцания HUD при открытом чате
  - Acceptance: нет вложенного RenderPass стекла в GUI-проходе чата, панели не мерцают.
  - Status: `HudRenderBridge` ставит `chatOverlayRendering`, `Hud.isLiquidGlassStyle()` временно выключает стекло, `InGameHudMixin` пропускает `captureHudFrame()`; `compileJava`/`build` зелёные; ждём проверку в игре.

- [ ] Task 82: Визуальная проверка зума и HUD пользователем
  - Acceptance: плавный зум клавишей/колесом, хотбар и ctrl+колесо работают, HUD в чате не мерцает.
  - Status: изменения закоммичены `29b346e8` и запушены в `origin/master`, но не вошли в `v1.1.7`; новый релиз только после подтверждения.

## Phase 23: Отдельный модуль Crit Effect

- [x] Task 83: Выделение крит-эффекта из `HitEffect` в самостоятельный модуль
  - Acceptance: `HitEffect` без изменений; отдельный `CritEffect` в `Manager`; душа, волна по блокам, искры и 6 настроек; подсказки на новом классе; релиз/бамп не делать.
  - Files: `mod/src/main/java/ru/fluxvisuals/module/impl/visuals/CritEffect.java`, `Manager.java`, `TooltipRegistrar.java`.
  - Status: `compileJava` и полный `build` — `BUILD SUCCESSFUL`; scoped `diff --check` чистый (только предупреждение LF→CRLF у нового файла). Коммит `a6efadc5` запушен в `origin/master`. Визуальная проверка эффекта в игре ожидается; бамп/релиз не делались.

## Phase 24: Гибридный SwingAnimation

- [x] Task 84: Типизированный каркас с базовыми режимами
  - Status: `SwingAnimationType` с типизированным `SwingContext`; старые 15 режимов удалены по указанию пользователя, дефолт `Twist`; хуки и `push/pop` не тронуты. `compileJava` зелёный.
- [x] Task 85: Расширение набора режимов из доноров
  - Status: 14 новых режимов (`Off`, `Chop`, `Twist`, `Smooth 2`, `Default`, `Jelly`, `Forward`, `Touch`, `Pander`, `BlockHit`, `Self`, `Self 2`, `Curt`, `Bonk`) + `Custom`; тела перенесены без покадровых накоплений и `System.nanoTime`.
- [x] Task 86: Редактор анимации, подсказки, конфиг и финальная сборка
  - Status: редактор `SwingPoseScreen` добавлен: 8 слайдеров, Save/Reset, скрытые настройки позы сохраняются через `Module.save`, кнопка открытия работает в обоих ClickGUI через `ButtonSetting` action. `compileJava` и `build` зелёные; scoped `diff --check` чистый (только LF→CRLF у новых файлов). Коммит `680ff0e5` запушен в `origin/master`; визуальная проверка в игре ожидается; бамп/релиз не делать.

## Phase 25: HandGlow с градиентом и шейдерами

- [x] Task 87: Шейдерный конвейер подсветки рук
  - Status: 11 шейдеров портированы в `assets/fluxvisuals/shaders/post/` (`hand_mask`, `hand_mask_smooth`, `hand_blur_down/up`, `hand_fill`, `hand_plasma`, `hand_glass`, `hand_outline`, `hand_halo`, `hand_trail`, `hand_glow`). `HandGlowRenderer` строит пайплайны через `RenderPipeline` и UBO 1.21.11: snapshot color/depth до и после руки → маска → smooth → Kawase-подобные blur mips → fill/glass/plasma/outline/glow/trail. Имена сэмплеров и std140-блоков сверены с шейдерами; `compileJava` зелёный.

- [x] Task 88: Цвет, перемешка цветов и градиент
  - Status: модуль `HandGlow` с 18 настройками (`Effects`, `Color Mode`, `Color`, `Fill Opacity`, `Fill Type`, `Plasma Speed`, `Glass Blur`, `Mirror`, `Glow Radius`, `Glow Strength`, `Flame`, `Flame Speed`, `Flame Trail`, `Outline Thickness`, `Both Hands`, `Gradient`, `Second Color`, `Gradient Speed`). Градиент и анимированная перемешка двух цветов перенесены из `player_outline_blit.fsh`/`player_outline_blur.fsh` SystemDLC; пламя и trail — из Blade; режим `Theme` использует акцент темы клиента.

- [x] Task 89: Хуки рендера, регистрация, сборка
  - Status: `@WrapOperation` на `GameRenderer.renderHand` внутри `renderWorld` в `GameRendererMixin`; guard first-person, `IrisCompat.shadersActive()`, panorama, активный `MotionBlur`, player/world и framebuffer. Эффект рисуется строго до HUD, без `blitToScreen`. Модуль зарегистрирован в `Manager`, подсказки добавлены в `TooltipRegistrar`. `compileJava` и полный `build` — `BUILD SUCCESSFUL`; scoped `git diff --check` чистый; коммит `60b0f704` запушен в `origin/master`. Релиз и бамп версии не делались; визуальная проверка ожидается.

## Phase 26: Несколько стилей HUD

- [ ] Task 90: Переключатель стилей и минимум три режима
  - Status: ожидает анализа текущего HUD; дефолт и настройки сохранить.
- [ ] Task 91: Сохранение фикса чата и шейдерного стекла
  - Status: ожидает Task 90; не создавать RenderPass в чате.
- [ ] Task 92: Подсказки, конфиг и финальная сборка
  - Status: ожидает Task 91; бамп/релиз не делать.

## Phase 27: Общая палитра клиента

- [ ] Task 93: Источник палитры и настройки в HUD
  - Status: ожидает анализа текущих источников цвета; цвета должны сохраняться в конфиге.
- [ ] Task 94: Применение палитры к ClickGUI, HUD и ESP
  - Status: ожидает Task 93; стили HUD тоже должны использовать палитру.
- [ ] Task 95: Подсказки, конфиг и финальная сборка
  - Status: ожидает Task 94; бамп/релиз не делать.
