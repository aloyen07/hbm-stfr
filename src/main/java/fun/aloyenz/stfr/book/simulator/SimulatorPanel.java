package fun.aloyenz.stfr.book.simulator;

import java.util.*;

import fun.aloyenz.stfr.reactor.simulation.Practicum;

/** Layout and expressions live outside the experiment, so rewinding cannot undo an edit. */
final class SimulatorPanel {

    int screen, page, mathPage, fusionPage, spinPage, shieldPage, thermalPage, energyPage, speed = 2;
    boolean mute;
    Set<Practicum.Task> passed = new HashSet<>();
    int noteX = 24, noteY = 40;
    List<Page> pages = new ArrayList<>();
    Map<String, String> variables = new LinkedHashMap<>();
    enum Kind {

        VALUE,
        BAR,
        GRAPH,
        PIE,
        LAMP,
        TEXT,
        MONITOR,
        BUTTON,
        SWITCH,
        SLIDER,
        LINE
    }
    static class Widget {

        int x, y, w = 2, h = 1, color, seconds = 120;
        double max = 100;
        Kind kind = Kind.VALUE;
        String label = "", source = "SHIELD";
        Widget copy() {
            Widget b = new Widget();
            b.x = x;
            b.y = y;
            b.w = w;
            b.h = h;
            b.kind = kind;
            b.label = label;
            b.source = source;
            b.color = color;
            b.max = max;
            b.seconds = seconds;
            return b;
        }
    }
    static class Page {

        String title;
        List<Widget> items = new ArrayList<>();
        Page(String name) {
            title = name;
        }

        Page add(Kind kind, String text, int x, int y, int w, int h) {
            Widget b = new Widget();
            b.kind = kind;
            b.source = text;
            b.x = x;
            b.y = y;
            b.w = w;
            b.h = h;
            items.add(b);
            return this;
        }

        Page copy() {
            Page p = new Page(title + " +");
            for (Widget b : items)
                p.items.add(b.copy());
            return p;
        }
    }
    double eval(String source, Map<String, Double> values) {
        try {
            Parser p = new Parser(source, values);
            double result = p.compare();
            return p.i == p.s.length() && Double.isFinite(result) ? result : Double.NaN;
        } catch (IllegalArgumentException ex) {
            return Double.NaN;
        }
    }

    void expand(Map<String, Double> data) {
        variables.forEach((name, source) -> {
            double value = eval(source, data);
            if (Double.isFinite(value))
                data.put(name, value);
        });
    }
    private static class Parser {

        final String s;
        final Map<String, Double> data;
        int i;
        Parser(String s, Map<String, Double> data) {
            this.s = s.replace(" ", "").replace("$", "").toUpperCase(Locale.ROOT);
            this.data = data;
        }

        boolean eat(String token) {
            if (!s.startsWith(token, i))
                return false;
            i += token.length();
            return true;
        }

        double compare() {
            double left = sum();
            if (eat(">="))
                return left >= sum() ? 1 : 0;
            if (eat("<="))
                return left <= sum() ? 1 : 0;
            if (eat("=="))
                return left == sum() ? 1 : 0;
            if (eat("!="))
                return left != sum() ? 1 : 0;
            if (eat(">"))
                return left > sum() ? 1 : 0;
            if (eat("<"))
                return left < sum() ? 1 : 0;
            return left;
        }

        double sum() {
            double n = product();
            while (true) {
                if (eat("+"))
                    n += product();
                else if (eat("-"))
                    n -= product();
                else
                    return n;
            }
        }

        double product() {
            double n = part();
            while (true) {
                if (eat("*"))
                    n *= part();
                else if (eat("/"))
                    n /= part();
                else
                    return n;
            }
        }

        double part() {
            if (eat("-"))
                return -part();
            int start = i;
            while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || "._".indexOf(s.charAt(i)) >= 0))
                i++;
            String name = s.substring(start, i);
            if (!eat("("))
                return data.containsKey(name) ? data.get(name) : Double.parseDouble(name);
            double a = compare();
            double result = switch (name) {
                case "" -> a;
                case "ABS" -> Math.abs(a);
                case "SQRT" -> Math.sqrt(a);
                case "MIN", "MAX" -> {
                    if (!eat(","))
                        throw new IllegalArgumentException();
                    yield name.equals("MIN") ? Math.min(a, compare()) : Math.max(a, compare());
                }
                default -> throw new IllegalArgumentException();
            };
            if (!eat(")"))
                throw new IllegalArgumentException();
            return result;
        }
    }
}
