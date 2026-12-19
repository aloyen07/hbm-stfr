package fun.aloyenz.stfr.book.simulator;

import fun.aloyenz.stfr.reactor.simulation.BalanceExperiment;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** Thermal and electrical plots share axis, sampling and snapshot controls. */
final class BalanceLesson {

    record Page(String name, String intro, String equation, String note, String task) {

    }
    private static final Page[] RU = {new Page("Из ядра в корпус",
            "Тепло переходит в корпус, пока ядро горячее. Вращение и давление в корпусе ускоряют передачу.", "conduct",
            "При фиксированных температурах K постоянна. v — обороты "
                    + "ядра, Pc — давление корпуса. Запас тепла ограничен.",
            "Увеличьте Pc ползунком. Сравните поток H при одинаковых оборотах. Здесь H измеряется по шкале HTR."),
            new Page("Тепловая инерция",
                    "Корпус накапливает избыток тепла. Даже небольшой "
                            + "перевес притока со временем заметно меняет температуру.",
                    "inertia",
                    "I и O — приток и отвод по шкале TIN и TOUT. За "
                            + "секунду проходит 20 тиков. Оба потока здесь постоянны.",
                    "Уравняйте потоки. Пологая линия означает медленный "
                            + "нагрев или остывание. Горизонтальная — баланс."),
            new Page("Вода и пар",
                    "После закипания вода уносит тепло. Рецепт превращает порцию воды a в порцию пара b.", "boil",
                    "N — число полных порций за тик. Его ограничивают "
                            + "нагрев, секции, подача воды и свободное место для пара.",
                    "Уменьшите отвод пара. Даже с полной подачей воды "
                            + "кипение замедлится. Расчёт за один тик без остатка."),
            new Page("Вторичный контур",
                    "После воды тепло снимает второй контур. Каждый mB теплоносителя уносит свою порцию тепла q.",
                    "secondary",
                    "V — объём за тик. Расход зависит от температуры, "
                            + "циркуляции и проходимости. Деление на 10 даёт шкалу COOL.",
                    "Смените жидкость при той же температуре. Сравните "
                            + "отвод и расход. Для новой жидкости контур открыт."),
            new Page("Тепловое равновесие",
                    "Бирюзовая линия показывает отвод обоими контурами. Золотая — заданный приток тепла.",
                    "equilibrium",
                    "Где приток выше, корпус греется. После пересечения "
                            + "отвод может превысить приток, и корпус остынет.",
                    "T* — первый порог, где отвода хватает. Измените "
                            + "приток и найдите границу. Учитываются полные порции."),
            new Page("Предел охлаждения",
                    "При 1 000 °C оценим, какой постоянный приток способны принять контуры при заданной подаче.",
                    "ceiling",
                    "Оба контура зависят от числа рабочих секций. Результат дан в единицах теплового баланса за тик.",
                    "Уберите две секции. Сравните предел с притоком I."
                            + " Отрицательный запас означает дефицит охлаждения."),
            new Page("Распределение энергии",
                    "Реакция выделяет энергию Q. Часть попадает в ядро и корпус, часть уносят нейтроны и излучение.",
                    "routing",
                    "Для прямого сбора доступны доли ядра и корпуса до "
                            + "электрического отбора. График показывает один тик смеси.",
                    "Сравните сумму A с полной энергией Q при разных температурах. T* — опорная температура D–D."),
            new Page("Прямая генерация",
                    "Электроды снимают часть доступной энергии. Увеличение покрытия c повышает возможную выработку.",
                    "direct",
                    "η — эффективность, k — перевод в HE. Выработка ограничена "
                            + "мощностью и местом в буфере. Дробная часть отбрасывается.",
                    "Уменьшите покрытие вдвое при той же реакции. Внешние паровые турбины в этот расчёт не входят."),
            new Page("Собственные нужды",
                    "Насос расходует энергию даже при слабом нагреве "
                            + "корпуса. Его расход растёт как квадрат циркуляции f.",
                    "pump",
                    "К насосу добавляется обогрев, если он включён и "
                            + "нужен. Показана потребность при достаточном питании.",
                    "Снизьте f до 50%. Насос потребует четверть мощности."
                            + " Отдельно при пуске требуется 1 млн HE за тик."),
            new Page("Полезная мощность",
                    "Из прямой генерации вычтем затраты контура. Ниже нуля установке нужно внешнее питание.", "net",
                    "G — генерация, W — насос и обогрев. КПД считаем от энергии "
                            + "реакций Q в пересчёте на HE. При Q = 0 он не определён.",
                    "Найдите покрытие, при котором выход меняет знак."
                            + " Попробуйте снизить расход насоса и сравните КПД.")};
    private static final Page[] EN = {new Page("Core to casing",
            "Heat flows while the core is hotter. Rotation and casing pressure speed up transfer.", "conduct",
            "K is fixed at constant temperatures. v is core RPM, Pc is casing pressure. Available heat caps transfer.",
            "Raise Pc with the slider. Compare H at the same RPM. Heat is shown on the HTR scale."),
            new Page("Thermal inertia",
                    "Excess heat accumulates. Even a small imbalance changes the casing temperature over time.",
                    "inertia",
                    "I and O are constant input and output on the TIN and TOUT scale. One second is 20 ticks.",
                    "Match the flows. A shallow slope means slow heating or cooling. A horizontal line means balance."),
            new Page("Water and steam",
                    "Boiling removes heat. The recipe converts a units of water to b units of steam.", "boil",
                    "N counts complete batches per tick. Heat, sections, water and steam space all limit it.",
                    "Restrict steam removal. Boiling slows even with plenty of water. One tick with no carry."),
            new Page("Secondary loop",
                    "The second loop removes heat after water. Each mB of coolant carries a heat quantity q.",
                    "secondary",
                    "V is volume per tick. Flow depends on temperature,"
                            + " circulation and openness. Divide by 10 for COOL.",
                    "Switch fluids at the same temperature. Compare removal and flow. A new loop starts open."),
            new Page("Equilibrium", "Teal shows removal by both loops. Gold shows the chosen heat input.",
                    "equilibrium",
                    "When input is higher the casing heats up. Past the "
                            + "crossing removal may exceed input and cool it down.",
                    "T* is the first temperature with enough cooling. "
                            + "Change input to find the threshold. Whole batches count."),
            new Page("Cooling limit",
                    "At 1,000 °C, estimate the constant heat input that the supplied loops can sustain.", "ceiling",
                    "Both loops depend on working sections. The result is in heat balance units per tick.",
                    "Remove two sections. Compare capacity with input "
                            + "I. A negative margin means insufficient cooling."),
            new Page("Energy routing",
                    "Reactions release Q. Some heats the core and casing. Neutrons and radiation carry energy away.",
                    "routing",
                    "Direct collection uses core and casing heat before "
                            + "extraction. The plot covers one tick of the mixture.",
                    "Compare A with gross Q at different temperatures. T* is the D–D reference temperature."),
            new Page("Direct generation",
                    "Electrodes collect part of the available energy. Greater coverage c increases potential output.",
                    "direct",
                    "η is efficiency, k converts to HE. Output is capped "
                            + "by power and buffer space. Fractions are discarded.",
                    "Halve coverage at fixed reaction output. External steam turbines are excluded."),
            new Page("Internal demand",
                    "The pump draws power even with a cool casing. Its cost grows with the square of circulation f.",
                    "pump", "Heating adds to demand if enabled and needed. This probe assumes sufficient power.",
                    "At 50% flow the pump needs a quarter of full power."
                            + " Startup separately needs 1 million HE per tick."),
            new Page("Net output",
                    "Subtract loop demand from direct generation. Below zero the reactor needs external power.", "net",
                    "G is generation. W covers pumping and heating. Efficiency "
                            + "uses reaction energy Q in HE. Undefined if Q is zero.",
                    "Find where output changes sign. Reduce pump flow and compare net efficiency.")};

