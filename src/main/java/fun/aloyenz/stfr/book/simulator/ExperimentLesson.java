package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.BalanceLesson.*;

import java.util.*;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.experiment.FeedbackTrial;
import fun.aloyenz.stfr.reactor.experiment.MixtureProbe;
import fun.aloyenz.stfr.reactor.simulation.BalanceExperiment;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

final class ExperimentLesson {

    static final Page[] RU = {new Page("Закон действующих масс",
            "Для D–T скорость зависит от количества обоих веществ. Удвоим сразу оба при той же температуре.", "masslaw",
            "N* — опорное количество. Степени p задаёт рецепт. В k собраны общие множители. У D–D свой закон.",
            "Сравните выход D–T за тик с золотой прямой. По оси X — заполнение смеси 1:1. Найдите половину загрузки."),
            new Page("Стехиометрия и пропорции",
                    "Для одной реакции D–T нужны по одной части D и T. Избыток одного вещества не заменит другое.",
                    "ratio",
                    "ν — расход на реакцию. Золотая линия — предел по запасу,"
                            + " бирюзовая — выход за тик. За 100% взяты 1:1 и θ = 0,6.",
                    "Найдите максимум, меняя долю D. Сдвиньте температуру. Меняется ли предел по запасу?"),
            new Page("Конкурирующие реакции",
                    "Дейтерий нужен сразу нескольким реакциям. Каждая получает лишь часть общего запаса.", "shared",
                    "ξ — число реакций. Движок сначала обслуживает высокий "
                            + "приоритет. При равном делит дефицит между заявками.",
                    "Половина смеси — D. Заменяйте T на He³ во второй "
                            + "половине. Сравните D–T и D–He³ при разных температурах."),
            new Page("Продукты реакции",
                    "Гелий-4 остаётся после горения. Если при том же объёме "
                            + "смеси его доля растёт, топлива становится меньше.",
                    "ash",
                    "x — доля He⁴. Остаток делят D и T поровну. Бирюзовая "
                            + "линия — мощность смеси, золотая — чистого топлива.",
                    "Замените четверть смеси гелием. Какая доля мощности "
                            + "осталась? Это пробы состава без подачи и отвода."),
            new Page("Конструктор смесей",
                    "Сравните две смеси равного размера. Выберите A или "
                            + "B. Нажимайте на символы и задавайте вес каждой части.",
                    "blend",
                    "Доли нормируются автоматически. X — температура в долях опорной. A — бирюзовая, B — золотая.",
                    "Сравните мощность реакций, расход всех реагентов и тепло "
                            + "ядра с корпусом до отбора. Нулевые веса дают пустую пробу."),
            new Page("Обратная связь",
                    "Корпус нагрелся. Если усилить циркуляцию, отвод тепла вырастет. Что будет при обратной команде?",
                    "feedback",
                    "e — ошибка температуры корпуса в °C. K задаёт изменение "
                            + "потока в процентных пунктах на градус. Поток ограничен.",
                    "X — ошибка, Y — её изменение за тик. Смените знак K. "
                            + "Где система возвращается к нулю? Золотая линия — ноль."),
            new Page("Рабочие точки",
                    "В рабочей точке приток равен отводу. Проверим, вернётся "
                            + "ли корпус к этой температуре после скачка на 15 °C.",
                    "fixedpoint",
                    "T* — исходная температура. Приток фиксируем по отводу в этой точке. Сравним +K и −K без задержки.",
                    "Проследите ошибку за 9 с. Рост означает уход от точки."
                            + " Насыщение насоса может остановить рост вдали от неё."),
            new Page("Запаздывание",
                    "Датчик передаёт старое значение ошибки. Когда "
                            + "температура уже упала, насос ещё может работать на полную.",
                    "lag",
                    "d — задержка в тиках. До первого замера поток исходный."
                            + " Учебный регулятор меняет поток сразу в пределах 0–100%.",
                    "Сравните отклик с задержкой и без неё после скачка на 15 "
                            + "°C. Увеличивайте задержку до первого перехода через ноль."),
            new Page("Колебания и настройка",
                    "Слишком сильная коррекция по старому замеру может раскачать температуру вокруг цели.", "swing",
                    "A — наибольшая ошибка по модулю за последние 30 с опыта."
                            + " Золотая линия — цель. Начальное отклонение +15 °C.",
                    "Подберите K и задержку для малого A. Проверьте затухание."
                            + " Опыт описывает только корпус при постоянном притоке.")};
    static final Page[] EN = {
            new Page("Mass action", "D–T depends on both amounts. Increase both together at constant temperature.",
                    "masslaw",
                    "N* is a reference amount. Orders p come from the recipe."
                            + " k includes common factors. D–D uses a separate law.",
                    "Compare D–T extent per tick with the linear gold reference at half loading. D:T is 1:1."),
            new Page("Stoichiometry", "Each D–T event needs one part of each fuel. Excess D cannot replace T.", "ratio",
                    "ν is the cost per event. Gold shows the stock limit."
                            + " Teal is tick yield relative to 1:1 at θ = 0.6.",
                    "Find the best D fraction. Does the stock limit change with temperature?"),
            new Page("Competing reactions", "Several reactions draw from the same deuterium inventory.", "shared",
                    "ξ counts events. Higher priorities go first. Requests at equal priority share shortages.",
                    "Half is D. Replace T with He-3 in the other half."
                            + " Compare both channels at different temperatures."),
            new Page("Reaction products", "As helium-4 builds up, less room remains for fuel at fixed total amount.",
                    "ash", "x is the He-4 share. D and T split the rest equally. Gold is the clean reference.",
                    "Replace a quarter with helium. How much power remains? Each trial excludes feed and exhaust."),
            new Page("Mixture builder",
                    "Compare equal totals. Select A or B. Click symbols to cycle substances and drag their weights.",
                    "blend", "Weights are normalized. X is temperature relative to nominal. Teal is A, gold is B.",
                    "Compare gross power, total reactant use and core plus casing "
                            + "heat before extraction. Zero weights give an empty trial."),
            new Page("Feedback", "Higher circulation can counter a temperature rise. What if the command is reversed?",
                    "feedback",
                    "e is casing temperature error in °C. K changes flow "
                            + "in percentage points per degree. Flow is bounded.",
                    "X is error, Y its change per tick. Reverse K. Which errors shrink? Gold marks zero."),
            new Page("Operating points", "Input matches removal at equilibrium. Apply a 15 °C disturbance.",
                    "fixedpoint",
                    "T* is initial casing temperature. Hold input at initial removal. Compare +K and −K without delay.",
                    "Track error over 9 s. Growing error means departure. "
                            + "Pump saturation can stop growth away from the target."),
            new Page("Control delay", "Old readings can keep the pump running at full flow after temperature falls.",
                    "lag",
                    "d is delay in ticks. Initial flow holds until the first reading."
                            + " This teaching controller sets flow immediately within 0–100%.",
                    "Compare delayed and instant responses to a 15 °C step. Increase delay until error crosses zero."),
            new Page("Oscillations", "Overcorrecting old measurements can sustain oscillation around the target.",
                    "swing",
                    "A is peak absolute error in the final 30 s. Gold marks the target. Initial error is +15 °C.",
                    "Tune K and delay for low A. Check for decay. This "
                            + "trial isolates the casing at constant heat input.")};
    final BalanceExperiment data;
    final MixtureProbe mix;
    final FeedbackTrial trial;
    final String[][] ids = {{"deuterium", "tritium", "helium3"}, {"deuterium", "helium3", "tritium"}};
    final int[][] weights = {{50, 50, 0}, {50, 50, 0}};
    final List<String> fuels = new ArrayList<>();
    int page, marker, metric, edit, delay;
    double theta, gain, peak;
    boolean original;
    Point[] points;
    ExperimentLesson(BalanceExperiment data, int index) {
        this.data = data;
        trial = new FeedbackTrial(data);
        mix = data.mixture.mixtures();
        for (var r : CompositeRegistry.current().reactions)
            if (r.enabled)
                for (String id : r.reactants.keySet())
                    if (!fuels.contains(id))
                        fuels.add(id);
        original = data.tick >= 0;
        turn(index);
    }

