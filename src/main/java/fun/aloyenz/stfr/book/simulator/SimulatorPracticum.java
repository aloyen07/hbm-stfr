package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;

import java.io.IOException;

import net.minecraft.client.renderer.GlStateManager;

import fun.aloyenz.stfr.book.Conclusion;
import fun.aloyenz.stfr.reactor.simulation.BookTimeline;
import fun.aloyenz.stfr.reactor.simulation.Practicum;
import fun.aloyenz.stfr.reactor.simulation.Practicum.Criterion;
import fun.aloyenz.stfr.reactor.simulation.Practicum.Task;

final class SimulatorPracticum {

    private final SimulatorScreen screen;

    SimulatorPracticum(SimulatorScreen screen) {
        this.screen = screen;
    }

    Dialog dialog;
    Task selectedTask = Task.PRESSURE;
    private Task failedTask;
    private boolean viewConditions;
    Criterion hoveredCriterion;
    private Runnable pending;
    private String reason;
    boolean success, folded;

    void show(Dialog next) {
        screen.sim.paused = true;
        screen.input.cancel();
        screen.dragging = null;
        screen.field = null;
        screen.input.clearHits();
        dialog = next;
    }

    void dismiss() {
        dialog = null;
        pending = null;
        screen.input.clearHits();
    }

    void guarded(String violation, Runnable action) {
        if (dialog != null)
            return;
        if (screen.sim.attempt == null || (violation == null && screen.sim.cursor == screen.sim.end)) {
            action.run();
            return;
        }
        reason = screen.sim.cursor < screen.sim.end
                ? screen.tr("Изменение прошлого. Вернитесь в конец истории (>|).",
                        "Editing the past. Return to the latest tick (>|).")
                : violation;
        pending = action;
        show(Dialog.WARNING);
    }

    void advance() {
        screen.sim.step();
        var a = screen.sim.attempt;
        if (a == null || a.result() == Practicum.Result.ACTIVE)
            return;
        success = a.result() == Practicum.Result.PASS;
        if (!success)
            failedTask = a.task;
        if (success) {
            if (screen.panel.passed.add(a.task))
                viewConditions = false;
            if (!screen.isPreview())
                try {
                    BookTimeline.write(screen.root.resolve("panel.gz"), screen.panel);
                } catch (IOException e) {
                    screen.failure(e);
                }
        }
        reason = switch (a.result()) {
            case PASS -> a.task.title(screen.ru);
            case ACCIDENT -> screen.tr("Авария реактора", "Reactor accident");
            default -> screen.tr("Реактор остановлен до выполнения задания", "Reactor stopped before the goal was met");
        };
        screen.sim.attempt = null;
        show(Dialog.RESULT);
    }

    void begin(Task task) {
        try {
            screen.sim = Practicum.start(task);
            screen.s = screen.sim.state;
            screen.fraction = 0;
            screen.panel.speed = 2;
            folded = false;
            dismiss();
            screen.go(0);
        } catch (IllegalStateException e) {
            screen.message(screen.tr("Не удалось подготовить реактор", "Could not prepare reactor"));
        }
    }

