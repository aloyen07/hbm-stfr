package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorPanel.Kind;
import static fun.aloyenz.stfr.book.simulator.SimulatorPanel.Page;
import static fun.aloyenz.stfr.book.simulator.SimulatorPanel.Widget;
import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import fun.aloyenz.stfr.reactor.control.ControlLayout;

final class SimulatorPanelEditor {

    private final SimulatorScreen screen;

    SimulatorPanelEditor(SimulatorScreen screen) {
        this.screen = screen;
    }

    void addPage(Page p) {
        screen.panel.pages.add(p);
        screen.go(screen.count() - 1);
        screen.edit = true;
    }

    void custom() {
        if (screen.edit) {
            screen.button("+", 248, 42, 19, true, () -> {
                screen.selected = new Widget();
                for (int y = 0; y < 7; y++)
                    for (int x = 0; x < 4; x += 2) {
                        boolean free = true;
                        for (var b : screen.page().items)
                            if (x < b.x + b.w && x + 2 > b.x && y >= b.y && y < b.y + b.h)
                                free = false;
                        if (free) {
                            screen.selected.x = x;
                            screen.selected.y = y;
                            screen.page().items.add(screen.selected);
                            screen.openDrawer(4);
                            return;
                        }
                    }
                screen.message(screen.tr("Нет места", "No room"));
            });
            screen.button("Aa", 269, 42, 22, false, () -> screen.input(screen.tr("Название", "Title"),
                    screen.page().title, t -> screen.page().title = t));
            screen.button("x2", 293, 42, 22, false, () -> addPage(screen.page().copy()));
            screen.button("<", 317, 42, 18, false, () -> movePage(-1));
            screen.button(">", 337, 42, 18, false, () -> movePage(1));
            screen.button("$", 357, 42, 21, false, () -> {
                screen.selected = null;
                screen.openDrawer(5);
            });
            screen.button("+P", 380, 42, 25, false,
                    () -> addPage(new Page("Panel " + (screen.panel.pages.size() + 1))));
            screen.button("×", 407, 42, 33, false,
                    () -> screen.input(screen.tr("Удалить страницу? Введите OK", "Delete page? Type OK"), "", t -> {
                        if (t.equalsIgnoreCase("OK")) {
                            screen.panel.pages.remove(screen.page());
                            screen.go(0);
                        }
                    }));
            for (int i = 0; i < 4; i++)
                for (int j = 0; j < 7; j++)
                    screen.box(248 + i * 48, 60 + j * 23, 46, 21, 0xff1d3342);
        } else
            screen.mid(screen.tr("Пользовательская панель", "Custom panel"), 248, 44, 192, DIM);
        if (screen.page().items.isEmpty())
            screen.mid(screen.tr("+ прибор    /    $ переменные", "+ instrument    /    $ variables"), 248, 125, 192,
                    DIM);
        for (Widget b : screen.page().items)
            widget(b);
    }

    private void movePage(int delta) {
        int n = screen.panel.page + delta;
        if (n < FACTORY || n >= screen.count())
            return;
        Collections.swap(screen.panel.pages, screen.panel.page - FACTORY, n - FACTORY);
        screen.panel.page = n;
    }

