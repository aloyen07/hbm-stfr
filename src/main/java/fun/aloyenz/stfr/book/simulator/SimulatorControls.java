package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;
import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.ACCIDENT;
import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.BREAKERS;
import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.LOCKING;
import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.OFFLINE;
import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.RUNNING;
import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.STOPPING;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.resources.I18n;

import fun.aloyenz.stfr.reactor.control.ControlLayout;
import fun.aloyenz.stfr.reactor.simulation.Practicum.Task;

final class SimulatorControls {

    private final SimulatorScreen screen;

    SimulatorControls(SimulatorScreen screen) {
        this.screen = screen;
    }

    void row(String name, String value, int y) {
        screen.label(name, 252, y, 111, DIM);
        screen.mid(value, 365, y, 71, INK);
    }

    void command(String cmd) {
        if (!screen.editable())
            return;
        boolean earlyStop = cmd.equals("SSTB") && screen.s.canStop() && screen.sim.attempt != null
                && screen.sim.attempt.task != Task.STOP;
        screen.practice.guarded(earlyStop ? screen.tr("keep_the_reactor_running_until_you_pass") : null,
                () -> executeCommand(cmd));
    }

    private void executeCommand(String cmd) {
        if (cmd.equals("KEY"))
            screen.s.key = !screen.s.key;
        else if (cmd.equals("SSTB")) {
            if (!screen.s.pulse()) {
                if (screen.s.phase == RUNNING && !screen.s.key)
                    screen.message(screen.tr("needs_6_sections_shield_60_stress_20"));
                else
                    screen.message(screen.tr("command_blocked"));
                return;
            }
            screen.sim.play();
        } else {
            int n = control(cmd);
            if (n < 0) {
                screen.message(screen.tr("unknown_command"));
                return;
            }
            screen.s.controls[n] = screen.s.controls[n] == 0 ? 100 : 0;
        }
        screen.sim.changed(cmd);
    }

    private void launch() {
        screen.button("KEY   " + (screen.s.key ? screen.tr("enabled") : screen.tr("disabled")), 248, 44, 92,
                screen.s.key, () -> command("KEY"));
        screen.button("SSTB", 344, 44, 96, false, () -> command("SSTB"));
        screen.label(screen.tr("breakers") + "    " + Integer.bitCount(screen.s.breakers) + " / 15", 250, 64, 137, DIM);
        if (screen.s.phase == BREAKERS)
            screen.mid(num((2400 - screen.s.age) / 20D) + " " + screen.tr("s"), 388, 64, 50, GOLD);
        for (int i = 0; i < 15; i++) {
            int n = i;
            screen.button("" + (i + 1), 249 + (i % 5) * 38, 78 + 16 * (i / 5), 35, (screen.s.breakers & (1 << i)) != 0,
                    () -> {
                        if (screen.s.phase == BREAKERS)
                            screen.practice.guarded(null, () -> {
                                if (screen.s.breakers == 32767)
                                    screen.s.age = 0;
                                screen.s.breakers ^= 1 << n;
                                screen.sim.changed("#" + (n + 1));
                            });
                    });
        }
        screen.button(screen.tr("fast_start"), 248, 132, 192, screen.s.phase == OFFLINE, () -> screen.practice.guarded(
                screen.s.phase == OFFLINE ? screen.tr("start_manually_fast_start_is_prohibited") : null, () -> {
                    if (screen.sim.fastStart())
                        screen.sim.play();
                    else
                        screen.message(screen.tr("start_unsuccessful"));
                }));
        String hint = switch (screen.s.phase) {
            case OFFLINE -> screen.tr("enable_key_and_press_sstb_fast_start");
            case LOCKING -> screen.tr("hatches_closing");
            case BREAKERS -> screen.tr("close_all_breakers_and_press_sstb");
            case STARTUP -> screen.tr("starting_watch_input_power_and_ignition");
            case RUNNING -> screen.s.key
                    ? screen.tr("check_all_six_sections_turn_key_off")
                    : screen.tr("shutdown_sstb") + "\n" + (screen.tr("shield") + " ") + num(screen.values.get("SHIELD"))
                            + "%  (min 60%)\n" + (screen.tr("stress") + " ") + num(screen.values.get("SSTRESS"))
                            + "%  (max 20%)\n" + (screen.tr("controls.sections") + " ") + screen.s.working() + " / 6";
            case STOPPING -> screen.tr("to_cancel_at_1_12_s_enable");
            case ACCIDENT -> screen.phase();
        };
        screen.lines(hint, 250, 155, 188, 4, screen.s.phase == ACCIDENT ? RED : INK);
        row(screen.tr("phase_time"), num(screen.s.age / 20D) + " " + screen.tr("s"), 201);
        screen.box(248, 216, 192, 3, LINE);
        int period = screen.s.phase == LOCKING
                ? 100
                : screen.s.phase == STOPPING ? 1140 : screen.s.phase == BREAKERS ? 2400 : 1030;
        screen.box(248, 216, (int) (192 * Math.min(1, screen.s.age / (double) period)), 3, CYAN);
    }

    int control(String name) {
        for (int i = 0; i < ControlLayout.COUNT; i++)
            if (ControlLayout.ACTIONS.get(i).equalsIgnoreCase(name))
                return i;
        return -1;
    }