    record Point(double first, double second, double a, double b) {

    }
    final boolean energy;
    BalanceExperiment data;
    String fluid;
    int page;
    double x, setting;
    private Point[] plot;
    private Point cached;
    private double selected = Double.NaN;
    double crossing;

    BalanceLesson(boolean energy, int index, BalanceExperiment source) {
        this.energy = energy;
        load(source, index);
    }

    int count() {
        return energy ? 4 : 6;
    }

    int index() {
        return page - (energy ? 6 : 0);
    }

    Page text(boolean ru) {
        return text(ru, index());
    }

    Page text(boolean ru, int index) {
        return (ru ? RU : EN)[index + (energy ? 6 : 0)];
    }

    void load(BalanceExperiment source, int index) {
        data = source;
        fluid = data.coolant;
        turn(index);
    }

    void turn(int index) {
        page = (energy ? 6 : 0) + Math.floorMod(index, count());
        x = switch (page) {
            case 0 -> data.rpm;
            case 1 -> 10;
            case 2, 4 -> Math.min(max(), data.temperature);
            case 3, 8 -> data.flow * 100;
            case 5 -> data.working;
            case 6 -> data.mixture.temperature / StfrCoreSimulation.CORE_TEMP_NOMINAL;
            default -> data.coverage * 100;
        };
        x = Math.max(0, x);
        setting = switch (page) {
            case 0 -> data.pressure;
            case 1, 4 -> data.input;
            case 2 -> Math.min(data.steam, data.fullSteam());
            case 3, 8 -> Math.max(0, data.temperature);
            default -> data.flow * 100;
        };
        invalidate();
    }

