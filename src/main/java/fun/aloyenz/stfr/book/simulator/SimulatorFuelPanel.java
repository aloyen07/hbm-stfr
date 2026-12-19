package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;
import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.ACCIDENT;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.EnumFacing;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.book.lesson.Appendices;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Substance;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.simulation.Practicum.Task;
import fun.aloyenz.stfr.reactor.simulation.StfrCoolingConfig;

final class SimulatorFuelPanel {

    private final SimulatorScreen screen;

    SimulatorFuelPanel(SimulatorScreen screen) {
        this.screen = screen;
    }

    // Project the six radial axes using the same two rotations as StructureView.
    private int fuelTarget(boolean draw) {
        if (screen.over(23, 174, 192, 18))
            return (screen.mx - 23) / 32;
        double a = Math.toRadians(screen.camera.yaw()), b = Math.toRadians(screen.camera.pitch());
        int height = screen.s.alerts.isEmpty() ? 135 : 111;
        double radius = 12 * screen.camera.zoom() * (height - 10) / 125;
        int target = -1;
        double nearest = 144;
        for (var direction : EnumFacing.values()) {
            double dx = direction.getXOffset(), dz = direction.getZOffset();
            double rx = dx * Math.cos(a) + dz * Math.sin(a);
            double rz = dz * Math.cos(a) - dx * Math.sin(a);
            int x = 119 + (int) Math.round(radius * rx);
            int y = 38 + height / 2
                    - (int) Math.round(radius * (direction.getYOffset() * Math.cos(b) - rz * Math.sin(b)));
            if (x < 33 || x > 205 || y < 46 || y > 30 + height)
                continue;
            double distance = (screen.mx - x) * (screen.mx - x) + (screen.my - y) * (screen.my - y);
            int n = direction.getIndex();
            if (distance < nearest) {
                nearest = distance;
                target = n;
            }
            if (draw) {
                screen.box(x - 8, y - 7, 16, 14, distance < 144 ? 0xff22665e : DARK);
                screen.mid(SIDE[n], x - 8, y - 4, 16, CYAN);
            }
        }
        return target;
    }