    void set(int index, long v) {
        if (index < 0 || !screen.editable())
            return;
        int n = (int) Math.max(index == ControlLayout.OFFSET ? -100 : 0, Math.min(100, v));
        if (screen.s.controls[index] != n)
            screen.practice.guarded(null, () -> {
                screen.s.controls[index] = n;
                screen.sim.changed(ControlLayout.ACTIONS.get(index) + " " + n);
            });
    }

    private void regulator(int i, String name, int y) {
        int minimum = i == ControlLayout.OFFSET ? -100 : 0;
        int span = 100 - minimum;
        screen.label(name, 249, y + 2, 83, INK);
        screen.button("−", 334, y, 20, false,
                () -> screen.hold(() -> set(i, screen.s.controls[i] - (isShiftKeyDown() ? 10 : 1))));
        screen.button(screen.s.controls[i] + "%", 357, y, 60, false,
                () -> screen.number(name, screen.s.controls[i], minimum, 100, n -> set(i, n)));
        screen.button("+", 420, y, 20, false,
                () -> screen.hold(() -> set(i, screen.s.controls[i] + (isShiftKeyDown() ? 10 : 1))));
        screen.box(249, y + 15, 191, 4, LINE);
        screen.box(249, y + 15, 191 * (screen.s.controls[i] - minimum) / span, 4, CYAN);
        screen.hit(249, y + 13, 191, 9, () -> {
            screen.input.startDrag(() -> set(i, Math.round((screen.mx - 249) * span / 190f + minimum)));
        });
    }

    void factory() {
        switch (screen.panel.page) {
            case 0 -> launch();
            case 1 -> {
                String[] tags = screen.words("list.suppression_pump", 6);
                for (int i = 0; i < tags.length; i++)
                    regulator(i + ControlLayout.SUPPRESSION, tags[i], 45 + i * 25);
                screen.button(screen.tr("heater"), 248, 197, 192, screen.s.controls[ControlLayout.HEATER] != 0,
                        () -> command("HEATER"));
                screen.mid(screen.tr("shift_10_click_value_to_type"), 248, 214, 192, DIM);
            }
            case 4 -> {
                for (int i = 0; i < 6; i++) {
                    int n = i;
                    screen.button(SIDE[i] + " " + screen.s.fuels[i] + "  " + screen.s.amounts[i] + " mB", 248,
                            44 + 16 * i, 192, screen.side == n, () -> screen.side = n);
                }
                regulator(screen.side, screen.tr("feed") + " " + SIDE[screen.side], 145);
                screen.button(screen.s.broken[screen.side] ? screen.tr("repair") : screen.tr("break"), 248, 174, 94,
                        screen.s.broken[screen.side], () -> {
                            if (screen.editable())
                                screen.practice.guarded(
                                        (screen.s.broken[screen.side]
                                                ? (screen.tr("cannot_repair_section") + " ")
                                                : (screen.tr("cannot_disable_section") + " ")) + SIDE[screen.side],
                                        () -> {
                                            screen.s.broken[screen.side] = !screen.s.broken[screen.side];
                                            screen.sim.changed(SIDE[screen.side] + " "
                                                    + (screen.s.broken[screen.side]
                                                            ? screen.tr("disabled")
                                                            : screen.tr("enabled")));
                                        });
                        });
                screen.button(screen.tr("remove"), 346, 174, 94, false,
                        () -> screen.fuelPanel.changeCapsule(screen.side, "", 0, ""));
                screen.lines(screen.tr("up_and_down_need_no_capsule_use"), 249, 197, 189, 3, DIM);
            }
            case 7 -> {
                screen.charts.pie("CORE_", 248, 45, 192, 86);
                List<String> keys = new ArrayList<>();
                for (String k : screen.values.keySet())
                    if (k.startsWith("CORE_") || k.startsWith("RX_"))
                        keys.add(k);
                for (int i = screen.offset; i < Math.min(keys.size(), screen.offset + 5); i++) {
                    String k = keys.get(i);
                    row(k, num(screen.values.get(k)), 138 + (i - screen.offset) * 13);
                }
                screen.navigation.pager(keys.size(), 5, 208);
            }
            case 9 -> {
                screen.charts.graph("CTEMP", 249, 44, 190, 54, 120, 0, CYAN);
                screen.charts.graph("SHIELD;MSSR", 249, 104, 190, 54, 120, 100, GOLD);
                screen.charts.graph("GEN", 249, 164, 190, 54, 120, 0, CYAN);
            }
            case 10 -> {
                List<Long> times = new ArrayList<>(screen.sim.events.descendingKeySet());
                for (int i = screen.offset; i < Math.min(times.size(), screen.offset + 10); i++) {
                    long t = times.get(i);
                    int y = 44 + (i - screen.offset) * 16;
                    screen.button(num(t / 20D) + " " + screen.tr("s"), 248, y, 52, t <= screen.sim.cursor,
                            () -> screen.sim.seek(t));
                    String event = screen.sim.events.get(t);
                    screen.label(event, 305, y + 2, 133, INK);
                    if (screen.over(305, y, 134, 14))
                        screen.tip = event.startsWith("warn.")
                                ? I18n.format("message.hbmstfr.reactor." + event)
                                : event;
                }
                screen.navigation.pager(times.size(), 10, 208);
            }
            default -> screen.charts.instruments();
        }
    }
}
