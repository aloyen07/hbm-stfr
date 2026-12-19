package fun.aloyenz.stfr.reactor.simulation;

import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.*;
import static fun.aloyenz.stfr.reactor.simulation.Practicum.Criterion.*;

import java.util.*;
import java.util.function.DoublePredicate;
import java.util.function.ToDoubleFunction;

import fun.aloyenz.stfr.reactor.control.ControlLayout;

/** Attempt counters belong to the live timeline, never to a rewindable frame. */
public final class Practicum {

    public enum Task {

        PRESSURE("Стабилизация давления", "Pressure control", 10),
        SHIELD("Восстановление щита", "Shield recovery", 5),
        HEAT("Тепловое равновесие", "Thermal equilibrium", 5),
        START("Холодный старт и выход на мощность", "Cold start to operating power", 10),
        MIX("Переход с D-D на D-T", "Switch from D-D to D-T", 10),
        POWER("Удержание мощности", "Steady power", 60),
        LOSS("Потеря секции", "Section loss", 15),
        ECONOMY("Экономия топлива", "Fuel economy", 30),
        STOP("Штатная остановка", "Normal shutdown", 0);

        private final String ru, en;
        public final int seconds;
        Task(String ru, String en, int seconds) {
            this.ru = ru;
            this.en = en;
            this.seconds = seconds;
        }

        public String title(boolean russian) {
            return russian ? ru : en;
        }

        public String rules(boolean russian) {
            if (this == MIX)
                return russian
                        ? "Меняйте капсулы D и T. Секции и сети фиксированы"
                        : "Swap D and T capsules only. Fixed sections and utilities";
            if (this == START)
                return russian
                        ? "Ручной пуск. Сети, секции и капсулы фиксированы"
                        : "Manual start. Fixed utilities, sections and fuel";
            return russian ? "Не менять сети, секции и капсулы" : "Keep utilities, sections and capsules fixed";
        }

        public List<Criterion> criteria() {
            return switch (this) {
                case PRESSURE -> List.of(ONLINE, PRESSURE_BAND);
                case SHIELD -> List.of(ONLINE, INTEGRITY, STRESS);
                case HEAT -> List.of(PUMP, NET, OUTPUT600);
                case START -> List.of(ONLINE, OUTPUT600);
                case MIX -> List.of(ONLINE, TRITIUM, OUTPUT650);
                case POWER -> List.of(ONLINE, OUTPUT_BAND);
                case LOSS -> List.of(ONLINE, PRESSURE_MIN, OUTPUT700);
                case ECONOMY -> List.of(ONLINE, FEED, OUTPUT550);
                case STOP -> List.of(KEY_OFF, DOWN);
            };
        }

        private boolean matches(BookSimulation state) {
            for (var criterion : criteria())
                if (!criterion.met(criterion.value(state)))
                    return false;
            return true;
        }

        // An empty fuel id represents removal in BookSimulation.load.
        public boolean allowsCapsuleChange(String id) {
            return this == MIX && (id.isEmpty() || id.equals("tritium") || id.equals("deuterium"));
        }
    }
    public enum Result {

        ACTIVE,
        PASS,
        ACCIDENT,
        STOPPED
    }
    /** The briefing, live sheet and assessment all use the same criteria. */
    public enum Criterion {