    void model() {
        boolean past = screen.sim.cursor < screen.sim.end;
        screen.label(screen.phase(), 23, 22, 121, screen.s.phase == ACCIDENT ? RED : CYAN);
        if (screen.over(186, 20, 29, 13))
            screen.tip = screen.tr("Сигнализация", "Alarms");
        screen.button(new String[]{screen.tr("Срез", "Cut"), "1/2", "3"}[screen.camera.cut()], 146, 20, 37,
                screen.camera.cut() != 0, () -> screen.camera.nextCut());
        screen.button(screen.panel.mute ? "---" : "♪", 186, 20, 29, !screen.panel.mute, () -> {
            screen.panel.mute = !screen.panel.mute;
            if (screen.panel.mute)
                screen.silence();
        });
        screen.box(23, 38, 192, 135, DARK);
        for (int i = 0; i < 192; i += 12)
            screen.box(23 + i, 38, 1, 135, 0xff152735);
        for (int i = 0; i < 135; i += 12)
            screen.box(23, 38 + i, 192, 1, 0xff152735);
        screen.clip(23, 38, 192, 135);
        try {
            screen.scene.simulate(screen.s, screen.camera.yaw(), screen.camera.pitch(), screen.camera.zoom(),
                    screen.camera.cut());
        } finally {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GlStateManager.disableDepth();
        }
        screen.hit(23, 38, 192, 135, () -> {
            int x = screen.mx, y = screen.my;
            float a = screen.camera.yaw(), b = screen.camera.pitch();
            if (screen.click == 1) {
                screen.camera.reset();
                return;
            }
            screen.input.onDrag(() -> {
                screen.camera.rotate(a + screen.mx - x, b + screen.my - y);
            });
        });
        if (screen.dragging != null)
            fuelTarget(true);
        if (past) {
            screen.box(23, 38, 192, 135, 0x552861bc);
            screen.mid(screen.tr("ИСТОРИЯ  −", "HISTORY  −") + num((screen.sim.end - screen.s.ticks) / 20D) + " s", 23,
                    42, 192, INK);
        }
        if (!screen.s.alerts.isEmpty() && screen.s.phase != ACCIDENT) {
            String key = new ArrayList<>(screen.s.alerts.values()).get((screen.clock / 70) % screen.s.alerts.size());
            screen.box(23, 149, 192, 24, 0xdd391e22);
            screen.lines(I18n.format("message.hbmstfr.reactor." + key), 26, 152, 186, 2, RED);
        }
        for (int i = 0; i < 6; i++) {
            int n = i, x = 23 + i * 32;
            var fuel = CompositeRegistry.current().substances.get(screen.s.fuels[n]);
            boolean hot = screen.over(x, 175, 31, 16);
            screen.box(x, 175, 31, 16, hot ? LINE : n == screen.side ? 0xff205361 : DARK);
            screen.mid(SIDE[n] + " " + (screen.s.broken[n] ? "×" : fuel == null ? "–" : fuel.symbol), x + 1, 177, 29,
                    screen.s.broken[n] ? RED : fuel == null ? DIM : fuel.color | 0xff000000);
            screen.box(x, 189, Math.min(31, (int) (screen.s.amounts[n] * 31L / 100000)), 2, CYAN);
            if (hot)
                screen.tip = SIDE[i] + "   " + screen.s.amounts[i] + " mB";
            screen.hit(x, 175, 31, 16, () -> {
                screen.side = n;
                screen.go(4);
            });
        }
        screen.label(num(screen.sim.cursor / 20D) + " s", 23, 194, 61, DIM);
        screen.box(86, 197, 129, 3, LINE);
        int px = 86 + (int) ((screen.sim.cursor - screen.sim.first()) * 128
                / Math.max(1, screen.sim.end - screen.sim.first()));
        screen.box(86, 197, px - 86, 3, CYAN);
        screen.box(px - 1, 194, 3, 9, INK);
        screen.hit(85, 192, 131, 12, () -> {
            screen.input.startDrag(() -> screen.sim.seek(
                    screen.sim.first() + Math.round((screen.sim.end - screen.sim.first()) * (screen.mx - 86) / 128D)));
        });
        screen.button(screen.sim.paused ? ">" : "II", 23, 207, 36, !screen.sim.paused, screen::toggle);
        screen.button("+1", 62, 207, 32, false, () -> {
            screen.sim.paused = true;
            screen.practice.guarded(null, screen.practice::advance);
        });
        screen.button("−", 98, 207, 21, false, () -> screen.panel.speed = Math.max(0, screen.panel.speed - 1));
        screen.mid("×" + num(SPEED[screen.panel.speed]), 121, 209, 45, CYAN);
        screen.button("+", 168, 207, 21, false,
                () -> screen.panel.speed = Math.min(SPEED.length - 1, screen.panel.speed + 1));
        screen.button(">|", 192, 207, 23, false, () -> screen.sim.seek(screen.sim.end));
        String[] tabs = screen.words("F  Топливо|Контуры|Архив", "F  Fuel|Circuits|Files");
        for (int i = 0; i < 3; i++) {
            int n = i + 1;
            screen.button(tabs[i], 23 + i * 65, 229, 62, screen.drawer == n,
                    () -> screen.openDrawer(screen.drawer == n ? 0 : n));
        }
    }

    void fuels() {
        screen.button(screen.search.isEmpty() ? screen.tr("Поиск", "Search") : screen.search, 250, 42, 87, false,
                () -> screen.input(screen.tr("Поиск", "Search"), screen.search, t -> {
                    screen.search = t;
                    screen.offset = 0;
                    screen.detail = null;
                }));
        screen.button(screen.qty + " mB", 340, 42, 77, false,
                () -> screen.number("mB", screen.qty, 100000, v -> screen.qty = (int) v));
        if (screen.detail != null) {
            screen.mid(Appendices.name(screen.detail), 252, 66, 182, screen.detail.color | 0xff000000);
            String[] tags = screen.words("Масса|Теплоёмкость|Давление|Излучение|Проницаемость|Отвод",
                    "Mass|Heat capacity|Pressure|Radiation|Permeability|Venting");
            double[] nums = {screen.detail.massPerMu, screen.detail.heatCapacityPerMu, screen.detail.pressureWeight,
                    screen.detail.radiativeLossWeight, screen.detail.permeabilityFactor, screen.detail.ventFactor};
            for (int i = 0; i < tags.length; i++)
                screen.controls.row(tags[i], num(nums[i]), 85 + i * 17);
            screen.button("<", 252, 203, 182, false, () -> screen.detail = null);
            return;
        }
        List<Substance> list = new ArrayList<>();
        for (var f : CompositeRegistry.current().substances.values())
            if ((f.id + " " + f.symbol + " " + Appendices.name(f)).toLowerCase(Locale.ROOT)
                    .contains(screen.search.toLowerCase(Locale.ROOT)))
                list.add(f);
        for (int i = screen.offset; i < Math.min(screen.offset + 10, list.size()); i++) {
            var f = list.get(i);
            int y = 59 + 15 * (i - screen.offset);
            screen.box(250, y, 188, 14, screen.over(250, y, 188, 14) ? LINE : PAPER);
            screen.mid(f.symbol, 251, y + 3, 33, f.color | 0xff000000);
            screen.label(Appendices.name(f), 288, y + 3, 146, INK);
            screen.hit(250, y, 188, 14, () -> {
                if (screen.click == 1) {
                    screen.detail = f;
                    return;
                }
                screen.dragging = f;
                screen.input.onRelease(() -> {
                    screen.dragging = null;
                    int slot = fuelTarget(false);
                    if (slot >= 0)
                        changeCapsule(slot, f.id, screen.qty, f.symbol);
                });
            });
        }
        screen.mid(screen.tr("Тяните к секции   /   ПКМ  свойства", "Drag to section   /   RMB  properties"), 250, 212,
                188, DIM);
        screen.navigation.pager(list.size(), 10, 226);
    }

