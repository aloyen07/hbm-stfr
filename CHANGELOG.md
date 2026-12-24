# HBM:STFR Changelog

## 0.2.1-beta.1

**English**

- Fixed the Monitor Preset Wand failing to apply presets in the Java 8 build ([#7](https://github.com/aloyen07/hbm-stfr/issues/7)).
- Monitors now repair affected saved layouts on load. Custom text is preserved.

**Русский**

- Исправлена ошибка, из-за которой палочка пресетов не применяла шаблоны к мониторам в сборке для Java 8 ([#7](https://github.com/aloyen07/hbm-stfr/issues/7)).
- При загрузке мониторы восстанавливают повреждённые шаблоны. Пользовательские надписи сохраняются.

## 0.2.0-beta.1

[English](#english) · [Русский](#русский)

### English

**Upgrading from 0.1.0-beta.1**

- STFR converts old fuel in capsules and fillers on load, preserving the stored volume.
  Before updating substance bindings, it saves a copy of the configuration as `substances.json.pre-products.bak`.
- Reactors running with legacy core physics keep their previous autopilot behavior until the next startup.

**Reactor operation**

- Produce thermonuclear balefire and schrabidium fuels in the chemical plant.
  Both fuels work in standard and magnetic capsules.
- Collect reaction products in a shared 600,000 mB tank and process fuel residues in PUREX.
- Add an optional secondary cooling loop with adjustable pump speed and preheating.
  Water alone still supports startup.
- Turbine overheating now has its own emergency state and visual effects.
- Level II and III autopilots forecast reactor behavior to adjust fuel flow.
  Level III can bring reserve fuel online and initiate a controlled shutdown.
  Operators can disable automatic emergency shutdown.
- Expanded the in-game guidebook with construction instructions and reactor operating lessons.

**Audio**

- Music now starts fading back in 4 seconds before a voice clip ends by default, reducing the pause after speech.
  In “STFR emergency core effects”, you can adjust this timing or turn off music ducking entirely.

**Performance**

- Devices on the same cable network now share scan results each tick. Fluid ports also reuse reactor section checks.
- The client batches rotor geometry and reuses calculations for core spheres, particles and shadows.
- On supported GPUs, automatic exposure reads brightness measurements asynchronously.

### Русский

**Обновление с 0.1.0-beta.1**

- При загрузке STFR заменяет старое топливо в капсулах и заправщиках с сохранением объёма.
  Перед обновлением привязок веществ мод сохраняет копию настроек в `substances.json.pre-products.bak`.
- На работающих реакторах со старой физикой ядра автопилот сохраняет прежний режим регулирования до следующего пуска.

**Работа реактора**

- Химзавод выпускает термоядерное жар-топливо и термоядерное шрабидиевое топливо.
  Оба подходят для обычных и магнитных капсул.
- Продукты реакций собираются в общем баке на 600 000 mB. Остатки топлива можно переработать в PUREX.
- Добавлен второй контур охлаждения с регулировкой скорости насоса и подогревом.
  Для запуска по-прежнему достаточно воды.
- Для перегрева турбины появились отдельное аварийное состояние и визуальные эффекты.
- Автопилоты II и III уровней регулируют подачу топлива по прогнозу поведения реактора.
  III уровень умеет подключать резервное топливо и начинать штатную остановку.
  Оператор может отключить автоматическую остановку при критических отклонениях.
- В игровом руководстве появились новые инструкции по сборке и уроки по управлению реактором.

**Звук**

- Громкость музыки теперь плавно восстанавливается раньше, чтобы сократить паузу после голосового оповещения.
  По умолчанию громкость начинает расти за 4 секунды до конца записи. В настройках «Эффекты аварийного ядра STFR»
  можно изменить этот интервал или полностью отключить приглушение музыки.

**Производительность**

- Устройства одной кабельной сети используют общий результат обхода в пределах тика.
  Жидкостные порты также используют общие результаты проверки секций реактора.
- Клиент отрисовывает все грани каждого блока ротора за один вызов и повторно использует
  результаты расчётов для сфер ядра, частиц и теней.
- На поддерживаемых видеокартах автоэкспозиция считывает данные о яркости асинхронно.