    void drawDialog() {
        screen.input.clearHits();
        screen.box(-22, -9, 508, 280, 0xb0000000);
        screen.box(90, 85, 284, 92, LINE);
        screen.box(91, 86, 282, 90, PAPER);
        if (dialog == Dialog.START) {
            screen.mid(selectedTask.title(screen.ru), 98, 94, 268, CYAN);
            screen.mid(
                    screen.tr("Что сделать с текущим экспериментом?", "What should happen to the current experiment?"),
                    98, 111, 268, INK);
            screen.mid(screen.sim.attempt == null
                    ? screen.tr("Новое задание начнётся на паузе", "The new task starts paused")
                    : screen.tr("Текущая попытка завершится без зачёта", "Current attempt will end without credit"), 98,
                    126, 268, GOLD);
            screen.button(screen.tr("Сбросить опыт", "Discard"), 98, 151, 80, false, () -> begin(selectedTask));
            screen.button(screen.tr("Сохранить опыт", "Save experiment"), 181, 151, 110, true, () -> {
                dismiss();
                screen.filesPanel.saveExperiment(() -> begin(selectedTask));
            });
            screen.button(screen.tr("Отмена", "Cancel"), 294, 151, 72, false, this::dismiss);
        } else if (dialog == Dialog.WARNING) {
            screen.mid(screen.tr("§lДействие приведёт к незачёту", "§lThis action will fail the task"), 98, 100, 268,
                    RED);
            screen.mid(reason, 98, 121, 268, INK);
            screen.button(screen.tr("Отмена", "Cancel"), 98, 151, 82, true, this::dismiss);
            screen.button(screen.tr("Продолжить и получить незачёт", "Continue and fail"), 184, 151, 182, false, () -> {
                Runnable action = pending;
                dismiss();
                failedTask = screen.sim.attempt.task;
                screen.sim.attempt = null;
                action.run();
                success = false;
                show(Dialog.RESULT);
            });
        } else {
            screen.mid(success ? screen.tr("§lЗАЧЁТ", "§lPASS") : screen.tr("§lНЕЗАЧЁТ", "§lFAIL"), 98, 95, 268,
                    success ? CYAN : RED);
            screen.mid(reason, 98, 112, 268, INK);
            screen.mid(screen.tr("Свободный режим   /   Пауза", "Free experiment   /   Paused"), 98, 129, 268, DIM);
            screen.button(screen.tr("Закрыть", "Close"), success ? 178 : 98, 151, 108, success, this::dismiss);
            if (!success)
                screen.button(screen.tr("Повторить попытку", "Retry"), 210, 151, 156, true, () -> {
                    selectedTask = failedTask;
                    show(Dialog.START);
                });
        }
    }

    void draw() {
        screen.mid(screen.tr("§l10   /   ПРАКТИКУМ", "§l10   /   PRACTICUM"), 23, 23, 192, GOLD);
        for (var task : Task.values()) {
            int y = 42 + task.ordinal() * 20;
            boolean passed = screen.panel.passed.contains(task);
            screen.mid(passed ? "§l✓" : "" + (task.ordinal() + 1), 23, y + 2, 16, passed ? 0xff91d985 : DIM);
            screen.button(task.title(screen.ru), 40, y, 175, task == selectedTask, () -> {
                selectedTask = task;
                viewConditions = true;
            });
        }
        boolean complete = screen.panel.passed.size() == Task.values().length;
        screen.mid(screen.tr("Зачтено  ", "Passed  ") + screen.panel.passed.size() + " / " + Task.values().length, 23,
                229, complete ? 90 : 192, CYAN);
        if (complete)
            screen.button(viewConditions ? screen.tr("Печать", "Stamp") : screen.tr("Условия", "Criteria"), 115, 227,
                    100, false, () -> viewConditions = !viewConditions);
        screen.mid("§l" + selectedTask.title(screen.ru), 248, 23, 192, INK);
        screen.box(248, 37, 192, 1, LINE);
        String[] briefs = screen.words(
                "Верните давление ядра в рабочий диапазон.|Снимите перегрузку и восстановите щит.|Уравняйте приток и "
                        + "отвод тепла корпуса.|Вручную запустите реактор и "
                        + "наберите мощность.|Замените часть дейтерия тритием через "
                        + "лист F.|Держите мощность реакции в заданном диапазоне."
                        + "|Компенсируйте отказ северной секции без ремонта."
                        + "|Сократите подачу, сохранив мощность реакции.|"
                        + "Добейтесь разрешения на остановку и заглушите реактор.",
                "Restore normal core pressure.|Relieve stress and recover shield integrity.|Balance heat entering and "
                        + "leaving the casing.|Start manually and reach operating "
                        + "power.|Replace some deuterium with tritium via "
                        + "F.|Keep reaction power inside the target band.|"
                        + "Compensate for the north section without repairing it."
                        + "|Reduce injection while maintaining reaction power."
                        + "|Meet shutdown requirements and stop the reactor.");
        screen.lines(briefs[selectedTask.ordinal()], 250, 44, 188, 3, INK);
        if (complete && !viewConditions)
            practiceStamp();
        else {
            screen.mid(selectedTask.seconds == 0
                    ? screen.tr("До полной остановки", "Until fully offline")
                    : screen.tr("Удерживать непрерывно ", "Hold continuously for ") + selectedTask.seconds
                            + screen.tr(" с", " s"),
                    248, 78, 192, CYAN);
            int y = 92;
            for (var criterion : selectedTask.criteria()) {
                boolean hot = screen.over(248, y, 192, 13);
                screen.box(248, y, 192, 13, hot ? LINE : DARK);
                screen.label(criterion.label, 253, y + 2, 166, INK);
                screen.mid("?", 422, y + 2, 14, CYAN);
                if (hot)
                    hoveredCriterion = criterion;
                y += 14;
            }
            screen.lines(selectedTask.rules(screen.ru), 250, 140, 188, 3, GOLD);
            screen.lines(screen.tr("Изменение прошлого и загрузка опыта прерывают попытку.",
                    "Editing history or loading a save ends the attempt."), 250, 172, 188, 3, DIM);
            if (selectedTask.seconds > 0)
                screen.mid(
                        screen.tr("Выход за пределы сбрасывает таймер.", "Leaving the target range resets the timer."),
                        248, 208, 192, DIM);
        }
        screen.button(screen.tr("Приступить", "Start task"), 248, 227, 55, true, () -> show(Dialog.START));
        screen.button(screen.tr("К реактору", "Reactor"), 306, 227, 56, false, () -> screen.go(screen.panel.page));
        screen.button(screen.tr("Задняя обложка", "Back cover"), 365, 227, 75, false, () -> screen.panel.screen = 12);
    }