        ONLINE("ONLINE", s -> s.phase == RUNNING ? 1 : 0, v -> v == 1),
        PRESSURE_BAND("CPRESS / 1M   1.6–1.8", s -> s.core().pressure / 1e6, v -> v >= 1.6 && v <= 1.8),
        PRESSURE_MIN("CPRESS / 1M ≥ 1.5", s -> s.core().pressure / 1e6, v -> v >= 1.5),
        INTEGRITY("SHIELD ≥ 95%", BookSimulation::shield, v -> v >= 95),
        STRESS("SSTRESS < 100", s -> s.core().shieldStress, v -> v < 100),
        PUMP("PUMP ≥ 50%", s -> s.controls[ControlLayout.FLOW], v -> v >= 50),
        NET("−150 ≤ TNET ≤ 150", BookSimulation::netHeat, v -> Math.abs(v) <= 150),
        OUTPUT550("RXHE ≥ 550", s -> s.core().reactionPower, v -> v >= 550),
        OUTPUT600("RXHE ≥ 600", s -> s.core().reactionPower, v -> v >= 600),
        OUTPUT650("RXHE ≥ 650", s -> s.core().reactionPower, v -> v >= 650),
        OUTPUT700("RXHE ≥ 700", s -> s.core().reactionPower, v -> v >= 700),
        OUTPUT_BAND("RXHE   650–930", s -> s.core().reactionPower, v -> v >= 650 && v <= 930),
        TRITIUM("T / (D + T)   40–60%", s -> {
            var mix = s.core().composite().amounts(false);
            double d = mix.getOrDefault("deuterium", 0D), t = mix.getOrDefault("tritium", 0D);
            return 100 * t / Math.max(1, d + t);
        }, v -> v >= 40 && v <= 60),
        FEED("mB/s ≤ 4.8", s -> {
            double feed = 0;
            for (int i = 2; i < 6; i++)
                feed += 20 * StfrFuelFeed.demand(s.controls[i]);
            return feed;
        }, v -> v <= 4.8 + 1e-9),
        KEY_OFF("KEY OFF", s -> s.key ? 1 : 0, v -> v == 0),
        DOWN("OFFLINE", s -> s.phase == OFFLINE ? 1 : 0, v -> v == 1);

        public final String label;
        private final ToDoubleFunction<BookSimulation> measure;
        private final DoublePredicate target;
        Criterion(String label, ToDoubleFunction<BookSimulation> measure, DoublePredicate target) {
            this.label = label;
            this.measure = measure;
            this.target = target;
        }

        public double value(BookSimulation s) {
            return measure.applyAsDouble(s);
        }

        public boolean met(double value) {
            return target.test(value);
        }
    }
    public final Task task;
    private int held;
    public int held() {
        return held;
    }

    public Result result() {
        return result;
    }
    private Result result = Result.ACTIVE;

    private Practicum(Task task) {
        this.task = task;
    }

    public static BookTimeline start(Task task) {
        return prepare(task, BookTimeline.fresh());
    }

    static BookTimeline prepare(Task task, BookTimeline sim) {
        var s = sim.state;
        if (task != Task.START) {
            if (!sim.fastStart())
                throw new IllegalStateException("Ignition failed");
            for (int i = 0; i < 600; i++)
                sim.step();
            switch (task) {
                case PRESSURE, SHIELD -> {
                    s.controls[ControlLayout.PERMEABILITY] = 0;
                    for (int i = 0; i < (task == Task.SHIELD ? 1100 : 100); i++)
                        sim.step();
                }
                case HEAT -> s.controls[ControlLayout.FLOW] = 0;
                case POWER -> s.controls[ControlLayout.PERMEABILITY] = 0;
                case LOSS -> s.broken[2] = true;
                default -> {
                }
            }
            if (s.phase != RUNNING)
                throw new IllegalStateException("Invalid initial state");
        }
        sim.beginTask(new Practicum(task));
        return sim;
    }

    void tick(BookSimulation s, BookSimulation.Phase previous) {
        if (result != Result.ACTIVE)
            return;
        if (task == Task.START && previous == OFFLINE && s.phase == OFFLINE)
            return;
        if (s.phase == ACCIDENT)
            result = Result.ACCIDENT;
        else if (task != Task.STOP && (s.phase == STOPPING || s.phase == OFFLINE))
            result = Result.STOPPED;
        else if ((task == Task.STOP || s.phase == RUNNING) && task.matches(s)) {
            if (++held >= task.seconds * 20)
                result = Result.PASS;
        } else
            held = 0;
    }
}
