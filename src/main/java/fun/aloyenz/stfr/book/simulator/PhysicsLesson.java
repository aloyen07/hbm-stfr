package fun.aloyenz.stfr.book.simulator;

import fun.aloyenz.stfr.reactor.simulation.PhysicsExperiment;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** One independent set of probe controls per chapter. */
final class PhysicsLesson {

    record Spread(String title, String intro, String equation, String notation, String task) {

    }
    private static final Spread[] RU = {
            new Spread("Температура и скорость",
                    "Скорость реакции зависит от температуры. Перегрев может замедлить синтез.", "rate",
                    "T* — температура пика D–D. При θ = 1 имеем T = T*. ξ — число реакций типа j за тик.",
                    "Найдите вершину графика. Сравните D–D и смесь D–T при том же запасе вещества."),
            new Spread("Подавление", "Чем выше подавление S, тем меньше доля f, доступная для управляемых реакций.",
                    "suppression", "m — число рабочих секций, до четырёх. Скобки означают округление вниз.",
                    "Выставьте S = 100. При m = 4 управляемый синтез прекращается."),
            new Spread("Расход топлива",
                    "Одна реакция D–T расходует по единице дейтерия и трития. В смеси возможен и канал D–D.",
                    "consumption",
                    "Коэффициент a показывает расход вещества i на единицу реакции j. Сумма даёт расход за тик.",
                    "Выберите D–T. Сравните расход D и T в разных точках графика."),
            new Spread("Энергия реакции",
                    "Даже при одинаковой скорости две реакции могут выделять разное количество энергии.", "release",
                    "q — энергия одной реакции. Q — сумма за тик до распределения между ядром, корпусом и потерями.",
                    "Сравните пики D–D и D–T. Для выработки HE важна и доля энергии, которую можно собрать."),
            new Spread("Смещение и разгон",
                    "Смещение b задаёт направление и силу разгона ядра. Знак скорости показывает направление.",
                    "torque",
                    "m — число рабочих секций, до четырёх. A меняет вращение r за тик. Пульт показывает v в RPM.",
                    "Смените знак b. Уменьшите m и сравните разгон до учёта сопротивления."),
            new Spread("Сопротивление",
                    "Чем быстрее вращается ядро, тем сильнее оно тормозится. Влияет и давление корпуса.", "drag",
                    "При |v| от 3 000 RPM в расчёт L входит давление корпуса Pc. Ниже порога действует другой закон.",
                    "Оставьте скорость 100 000 RPM. Поднимите Pc и проследите, как меняются потери за тик."),
            new Spread("Скорость во времени",
                    "Каждый тик к вращению добавляется разгон. Сопротивление направлено против движения.", "spin",
                    "sgn — знак вращения. Формула для |v| от 3 000 RPM. У нуля торможение ступенчатое.",
                    "Выберите снимок и задайте обратное смещение. Найдите момент смены направления. Pc постоянно."),
            new Spread("Установившиеся обороты", "Когда разгон и сопротивление равны, скорость перестаёт меняться.",
                    "balance", "Формула применима при |v*| от 3 000 RPM. Знак скорости совпадает со знаком смещения.",
                    "График даёт прогноз через 600 с при постоянном Pc. "
                            + "Сравните его с пределом v*. Прочерк — вне диапазона.")};
    private static final Spread[] EN = {
            new Spread("Temperature and rate",
                    "Reaction rate depends on temperature. Too much heat can slow fusion down.", "rate",
                    "D–D peaks at θ = 1. Add the reaction counts ξ of all channels j over one tick to get R.",
                    "Find the peak. Compare D–D and D–T with the same total amount of material."),
            new Spread("Suppression",
                    "A higher suppression S reduces the fraction f available to controlled reactions.", "suppression",
                    "m counts working sections, up to four. The brackets round down to an integer.",
                    "Set S to 100. With m = 4 controlled fusion stops."),
            new Spread("Fuel consumption",
                    "D–T consumes one unit each of deuterium and tritium. D–D can also occur in the mixture.",
                    "consumption",
                    "Coefficient a is the amount of substance i used per unit of reaction j. Sum over a tick.",
                    "Choose D–T. Compare D and T consumption at different temperatures."),
            new Spread("Energy release", "Two reactions at the same rate can release different amounts of energy.",
                    "release",
                    "q is energy per reaction. Q is the gross energy per tick before heat routing and losses.",
                    "Compare D–D and D–T peaks. Electrical output also depends on the fraction that can be collected."),
            new Spread("Offset and drive",
                    "Offset b sets the strength and direction of the drive. The sign of speed shows direction.",
                    "torque",
                    "m counts working sections, up to four. A changes rotation r per tick. The panel shows v in RPM.",
                    "Reverse b. Reduce m and compare the drive before drag is applied."),
            new Spread("Drag", "A faster core experiences stronger drag. Casing pressure matters too.", "drag",
                    "At |v| of 3,000 RPM and above, drag L includes "
                            + "casing pressure Pc. Below that speed the rule changes.",
                    "Keep speed at 100,000 RPM. Increase Pc and observe the loss per tick."),
            new Spread("Speed over time", "Each tick adds drive to the rotation. Drag acts against motion.", "spin",
                    "sgn gives the direction of spin. Above 3,000 RPM "
                            + "use this equation. Near zero, drag changes in steps.",
                    "Take a snapshot and reverse the offset. Find the change of direction. Pc stays constant."),
            new Spread("Steady speed", "When drive balances drag, speed stops changing.", "balance",
                    "Valid for |v*| of at least 3,000 RPM. Speed has the same sign as the offset.",
                    "Compare speed after 600 s at fixed Pc with the "
                            + "limit v*. A dash means the formula is out of range.")};