    private void practiceStamp() {
        GlStateManager.pushMatrix();
        GlStateManager.translate(344, 145, 0);
        GlStateManager.rotate(-7, 0, 0, 1);
        int ink = 0xff923d2a;
        screen.box(-88, -36, 176, 72, 0xffeadfbe);
        Conclusion.stampFrame(ink);
        screen.mid(screen.tr("§lОФИГЕТЬ ВЫ ЗАДРОТ", "§lHOLY COW, WHAT A NERD"), -74, -19, 148, ink);
        screen.mid(screen.tr("Это напоминание, что нужно", "A reminder to go outside"), -74, -7, 148, ink);
        screen.mid(screen.tr("выйти и потрогать траву", "and touch grass"), -74, 2, 148, ink);
        GlStateManager.scale(.75f, .75f, 1);
        screen.mid(screen.tr("Но зачёт сдан", "But you passed"), -88, 17, 176, ink);
        GlStateManager.popMatrix();
    }

    void criterionTip(Criterion criterion) {
        String explanation = switch (criterion) {
            case ONLINE -> screen.tr("1 — реактор в работе. Во время пуска таймер ещё не идёт.",
                    "1 means the reactor is running. Startup time does not count.");
            case PRESSURE_BAND, PRESSURE_MIN ->
                screen.tr("Давление в ядре в миллионах единиц. Показание 1,6 соответствует 1 600 000.",
                        "Core pressure in millions. A reading of 1.6 means 1,600,000.");
            case INTEGRITY -> screen.tr("Прочность щита в процентах. Для восстановления снизьте нагрузку на щит.",
                    "Shield integrity in percent. Reduce stress to let the shield recover.");
            case STRESS -> screen.tr("Суммарная нагрузка на щит. При 100 и выше щит теряет прочность.",
                    "Total shield stress. At 100 or above the shield loses integrity.");
            case PUMP -> screen.tr("Заданная мощность насоса в процентах. Регулятор находится на панели 02.",
                    "Pump setting in percent. Adjust it on panel 02.");
            case NET -> screen.tr(
                    "Приток тепла в корпус минус отвод за тик. Плюс означает "
                            + "нагрев, минус — охлаждение. У нуля температура стабильна.",
                    "Heat entering the casing minus heat removed per tick. Positive means "
                            + "heating, negative means cooling. Near zero the temperature is stable.");
            case OUTPUT550, OUTPUT600, OUTPUT650, OUTPUT700, OUTPUT_BAND ->
                screen.tr("Мощность термоядерной реакции. Генерация электричества учитывается отдельно в GEN.",
                        "Fusion reaction power. GEN measures electrical output separately.");
            case TRITIUM -> screen.tr(
                    "Доля трития в смеси дейтерия и трития внутри ядра."
                            + " После замены капсул состав меняется постепенно.",
                    "Tritium fraction of the deuterium and tritium in the "
                            + "core. The mixture changes gradually after a capsule swap.");
            case FEED -> screen.tr(
                    "Суммарная заданная подача топлива четырёх боковых секций в миллибакетах за секунду симуляции.",
                    "Combined fuel feed setting of the four side sections in millibuckets per simulation second.");
            case KEY_OFF -> screen.tr("0 — ключ выключен. Для штатной остановки выключите KEY и нажмите SSTB.",
                    "0 means the key is off. Turn KEY off and press SSTB for a normal shutdown.");
            case DOWN -> screen.tr("1 — реактор полностью остановлен. Дождитесь завершения процедуры остановки.",
                    "1 means the reactor is offline. Wait for the shutdown sequence to finish.");
        };
        int w = 206;
        var rows = screen.font().listFormattedStringToWidth(explanation, (int) ((w - 12) / 1.2f));
        int h = rows.size() * 10 + 23;
        int x = screen.mx + w + 10 <= 464 ? screen.mx + 8 : screen.mx - w - 8;
        int y = Math.max(2, Math.min(screen.my - 6, 260 - h));
        screen.box(x, y, w, h, CYAN);
        screen.box(x + 1, y + 1, w - 2, h - 2, DARK);
        screen.label(criterion.label, x + 6, y + 5, w - 12, CYAN);
        for (String row : rows) {
            y += 10;
            screen.label(row, x + 6, y + 7, w - 12, INK);
        }
    }

