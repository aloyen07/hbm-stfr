package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

final class SimulatorCharts {

    private final SimulatorScreen screen;

    SimulatorCharts(SimulatorScreen screen) {
        this.screen = screen;
    }

    void instruments() {
        String keys = switch (screen.panel.page) {
            case 2 -> "CTEMP CPRESS RPM RXHE RR CFUEL CHE4";
            case 3 -> "SHIELD SSTRESS PSTRESS SPSTRESS RSTRESS MSSR CAP";
            case 5 -> "TEMP PRESS CASEHE4 CASEFUEL HTR COOL RAD";
            case 6 -> "WATER STEAM STEAMRATE COLD HOT FLOWRATE OPEN";
            default -> "GEN ENERGY RESERVE RXHE HEATIN HEATOUT PRODUCTS";
        };
        String[] names = switch (screen.panel.page) {
            case 2 -> screen.words("Температура|Давление|Вращение|Мощность|Скорость реакции|Топливо|Гелий",
                    "Temperature|Pressure|Rotation|Power|Rate|Fuel|Helium");
            case 3 -> screen.words("Щит|Нагрузка щита|Давление|Вращение|Жёсткость|MSSR|Заряд",
                    "Shield|Shield stress|Pressure|Spin|Rigidity|MSSR|Charge");
            case 5 -> screen.words("Температура|Давление|Гелий|Топливо|Теплопередача|Охлаждение|Радиация",
                    "Temperature|Pressure|Helium|Fuel|Heat transfer|Cooling|Radiation");
            case 6 -> screen.words("Вода|Пар|Пар за тик|Холодный|Горячий|Циркуляция|Проходимость",
                    "Water|Steam|Steam per tick|Cold|Hot|Flow|Passability");
            default -> screen.words("Выработка HE/t|Буфер HE|Резерв HE|Мощность|Приток тепла|Отвод тепла|Продукты mB",
                    "Generation HE/t|Buffer HE|Reserve HE|Power|Heat in|Heat out|Products mB");
        };
        String[] tokens = keys.split(" ");
        for (int i = 0; i < 7; i++) {
            int y = 44 + i * 16;
            if (i % 2 == 0)
                screen.box(248, y, 192, 15, DARK);
            screen.controls.row(names[i] + "   §8" + tokens[i], num(screen.values.get(tokens[i])), y + 3);
        }
        graph(tokens[0], 248, 162, 192, 59, 120, 0, CYAN);
    }

    private double sampleValue(Map<String, Double> sample, String key) {
        if (!screen.panel.variables.containsKey(key))
            return sample.getOrDefault(key, 0D);
        var expanded = new LinkedHashMap<>(sample);
        screen.panel.expand(expanded);
        return expanded.getOrDefault(key, 0D);
    }

    void graph(String source, int x, int y, int w, int h, int seconds, double max, int color) {
        screen.box(x, y, w, h, DARK);
        String[] keys = source.split(";");
        long start = Math.max(screen.sim.first(), screen.sim.end - seconds * 20L);
        long span = Math.max(1, screen.sim.end - start);
        for (Long tick : screen.sim.events.tailMap(start).keySet())
            screen.box(x + (int) ((tick - start) * (w - 1) / span), y + 11, 1, h - 11, LINE);
        for (int k = 0; k < Math.min(4, keys.length); k++) {
            String key = keys[k].trim().toUpperCase(Locale.ROOT);
            int c = k == 0 ? color : COLORS[(k + (color == GOLD ? 1 : 0)) % COLORS.length];
            int a = x + w * k / keys.length;
            screen.label(key + " " + num(screen.values.getOrDefault(key, Double.NaN)), a + 2, y + 2,
                    w / keys.length - 4, c);
            double high = max, low = 0;
            var samples = screen.sim.samples.tailMap(start);
            for (var sample : samples.values()) {
                double n = sampleValue(sample, key);
                if (max <= 0)
                    high = Math.max(high, n);
                low = Math.min(low, n);
            }
            int prev = -1, last = -1;
            for (var entry : samples.entrySet()) {
                int u = x + (int) ((entry.getKey() - start) * (w - 1) / span);
                double n = sampleValue(entry.getValue(), key);
                int v = y + h - 2 - (int) ((h - 15) * Math.min(1, (n - low) / Math.max(1e-12, high - low)));
                if (prev < 0)
                    prev = v;
                screen.box(u, Math.min(v, prev), 1, 1 + Math.abs(v - prev), c);
                if (last >= 0 && u - last > 1)
                    screen.box(last, prev, u - last, 1, c);
                last = u;
                prev = v;
            }
        }
        if (screen.sim.cursor >= start && screen.sim.cursor < screen.sim.end)
            screen.box(x + (int) ((screen.sim.cursor - start) * (w - 1) / span), y + 11, 1, h - 11, INK);
        if (screen.over(x, y, w, h) && !screen.edit) {
            var point = screen.sim.samples.floorEntry(start + span * (screen.mx - x) / Math.max(1, w - 1));
            if (point != null) {
                screen.box(screen.mx, y + 11, 1, h - 11, INK);
                screen.tip = num(point.getKey() / 20D) + " s";
                for (String key : keys)
                    screen.tip += "   " + key + " " + num(sampleValue(point.getValue(), key));
                screen.hit(x, y, w, h, () -> screen.sim.seek(point.getKey()));
            }
        }
    }

    void pie(String prefix, int x, int y, int w, int h) {
        screen.box(x, y, w, h, DARK);
        double total = 0;
        for (var e : screen.values.entrySet())
            if (e.getKey().startsWith(prefix))
                total += e.getValue();
        if (total <= 0) {
            screen.mid("—", x, y + h / 2 - 4, w, DIM);
            return;
        }
        int r = Math.min(w / 4, h / 2) - 2, i = 0;
        double angle = 0;
        GlStateManager.disableTexture2D();
        for (var e : screen.values.entrySet())
            if (e.getKey().startsWith(prefix) && e.getValue() > 0) {
                int c = COLORS[i++ % COLORS.length];
                double end = angle + Math.PI * 2 * e.getValue() / total;
                GlStateManager.color((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, 1);
                GL11.glBegin(GL11.GL_TRIANGLE_FAN);
                GL11.glVertex2d(x + w / 4, y + h / 2);
                for (int j = 0; j <= 60; j++) {
                    double t = angle + (end - angle) * j / 60;
                    GL11.glVertex2d(x + w / 4 + Math.cos(t) * r, y + h / 2 - Math.sin(t) * r);
                }
                GL11.glEnd();
                angle = end;
            }
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableTexture2D();
        i = 0;
        for (var e : screen.values.entrySet())
            if (e.getKey().startsWith(prefix) && e.getValue() > 0 && (i + 1) * 10 <= h) {
                screen.label(e.getKey().substring(prefix.length()) + " " + num(100 * e.getValue() / total) + "%",
                        x + w / 2, y + 1 + i * 10, w / 2 - 2, COLORS[i % COLORS.length]);
                i++;
            }
    }
}