    void cycle(int delta) {
        int i = data.fluids.indexOf(fluid);
        fluid = data.fluids.get(Math.floorMod(i + delta, data.fluids.size()));
        invalidate();
    }

    boolean hasFluid() {
        return page == 1 || page == 3 || page == 4 || page == 5 || page == 8 || page == 9;
    }

    boolean hasSlider() {
        return page != 6 && page != 7;
    }

    double max() {
        return switch (page) {
            case 0 -> Math.max(data.rpm, 180000);
            case 1 -> 30;
            case 2, 4 -> 1000;
            case 5 -> 6;
            case 6 -> Math.max(2.1, data.mixture.temperature / StfrCoreSimulation.CORE_TEMP_NOMINAL);
            default -> 100;
        };
    }

    double limit() {
        return switch (page) {
            case 0 -> Math.max(70000, data.pressure);
            case 1, 4 -> Math.max(90000, data.input * 1.5);
            case 2 -> Math.max(1, data.fullSteam());
            case 3, 8 -> Math.max(1000, data.temperature);
            default -> 100;
        };
    }

    void select(double fraction) {
        x = max() * Math.max(0, Math.min(1, fraction));
        if (page == 5)
            x = Math.round(x);
    }

    void adjust(double fraction) {
        setting = Math.round(limit() * Math.max(0, Math.min(1, fraction)));
        invalidate();
    }

    void invalidate() {
        plot = null;
        selected = Double.NaN;
    }

    Point current() {
        if (x != selected) {
            selected = x;
            cached = sample(x);
        }
        return cached;
    }

    Point[] samples() {
        if (plot == null) {
            plot = new Point[181];
            for (int i = 0; i <= 180; i++)
                plot[i] = sample(max() * i / 180);
            if (page == 4)
                crossing = data.crossing(setting, fluid, data.flow);
        }
        return plot;
    }

    Point sample(double v) {
        switch (page) {
            case 0 : {
                double heat = data.transfer(v, setting);
                return new Point(heat, Double.NaN, heat / 10000, 0);
            }
            case 1 : {
                double out = data.removal(data.temperature, fluid, data.flow, data.working, data.steam).total();
                double slope = (setting - out) / 10000;
                return new Point(data.temperature + v * 20 * slope, data.temperature, out, slope);
            }
            case 2 : {
                var r = data.removal(v, "OFF", 0, data.working, (int) setting);
                return new Point(r.water(), Double.NaN, r.steam(), r.primaryHeat());
            }
            case 3 : {
                var r = data.removal(setting, fluid, v / 100, data.working, data.steam);
                return new Point(r.secondaryHeat(), Double.NaN, r.secondary(), r.primaryHeat());
            }
            case 4 : {
                var r = data.removal(v, fluid, data.flow, data.working, data.steam);
                return new Point(r.total(), setting, setting - r.total(), 0);
            }
            case 5 : {
                var r = data.removal(1000, fluid, setting / 100, (int) Math.round(v), data.steam);
                return new Point(r.total(), data.input, r.primaryHeat(), r.secondaryHeat());
            }
            case 6 : {
                var q = data.mixture.energy(v * StfrCoreSimulation.CORE_TEMP_NOMINAL);
                return new Point(q.gross(), q.core() + q.casing(), q.core(), q.casing());
            }
            case 7 : {
                long gen = data.generation(v / 100);
                return new Point(gen, Double.NaN, data.generation(1), data.efficiency * 100);
            }
            case 8 : {
                long cost = data.auxiliary(fluid, v / 100, setting);
                long heat = data.auxiliary(fluid, 0, setting);
                return new Point(cost, heat, cost - heat, heat);
            }
            default : {
                long output = data.generation(v / 100), cost = data.auxiliary(fluid, setting / 100, data.temperature);
                return new Point(output - cost, 0, output, data.netEfficiency(output - cost));
            }
        }
    }
}