    void checklist() {
        var a = screen.sim.attempt;
        int x = screen.panel.noteX, y = screen.panel.noteY, w = 164, h = folded ? 15 : 99;
        screen.box(x + 2, y + 2, w, h, 0x88000000);
        screen.box(x, y, w, h, 0xfff3e7c7);
        screen.box(x, y, w, 15, 0xffd8c498);
        int pen = 0xff234354;
        screen.label(a.task.title(screen.ru), x + 5, y + 3, w - 24, pen);
        screen.hit(x, y, w, h, () -> {
        });
        screen.hit(x, y, w - 16, 15, () -> {
            int dx = screen.mx - x, dy = screen.my - y;
            screen.input.onDrag(() -> {
                screen.panel.noteX = Math.max(0, Math.min(464 - w, screen.mx - dx));
                screen.panel.noteY = Math.max(0, Math.min(262 - 99, screen.my - dy));
            });
        });
        screen.mid(folded ? "+" : "−", x + w - 16, y + 3, 16, pen);
        screen.hit(x + w - 16, y, 16, 15, () -> folded = !folded);
        if (folded)
            return;
        int row = y + 20;
        for (var check : a.task.criteria()) {
            double value = check.value(screen.s);
            boolean met = check.met(value);
            if (screen.over(x, row - 2, w, 12))
                hoveredCriterion = check;
            int color = met ? 0xff286646 : pen;
            screen.label(met ? "[x]" : "[ ]", x + 4, row, 13, color);
            screen.label(check.label, x + 19, row, 91, color);
            screen.mid(num(value), x + 111, row, 49, color);
            row += 12;
        }
        if (screen.sim.cursor < screen.sim.end)
            screen.mid(screen.tr("История • таймер на паузе", "History • timer paused"), x + 3, y + 58, w - 6, pen);
        else if (a.task.seconds > 0) {
            screen.label(screen.tr("Удержание", "Hold") + "   " + num(a.held() / 20D) + " / " + a.task.seconds + " s",
                    x + 5, y + 58, w - 10, pen);
            screen.box(x + 5, y + 69, w - 10, 2, 0xffcbbd9e);
            screen.box(x + 5, y + 69, (w - 10) * a.held() / (20 * a.task.seconds), 2, 0xff286646);
        }
        screen.lines(a.task.rules(screen.ru), x + 5, y + 75, w - 10, 2, 0xff923d2a);
    }
}