    void turn(int n) {
        page = n;
        marker = n >= 6 ? 120 : 90;
        theta = data.tick < 0 ? .6 : Math.min(2.1, data.mixture.temperature / StfrCoreSimulation.CORE_TEMP_NOMINAL);
        gain = n < 7 ? 2 : 6;
        delay = n == 7 ? 80 : n == 8 ? 220 : 0;
        points = null;
    }

    Map<String, Double> blend(int side) {
        if (side == 1 && original)
            return mix.original;
        Map<String, Double> parts = new LinkedHashMap<>();
        for (int i = 0; i < 3; i++)
            parts.merge(ids[side][i], (double) weights[side][i], Double::sum);
        return parts;
    }

    double measure(MixtureProbe.Sample s) {
        return metric == 0 ? s.power() : metric == 1 ? s.consumption() : s.heat();
    }

    double axis(int i) {
        return switch (page) {
            case 4 -> i * 2.1 / 180;
            case 5 -> (i - 90) / 3D;
            case 6 -> i * .05;
            case 7, 8 -> i * .5;
            default -> i * 100D / 180;
        };
    }

    void calculate() {
        if (points != null)
            return;
        points = new Point[181];
        if (page >= 6) {
            var a = trial.run(gain, delay);
            var b = page == 8 ? new double[a.length] : trial.run(page == 6 ? -gain : gain, 0);
            peak = 0;
            for (int i = 1200; i < a.length; i++)
                peak = Math.max(peak, Math.abs(a[i]));
            int stride = page == 6 ? 1 : 10;
            for (int i = 0; i <= 180; i++)
                points[i] = new Point(a[i * stride], b[i * stride], 0, 0);
            return;
        }
        var dt = Map.of("deuterium", 1D, "tritium", 1D);
        var ref = mix.sample(dt, theta);
        double baseline = page == 1 ? mix.sample(dt, .6).dt() : 0;
        var a = blend(0);
        var b = blend(1);
        for (int i = 0; i <= 180; i++) {
            double x = i / 180D;
            points[i] = switch (page) {
                case 0 -> new Point(mix.sample(dt, theta, x).dt(), ref.dt() * x, 0, 0);
                case 1 -> new Point(baseline > 0
                        ? mix.sample(Map.of("deuterium", x, "tritium", 1 - x), theta).dt() * 100 / baseline
                        : 0, 200 * Math.min(x, 1 - x), 0, 0);
                case 2 -> {
                    var s = mix.sample(Map.of("deuterium", 1D, "tritium", 1 - x, "helium3", x), theta);
                    yield new Point(s.dt(), s.he3(), 0, 0);
                }
                case 3 ->
                    new Point(mix.sample(Map.of("deuterium", 1 - x, "tritium", 1 - x, "helium4", 2 * x), theta).power(),
                            ref.power(), 0, 0);
                case 4 -> new Point(measure(mix.sample(a, axis(i))), measure(mix.sample(b, axis(i))), 0, 0);
                default -> new Point(trial.drift(axis(i), gain), 0, 0, 0);
            };
        }
    }
}