    final boolean spin;
    PhysicsExperiment data;
    int page, source, drive, workers, suppression;
    double pressure, theta, time, speed;
    private double[] samples;
    private double selected = Double.NaN, reading;
    private PhysicsExperiment.Burn selectedBurn;
    private void invalidate() {
        selected = Double.NaN;
        samples = null;
    }
    private static final double NOMINAL = StfrCoreSimulation.CORE_TEMP_NOMINAL;

    PhysicsLesson(boolean spin, int page) {
        this.spin = spin;
        this.page = page;
        load(PhysicsExperiment.example(false), 0);
    }

    Spread spread(boolean ru) {
        return spread(ru, page);
    }

    Spread spread(boolean ru, int index) {
        return (ru ? RU : EN)[index + (spin ? 4 : 0)];
    }

    void load(PhysicsExperiment snapshot, int source) {
        data = snapshot;
        this.source = source;
        drive = data.offset;
        pressure = data.pressure;
        workers = data.stabilizers;
        suppression = data.suppression;
        theta = data.temperature / NOMINAL;
        time = 120;
        speed = source == 2 ? Math.abs(data.rotation) / 1000 : 100000;
        invalidate();
    }

    void changePage(int index) {
        page = Math.floorMod(index, 4);
        invalidate();
    }

    double min() {
        return spin && (page == 0 || page == 3) ? -100 : 0;
    }

    double max() {
        if (!spin)
            return page == 1 ? 100 : Math.max(2.1, data.temperature / NOMINAL);
        return switch (page) {
            case 1 -> Math.max(100000, data.pressure);
            case 2 -> 600;
            default -> 100;
        };
    }

    double x() {
        if (!spin)
            return page == 1 ? suppression : theta;
        return switch (page) {
            case 1 -> pressure;
            case 2 -> time;
            default -> drive;
        };
    }

    void select(double value) {
        double n = Math.max(min(), Math.min(max(), value));
        if (!spin) {
            if (page == 1)
                suppression = (int) Math.round(n);
            else
                theta = n;
        } else if (page == 1)
            pressure = n;
        else if (page == 2)
            time = n;
        else
            drive = (int) Math.round(n);
    }

    void setControl(double fraction) {
        double f = Math.max(0, Math.min(1, fraction));
        if (!spin) {
            if (page == 1)
                theta = f * Math.max(2.1, data.temperature / NOMINAL);
            else
                suppression = (int) Math.round(100 * f);
        } else
            switch (page) {
                case 0 -> workers = (int) Math.round(f * 4);
                case 1 -> speed = f * Math.max(200000, Math.abs(data.rotation) / 1000);
                case 2 -> drive = (int) Math.round(200 * f) - 100;
                case 3 -> pressure = f * Math.max(100000, data.pressure);
            }
        invalidate();
    }

    double control() {
        if (!spin)
            return page == 1 ? theta / Math.max(2.1, data.temperature / NOMINAL) : suppression / 100D;
        return switch (page) {
            case 0 -> workers / 4D;
            case 1 -> speed / Math.max(200000, Math.abs(data.rotation) / 1000);
            case 2 -> (drive + 100) / 200D;
            default -> pressure / Math.max(100000, data.pressure);
        };
    }

    double current() {
        if (selected != x()) {
            selected = x();
            if (spin)
                reading = value(selected);
            else {
                selectedBurn = data.burn(theta * NOMINAL, suppression);
                reading = ordinate(selectedBurn);
            }
        }
        return reading;
    }

    PhysicsExperiment.Burn burn() {
        current();
        return selectedBurn;
    }

    double equilibrium() {
        double limit = 4 * (Math.abs(drive) * 120D * workers - 50) - 1 - pressure;
        return limit >= 3000 ? Math.copySign(limit, drive) : Double.NaN;
    }

    double value(double n) {
        if (spin)
            return switch (page) {
                case 0 -> 120D * workers * Math.round(n);
                case 1 -> Math.abs(PhysicsExperiment.change(speed * 1000, n, 0, workers));
                case 2 -> data.project((int) Math.round(n * 20), drive, workers, pressure);
                default -> data.project(12000, (int) Math.round(n), workers, pressure);
            };
        var burn = page == 1 ? data.burn(theta * NOMINAL, (int) Math.round(n)) : data.burn(n * NOMINAL, suppression);
        return ordinate(burn);
    }

    private double ordinate(PhysicsExperiment.Burn burn) {
        return switch (page) {
            case 2 -> burn.deuterium() + burn.tritium();
            case 3 -> burn.energy();
            default -> burn.rate();
        };
    }

    double[] samples() {
        if (samples == null) {
            samples = new double[181];
            for (int i = 0; i < samples.length; i++)
                samples[i] = value(min() + (max() - min()) * i / 180);
        }
        return samples;
    }
}
