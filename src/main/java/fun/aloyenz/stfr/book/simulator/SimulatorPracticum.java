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
        reason = screen.sim.cursor < screen.sim.end ? screen.tr("editing_the_past_return_to_the_latest") : violation;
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
            case PASS -> screen.tr(a.task.titleKey());
            case ACCIDENT -> screen.tr("reactor_accident");
            default -> screen.tr("reactor_stopped_before_the_goal_was_met");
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
            screen.message(screen.tr("could_not_prepare_reactor"));
        }
    }

    void drawDialog() {
        screen.input.clearHits();
        screen.box(-22, -9, 508, 280, 0xb0000000);
        screen.box(90, 85, 284, 92, LINE);
        screen.box(91, 86, 282, 90, PAPER);
        if (dialog == Dialog.START) {
            screen.mid(screen.tr(selectedTask.titleKey()), 98, 94, 268, CYAN);
            screen.mid(screen.tr("what_should_happen_to_the_current_experiment"), 98, 111, 268, INK);
            screen.mid(screen.sim.attempt == null
                    ? screen.tr("the_new_task_starts_paused")
                    : screen.tr("current_attempt_will_end_without_credit"), 98, 126, 268, GOLD);
            screen.button(screen.tr("discard"), 98, 151, 80, false, () -> begin(selectedTask));
            screen.button(screen.tr("save_experiment"), 181, 151, 110, true, () -> {
                dismiss();
                screen.filesPanel.saveExperiment(() -> begin(selectedTask));
            });
            screen.button(screen.tr("cancel"), 294, 151, 72, false, this::dismiss);
        } else if (dialog == Dialog.WARNING) {
            screen.mid(screen.tr("lthis_action_will_fail_the_task"), 98, 100, 268, RED);
            screen.mid(reason, 98, 121, 268, INK);
            screen.button(screen.tr("cancel"), 98, 151, 82, true, this::dismiss);
            screen.button(screen.tr("continue_and_fail"), 184, 151, 182, false, () -> {
                Runnable action = pending;
                dismiss();
                failedTask = screen.sim.attempt.task;
                screen.sim.attempt = null;
                action.run();
                success = false;
                show(Dialog.RESULT);
            });
        } else {
            screen.mid(success ? screen.tr("lpass") : screen.tr("lfail"), 98, 95, 268, success ? CYAN : RED);
            screen.mid(reason, 98, 112, 268, INK);
            screen.mid(screen.tr("free_experiment_paused"), 98, 129, 268, DIM);
            screen.button(screen.tr("close"), success ? 178 : 98, 151, 108, success, this::dismiss);
            if (!success)
                screen.button(screen.tr("retry"), 210, 151, 156, true, () -> {
                    selectedTask = failedTask;
                    show(Dialog.START);
                });
        }
    }

    void draw() {
        screen.mid(screen.tr("l10_practicum"), 23, 23, 192, GOLD);
        for (var task : Task.values()) {
            int y = 42 + task.ordinal() * 20;
            boolean passed = screen.panel.passed.contains(task);
            screen.mid(passed ? "§l✓" : "" + (task.ordinal() + 1), 23, y + 2, 16, passed ? 0xff91d985 : DIM);
            screen.button(screen.tr(task.titleKey()), 40, y, 175, task == selectedTask, () -> {
                selectedTask = task;
                viewConditions = true;
            });
        }
        boolean complete = screen.panel.passed.size() == Task.values().length;
        screen.mid((screen.tr("passed") + "  ") + screen.panel.passed.size() + " / " + Task.values().length, 23, 229,
                complete ? 90 : 192, CYAN);
        if (complete)
            screen.button(viewConditions ? screen.tr("stamp") : screen.tr("criteria"), 115, 227, 100, false,
                    () -> viewConditions = !viewConditions);
        screen.mid("§l" + screen.tr(selectedTask.titleKey()), 248, 23, 192, INK);
        screen.box(248, 37, 192, 1, LINE);
        String[] briefs = screen
                .words("list.restore_normal_core_pressure_meet_shutdown_requirements_and_stop_the_reactor", 9);
        screen.lines(briefs[selectedTask.ordinal()], 250, 44, 188, 3, INK);
        if (complete && !viewConditions)
            practiceStamp();
        else {
            screen.mid(selectedTask.seconds == 0
                    ? screen.tr("until_fully_offline")
                    : screen.tr("hold_continuously_for", selectedTask.seconds), 248, 78, 192, CYAN);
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
            screen.lines(screen.tr(selectedTask.rulesKey()), 250, 140, 188, 3, GOLD);
            screen.lines(screen.tr("editing_history_or_loading_a_save_ends"), 250, 172, 188, 3, DIM);
            if (selectedTask.seconds > 0)
                screen.mid(screen.tr("leaving_the_target_range_resets_the_timer"), 248, 208, 192, DIM);
        }
        screen.button(screen.tr("start_task"), 248, 227, 55, true, () -> show(Dialog.START));
        screen.button(screen.tr("practicum.reactor"), 306, 227, 56, false, () -> screen.go(screen.panel.page));
        screen.button(screen.tr("back_cover"), 365, 227, 75, false, () -> screen.panel.screen = 12);
    }

    private void practiceStamp() {
        GlStateManager.pushMatrix();
        GlStateManager.translate(344, 145, 0);
        GlStateManager.rotate(-7, 0, 0, 1);
        int ink = 0xff923d2a;
        screen.box(-88, -36, 176, 72, 0xffeadfbe);
        Conclusion.stampFrame(ink);
        screen.mid(screen.tr("lholy_cow_what_a_nerd"), -74, -19, 148, ink);
        screen.mid(screen.tr("a_reminder_to_go_outside"), -74, -7, 148, ink);
        screen.mid(screen.tr("and_touch_grass"), -74, 2, 148, ink);
        GlStateManager.scale(.75f, .75f, 1);
        screen.mid(screen.tr("but_you_passed"), -88, 17, 176, ink);
        GlStateManager.popMatrix();
    }

    void criterionTip(Criterion criterion) {
        String explanation = switch (criterion) {
            case ONLINE -> screen.tr("1_means_the_reactor_is_running_startup");
            case PRESSURE_BAND, PRESSURE_MIN -> screen.tr("core_pressure_in_millions_a_reading_of");
            case INTEGRITY -> screen.tr("shield_integrity_in_percent_reduce_stress_to");
            case STRESS -> screen.tr("total_shield_stress_at_100_or_above");
            case PUMP -> screen.tr("pump_setting_in_percent_adjust_it_on");
            case NET -> screen.tr("heat_entering_the_casing_minus_heat_removed");
            case OUTPUT550, OUTPUT600, OUTPUT650, OUTPUT700, OUTPUT_BAND ->
                screen.tr("fusion_reaction_power_gen_measures_electrical_output");
            case TRITIUM -> screen.tr("tritium_fraction_of_the_deuterium_and_tritium");
            case FEED -> screen.tr("combined_fuel_feed_setting_of_the_four");
            case KEY_OFF -> screen.tr("0_means_the_key_is_off_turn");
            case DOWN -> screen.tr("1_means_the_reactor_is_offline_wait");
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
        screen.label(screen.tr(a.task.titleKey()), x + 5, y + 3, w - 24, pen);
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
            screen.mid(screen.tr("history_timer_paused"), x + 3, y + 58, w - 6, pen);
        else if (a.task.seconds > 0) {
            screen.label(
                    screen.tr("hold") + "   " + num(a.held() / 20D) + " / " + a.task.seconds + " " + screen.tr("s"),
                    x + 5, y + 58, w - 10, pen);
            screen.box(x + 5, y + 69, w - 10, 2, 0xffcbbd9e);
            screen.box(x + 5, y + 69, (w - 10) * a.held() / (20 * a.task.seconds), 2, 0xff286646);
        }
        screen.lines(screen.tr(a.task.rulesKey()), x + 5, y + 75, w - 10, 2, 0xff923d2a);
    }
}