    void circuits() {
        String[] tags = screen.words(
                "Запас HE|Ввод HE/t|Вода mB/t|Отвод пара|Подача холодного|"
                        + "Отвод горячего|Отвод продуктов|Вывод HE/t|Электроды %",
                "Stored HE|Input HE/t|Water mB/t|Steam drain|Cold "
                        + "feed|Hot drain|Products drain|Output HE/t|Electrodes %");
        String[] toggles = screen.words("Ток|Вода|Пар|Топливо", "Power|Water|Steam|Fuel");
        screen.label(screen.tr("Без ограничений", "Unlimited"), 252, 44, 162, CYAN);
        for (int i = 0; i < 4; i++) {
            int n = i;
            screen.button(toggles[i], 250 + i * 47, 58, 45, screen.s.infinite[i], () -> {
                if (screen.editable())
                    screen.practice.guarded(
                            screen.tr("Нельзя менять лимит ресурса «", "Cannot change the resource limit for “")
                                    + toggles[n] + screen.tr("».", "”."),
                            () -> {
                                screen.s.infinite[n] = !screen.s.infinite[n];
                                screen.sim.changed(toggles[n] + " " + screen.s.infinite[n]);
                            });
            });
        }
        for (int i = 0; i < tags.length; i++) {
            int n = i, y = 75 + i * 15;
            screen.label(tags[i], 252, y + 2, 104, INK);
            screen.button("" + screen.s.supply[i], 358, y, 79, false, () -> screen.number(tags[n], screen.s.supply[n],
                    n == 8 ? 100 : n == 0 ? Long.MAX_VALUE : Integer.MAX_VALUE, v -> {
                        if (screen.editable())
                            screen.practice.guarded(screen.tr("Нельзя менять параметр «", "Cannot change “") + tags[n]
                                    + screen.tr("».", "”."), () -> {
                                        screen.s.supply[n] = v;
                                        screen.sim.changed(tags[n] + " " + v);
                                    });
                    }));
        }
        screen.button(screen.tr("Контур   ", "Coolant   ") + screen.s.coolant + "   >", 251, 215, 186, false, () -> {
            if (!screen.editable())
                return;
            List<String> names = new ArrayList<>();
            for (var c : StfrCoolingConfig.catalog())
                names.add(c.fluid());
            names.add("OFF");
            screen.practice.guarded(
                    screen.tr("Нельзя менять теплоноситель контура.", "Changing the coolant is prohibited."), () -> {
                        screen.s.changeCoolant(names.get((names.indexOf(screen.s.coolant) + 1) % names.size()));
                        screen.sim.changed(screen.s.coolant);
                    });
        });
    }

    void changeCapsule(int slot, String id, int amount, String symbol) {
        if (!screen.editable())
            return;
        String violation = null;
        if (screen.sim.attempt != null && !screen.sim.attempt.task.allowsCapsuleChange(id)) {
            if (screen.sim.attempt.task == Task.MIX)
                violation = screen.tr("Разрешены только дейтерий и тритий.", "Only deuterium and tritium are allowed.");
            else
                violation = id.isEmpty()
                        ? screen.tr("Нельзя извлекать капсулы.", "Removing capsules is prohibited.")
                        : screen.tr("Нельзя устанавливать или заменять капсулы.",
                                "Installing or replacing capsules is prohibited.");
        }
        screen.practice.guarded(violation, () -> {
            screen.side = slot;
            screen.s.load(slot, id, amount);
            screen.sim.changed(SIDE[slot] + " " + (id.isEmpty() ? "" : symbol + " ") + amount);
        });
    }
}