    private String monitor(String source) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < source.length();) {
            char c = source.charAt(i++);
            if (c == '&' && i < source.length() && "0123456789abcdefr".indexOf(source.charAt(i)) >= 0)
                text.append('§');
            else if (c != '$')
                text.append(c);
            else {
                int start = i;
                while (i < source.length() && ("ABCDEFGHIJKLMNOPQRSTUVWXYZ_0123456789".indexOf(source.charAt(i)) >= 0))
                    i++;
                String key = source.substring(start, i);
                text.append(switch (key) {
                    case "STATE" -> screen.s.phase.name();
                    case "SFLUID" -> screen.s.coolant;
                    case "KEY", "BRK", "CORE" -> screen.values.get(key) > 0 ? "ON" : "OFF";
                    default -> num(screen.values.getOrDefault(key, Double.NaN));
                });
            }
        }
        return text.toString();
    }

    private void widget(Widget b) {
        int x = 248 + b.x * 48, y = 60 + b.y * 23, w = b.w * 48 - 2, h = b.h * 23 - 2, c = COLORS[b.color];
        String key = b.source;
        String name = b.label.isEmpty() ? key : b.label;
        double v = screen.panel.eval(key, screen.values);
        double ratio = b.kind == Kind.SLIDER && screen.controls.control(key) == ControlLayout.OFFSET
                ? (v + 100) / 200
                : v / b.max;
        int level = Double.isFinite(ratio) ? (int) (w * Math.min(1, Math.max(0, ratio))) : 0;
        screen.box(x, y, w, h, DARK);
        switch (b.kind) {
            case PIE -> screen.charts.pie(key, x, y, w, h);
            case GRAPH -> screen.charts.graph(key, x, y, w, h, b.seconds, b.max, c);
            case LINE -> screen.box(x, y + h / 2, w, 1, c);
            case TEXT, MONITOR -> {
                String[] lines = key.split("\\|");
                for (int j = 0; j < Math.min(4, lines.length) && 10 * j + 9 < h; j++)
                    screen.label(monitor(lines[j]), x + 2, y + 2 + j * 10, w - 4, c);
            }
            case BUTTON, SWITCH -> {
                boolean on = v > 0;
                screen.box(x, y, w, h, on ? 0xff205361 : LINE);
                screen.mid(name, x + 2, y + h / 2 - 4, w - 4, on ? c : INK);
                screen.hit(x, y, w, h, () -> {
                    if (key.endsWith("_UP") || key.endsWith("_DOWN")) {
                        int index = screen.controls.control(
                                key.substring(0, key.lastIndexOf('_')).replace("FUEL_", "").replace("SECONDARY_", ""));
                        if (index >= 0)
                            screen.hold(() -> screen.controls.set(index,
                                    screen.s.controls[index] + (key.endsWith("_UP") ? 1 : -1)));
                        else
                            screen.message(screen.tr("Неизвестный сигнал", "Unknown command"));
                    } else {
                        screen.controls.command(key);
                        if (screen.practice.dialog == null && b.kind == Kind.BUTTON && !key.equals("SSTB"))
                            screen.input.onRelease(() -> screen.controls.command(key));
                    }
                });
            }
            case LAMP -> {
                screen.box(x + 3, y + h / 2 - 4, 8, 8, v > 0 ? c : LINE);
                screen.label(name, x + 14, y + h / 2 - 4, w - 16, INK);
            }
            default -> {
                screen.mid(name, x + 2, y + 1, w - 4, DIM);
                screen.mid(num(v), x + 2, y + h / 2, w - 4, c);
                if (b.kind != Kind.VALUE)
                    screen.box(x, y + h - 2, level, 2, c);
                if (b.kind == Kind.SLIDER)
                    screen.hit(x, y, w, h, () -> {
                        screen.input.startDrag(() -> screen.controls.set(screen.controls.control(key),
                                Math.round((screen.controls.control(key) == ControlLayout.OFFSET ? 200D : 100D)
                                        * (screen.mx - x) / (w - 1)
                                        - (screen.controls.control(key) == ControlLayout.OFFSET ? 100 : 0))));
                    });
            }
        }
        if (screen.edit) {
            screen.box(x + w - 5, y + h - 5, 5, 5, GOLD);
            screen.hit(x, y, w, h, () -> {
                if (screen.click == 1) {
                    screen.selected = b;
                    screen.openDrawer(4);
                    return;
                }
                int px = screen.mx, py = screen.my, ox = b.x, oy = b.y;
                boolean resize = screen.over(x + w - 8, y + h - 8, 8, 8);
                screen.input.onDrag(() -> {
                    if (resize) {
                        b.w = Math.max(1, Math.min(4 - b.x, Math.round((screen.mx - x) / 48f)));
                        b.h = Math.max(1, Math.min(7 - b.y, Math.round((screen.my - y) / 23f)));
                    } else {
                        b.x = Math.max(0, Math.min(4 - b.w, ox + Math.round((screen.mx - px) / 48f)));
                        b.y = Math.max(0, Math.min(7 - b.h, oy + Math.round((screen.my - py) / 23f)));
                    }
                });
                screen.input.onRelease(() -> {
                    if (Math.abs(screen.mx - px) + Math.abs(screen.my - py) < 3) {
                        screen.selected = b;
                        screen.openDrawer(4);
                    }
                });
            });
        }
    }

    void configure() {
        Widget b = screen.selected;
        screen.label(screen.tr("Настройка прибора", "Instrument settings"), 251, 44, 164, CYAN);
        String[] kinds = screen.words(
                "Число|Шкала|График|Диаграмма|Лампа|Текст|Монитор|Кнопка|Переключатель|Ползунок|Линия",
                "Value|Bar|Graph|Pie|Lamp|Text|Monitor|Button|Switch|Slider|Line");
        screen.button("<   " + kinds[b.kind.ordinal()] + "   >", 251, 60, 186, true, () -> {
            b.kind = Kind.values()[Math.floorMod(b.kind.ordinal() + (screen.click == 1 ? -1 : 1),
                    Kind.values().length)];
            b.source = switch (b.kind) {
                case PIE -> "CORE_";
                case TEXT, MONITOR -> "&a$STATE|$SHIELD";
                case SLIDER, SWITCH -> "LASERS";
                case BUTTON -> "SSTB";
                default -> "SHIELD";
            };
            b.max = b.kind == Kind.GRAPH ? 0 : 100;
            b.h = Math.min(7 - b.y, b.kind == Kind.GRAPH || b.kind == Kind.PIE ? 3 : b.kind == Kind.MONITOR ? 2 : 1);
        });
        screen.button(b.label.isEmpty() ? screen.tr("Подпись", "Label") : b.label, 251, 77, 186, false,
                () -> screen.input("Aa", b.label, t -> b.label = t));
        screen.button(b.source, 251, 94, 153, false, () -> screen
                .input(screen.tr("Источник или формула", "Source or formula"), b.source, t -> b.source = t));
        screen.button("$", 407, 94, 30, true, () -> screen.openDrawer(5));
        screen.button("MAX " + num(b.max), 251, 111, 91, false,
                () -> screen.number("MAX", (long) b.max, Long.MAX_VALUE, n -> b.max = n));
        screen.button(b.seconds + " s", 346, 111, 91, false,
                () -> screen.number("s", b.seconds, 120, n -> b.seconds = (int) Math.max(1, n)));
        for (int i = 0; i < COLORS.length; i++) {
            int n = i;
            screen.box(251 + i * 31, 129, 29, b.color == i ? 11 : 7, COLORS[i]);
            screen.hit(251 + i * 31, 129, 29, 12, () -> b.color = n);
        }
        screen.lines(screen.tr(
                "График: CTEMP;RXHE. MAX 0 для автошкалы. Монитор: &a$STATE|$RPM."
                        + " Лампа: SHIELD<70. Перетаскивайте за угол для изменения размера.",
                "Graph: CTEMP;RXHE. MAX 0 for auto. Monitor: &a$STATE|"
                        + "$RPM. Lamp: SHIELD<70. Drag the corner to resize."),
                251, 147, 185, 6, DIM);
        screen.button(screen.tr("Удалить", "Delete"), 251, 218, 87, false, () -> {
            screen.page().items.remove(b);
            screen.selected = null;
            screen.openDrawer(0);
        });
        screen.button("OK", 342, 218, 95, true, () -> screen.openDrawer(0));
    }

    void dictionary() {
        screen.button(screen.search.isEmpty() ? screen.tr("Поиск", "Search") : screen.search, 250, 42, 106, false,
                () -> screen.input("$", screen.search, t -> {
                    screen.search = t;
                    screen.offset = 0;
                }));
        screen.button("+ fx", 360, 42, 55, false, () -> variable("", ""));
        List<String> names = new ArrayList<>(screen.values.keySet());
        for (String key : screen.panel.variables.keySet())
            if (!names.contains(key))
                names.add(key);
        names.removeIf(k -> !k.contains(screen.search.toUpperCase(Locale.ROOT)));
        for (int i = screen.offset; i < Math.min(screen.offset + 10, names.size()); i++) {
            String k = names.get(i);
            screen.button(k + "    " + num(screen.values.getOrDefault(k, Double.NaN)), 250,
                    60 + 16 * (i - screen.offset), 188, screen.panel.variables.containsKey(k), () -> {
                        if (screen.panel.variables.containsKey(k) && (screen.click == 1 || screen.selected == null))
                            variable(k, screen.panel.variables.get(k));
                        else if (screen.selected != null) {
                            screen.selected.source = screen.selected.kind == Kind.MONITOR
                                    || screen.selected.kind == Kind.TEXT ? "$" + k : k;
                            screen.openDrawer(4);
                        } else
                            variable("", k);
                    });
        }
        screen.navigation.pager(names.size(), 10, 225);
    }

    private void variable(String name, String formula) {
        screen.input(screen.tr("Имя=формула   /   пустая формула удаляет", "Name=formula   /   empty formula deletes"),
                name + "=" + formula, t -> {
                    String[] parts = t.toUpperCase(Locale.ROOT).split("=", 2);
                    String key = parts[0].trim();
                    if (parts.length != 2 || !key.matches("[A-Z][A-Z0-9_]*")
                            || screen.values.containsKey(key) && !screen.panel.variables.containsKey(key))
                        throw new IllegalArgumentException();
                    if (parts[1].trim().isEmpty())
                        screen.panel.variables.remove(key);
                    else {
                        if (!Double.isFinite(screen.panel.eval(parts[1], screen.values)))
                            throw new IllegalArgumentException();
                        screen.panel.variables.put(key, parts[1]);
                    }
                });
    }
}
