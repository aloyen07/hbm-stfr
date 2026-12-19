package fun.aloyenz.stfr.reactor.simulation;

import static fun.aloyenz.stfr.reactor.control.ControlMath.approachDelta;

import java.util.Arrays;
import java.util.Objects;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.control.ControlLayout;
import fun.aloyenz.stfr.reactor.control.StfrElectrodeGeneration;
import fun.aloyenz.stfr.reactor.cooling.StfrThermalResources;

/** Feedback for composite cores. Settings use the same order and units as ReactorEnvironment. */
public final class StfrPilotController {

    private final int level;
    private Feedback feedback = new Feedback();
    private Plan plan = new Plan();
    private Search search;
    private long nextSearch;

    public StfrPilotController(int level) {
        this.level = level;
    }

    private String[] known;
    private int pending, transition;
    private long transitionUntil, nextReview;
    private final long[] review = new long[6];
    private final long[] pulseEnd = new long[6];
    private boolean lowSupply;
    private boolean firstSample = true;
    private int[] amounts;
    private StfrFuelFeed[] buffers;

    public void initialize(String[] fuels) {
        known = fuels.clone();
        if (level < 2)
            return;
        for (int i = 0; i < 6; i++) {
            var material = CompositeRegistry.current().substances.get(fuels[i] == null ? "" : fuels[i]);
            if (material != null && "antimatter".equals(material.kind))
                close(i);
        }
    }

    public void suspend() {
        search = null;
        for (int i = 0; i < 6; i++)
            if (pulseEnd[i] > 0)
                close(i);
    }

    public void resume() {
        feedback = new Feedback();
        search = null;
        nextSearch = 0;
    }

    private void close(int i) {
        plan.cap[i] = 0;
        plan.trim[i] = 0;
        pulseEnd[i] = 0;
        pending |= 1 << i;
        transition = 0;
        search = null;
        nextSearch = 0;
    }

    // Also called at the physical injection point, independent of tile tick order.
    public int allow(int i, String fuel, int requested) {
        if (level < 2)
            return requested;
        if (!Objects.equals(known[i], fuel)) {
            known[i] = fuel;
            close(i);
        }
        return fuel == null ? 0 : Math.min(requested, plan.cap[i]);
    }

    public void inventory(int[] amounts, StfrFuelFeed[] buffers) {
        this.amounts = amounts;
        this.buffers = buffers;
    }

    public boolean limited(int side) {
        return level >= 2 && plan.cap[side] < 100;
    }

    public void tick(long time, StfrCoreSimulation core, String[] fuels, int[] u, int working, double target,
            StfrCoolingPhysics cooling, StfrThermalResources resources, double fieldCoverage) {
        if (known == null)
            initialize(fuels);
        boolean reserve = false;
        if (level >= 2 && firstSample && time % 10 == 0) {
            firstSample = false;
            for (int i = 0; i < 6; i++)
                if (u[i] == 0 && fuels[i] != null && !fuels[i].isEmpty())
                    close(i);
        }
        if (level >= 2)
            for (int i = 0; i < 6; i++) {
                if (amounts != null && amounts[i] == 0 && fuels[i] != null && !fuels[i].isEmpty()) {
                    fuels = fuels.clone();
                    fuels[i] = null;
                }
                u[i] = allow(i, fuels[i], u[i]);
                if (pulseEnd[i] > 0 && time >= pulseEnd[i]) {
                    pulseEnd[i] = 0;
                    plan.cap[i] = u[i] = 0;
                    search = null;
                }
                if (fuels[i] == null || fuels[i].isEmpty()) {
                    pending &= ~(1 << i);
                    continue;
                }
                if (level == 3 && amounts != null && u[i] > 0 && amounts[i] <= StfrFuelFeed.demand(u[i]) * 300)
                    reserve = true;
            }
        if (reserve && !lowSupply) {
            // An in-flight forecast may still assume unlimited supply.
            search = null;
            nextSearch = 0;
            Arrays.fill(review, 0);
        }
        lowSupply = reserve;
        if (search != null && (working != search.working || fieldCoverage != search.fieldCoverage)) {
            search = null;
            nextSearch = time;
        }
        if (level >= 2 && search == null && time % 10 == 0) {
            if (Integer.bitCount(pending) > 1) {
                transition = pending;
                transitionUntil = time + 600;
                nextReview = time;
                pending = 0;
            }
            // Retain joint control during the transient. Individual trims can otherwise
            // close every carrier feed while the old mixture is still burning.
            if (time >= transitionUntil)
                transition = 0;
            int group = transition;
            if (group == 0 && pending == 0 && core.coreTemperature > target * 1.4) {
                int loaded = 0;
                boolean flowing = false;
                for (int i = 0; i < 6; i++)
                    if (fuels[i] != null && !fuels[i].isEmpty()) {
                        loaded |= 1 << i;
                        flowing |= u[i] > 0;
                    }
                if (!flowing && Integer.bitCount(loaded) > 1)
                    group = loaded;
            }
            int slot = Integer.numberOfTrailingZeros(group == 0 ? pending : group);
            if (slot >= 6)
                for (int i = 0; i < 6; i++) {
                    if (plan.cap[i] < 100 && (amounts == null || amounts[i] > 0) && fuels[i] != null
                            && !fuels[i].isEmpty() && pulseEnd[i] == 0 && review[i] <= time
                            && (slot >= 6 || review[i] < review[slot])) {
                        slot = i;
                    }
                }
            if (group != 0 ? time >= nextReview : slot < 6 || time >= nextSearch) {
                search = new Search(core, fuels, u, working, target, plan, feedback, level, cooling, resources,
                        fieldCoverage, slot < 6 ? slot : -1, group, amounts, buffers, reserve);
                nextSearch = time + (level == 2 ? 60 : 180);
            }
        }
        if (time % 10 == 0)
            feedback.drive(core, fuels, u, working, target, plan, level, cooling);
        if (search != null && search.advance()) {
            Plan previous = plan;
            plan = search.best();
            for (int i = 0; i < 6; i++)
                if (previous.cap[i] > 0 && plan.cap[i] == 0)
                    review[i] = time + 120;
            int slot = search.slot;
            if (search.batch != 0) {
                nextReview = time + 60;
                for (int i = 0; i < 6; i++)
                    if ((search.batch & (1 << i)) != 0)
                        review[i] = time + (plan.cap[i] == 0 ? 60 : 10);
            } else if (slot >= 0) {
                pending &= ~(1 << slot);
                boolean increasing = plan.cap[slot] > previous.cap[slot];
                review[slot] = time + (increasing ? 10 : reserve ? 60 : 180);
                if (plan.pulse >= 0) {
                    pulseEnd[slot] = time + 6;
                    review[slot] = time + 60;
                    plan.pulse = -1;
                }
            }
            for (int i = 0; i < 6; i++)
                u[i] = Math.min(u[i], plan.cap[i]);
            search = null;
        }
    }

    private static int limit(double v, int min, int max) {
        return (int) Math.round(Math.max(min, Math.min(max, v)));
    }

    private static final class Plan {

        int feed = 52, pressure = 34, rpm = 98;
        final int[] trim = new int[6], cap = {100, 100, 100, 100, 100, 100};
        int pulse = -1;
        Plan() {
        }

        Plan(Plan p) {
            feed = p.feed;
            pressure = p.pressure;
            rpm = p.rpm;
            System.arraycopy(p.cap, 0, cap, 0, 6);
            System.arraycopy(p.trim, 0, trim, 0, 6);
        }

        void vary(int axis, int sign) {
            if (axis == 0)
                pressure = limit(pressure + sign * 2, 23, 43);
            else if (axis == 1)
                feed = limit(feed + sign * 6, 22, 94);
            else if (axis == 2)
                rpm = limit(rpm + sign * 5, 88, 133);
            else
                trim[axis - 3] = limit(trim[axis - 3] + sign * 6, -36, 36);
        }
    }

    /** Ten-tick sample period. Integrators are clamped to physical actuator limits. */
    private static final class Feedback {

        int iteration;
        double bias = Double.NaN, lastT, lastP, lastSpeed, pressureI, spinI;
        Feedback() {
        }

        Feedback(Feedback f) {
            bias = f.bias;
            lastT = f.lastT;
            lastP = f.lastP;
            lastSpeed = f.lastSpeed;
            pressureI = f.pressureI;
            spinI = f.spinI;
        }

        void drive(StfrCoreSimulation c, String[] fuels, int[] u, int working, double peak, Plan plan, int level,
                StfrCoolingPhysics loop) {
            double temp = c.coreTemperature / 1e6, p = c.pressure / 1e6, speed = c.rotation / 1e6;
            if (Double.isNaN(bias)) {
                bias = u[ControlLayout.SUPPRESSION];
                lastT = temp;
                lastP = p;
                lastSpeed = speed;
            }
            double target = peak / 1e6;
            double error = temp - target, slope = temp - lastT;
            // Shed accumulated suppression when a changing mixture cools through its peak.
            if (temp < target * .96 && slope < -.15)
                bias = Math.max(0, bias - 5);
            double desired = bias + 2.5 * error + 12 * slope;
            if (desired > 0 && desired < 100 || desired <= 0 && error > 0 || desired >= 100 && error < 0)
                bias = Math.max(0, Math.min(100, bias + .16 * error));
            int suppress = limit(desired, 0, 100);
            if (c.caseTemperature > 900)
                suppress = Math.max(suppress, 90);
            u[ControlLayout.SUPPRESSION] += approachDelta(u[ControlLayout.SUPPRESSION], suppress, 12);
            u[ControlLayout.LASERS] += approachDelta(u[ControlLayout.LASERS],
                    temp < target * .62 && u[ControlLayout.SUPPRESSION] == 0 ? 20 : 0, 5);

            double rpmError = plan.rpm - speed;
            spinI = Math.max(-12, Math.min(12, spinI + .006 * rpmError));
            double drag = (Math.abs(speed) * 250 + c.casePressure * .25 + 50)
                    / (120 * Math.max(1, Math.min(4, working)));
            int offset = limit(drag + spinI + 1.4 * rpmError - 2 * (speed - lastSpeed), -100, 100);
            u[ControlLayout.OFFSET] += approachDelta(u[ControlLayout.OFFSET], offset, 10);

            double pressureError = p - plan.pressure * .1;
            pressureI = Math.max(-15, Math.min(15, pressureI + .32 * pressureError));
            double input = 0;
            for (int i = 0; i < 6; i++) {
                if (fuels[i] == null || fuels[i].isEmpty())
                    continue;
                var substance = CompositeRegistry.current().substances.get(fuels[i]);
                if (substance == null)
                    continue;
                int set = limit(plan.feed + plan.trim[i] - pressureError * 6, 1, 100);
                // Long-term casing pressure can rise beyond the prediction horizon.
                if (c.casePressure > 58000)
                    set = Math.min(set, limit(100 - (c.casePressure - 58000) / 180, 1, 100));
                if (p > 4.65 || c.caseTemperature > 940)
                    set = 0;
                u[i] = Math.min(plan.cap[i], u[i] + approachDelta(u[i], set, 6));
                input += StfrFuelFeed.demand(u[i]) * substance.muPerMb * substance.pressureWeight
                        * StfrCoreSimulation.TERF_UNITS_PER_MB;
            }
            double balance = input * 5000 / (plan.pressure * 100000D);
            int perm = limit(balance + pressureI + 12 * pressureError + 32 * (p - lastP), 0, 100);
            if (p < 1.4)
                perm = 0;
            if (p > 4.65)
                perm = 100;
            u[ControlLayout.PERMEABILITY] += approachDelta(u[ControlLayout.PERMEABILITY], perm, 8);
            u[ControlLayout.VENT] += approachDelta(u[ControlLayout.VENT], 100, 8);
            if (level >= 2 && loop.profile != null) {
                u[ControlLayout.FLOW] += approachDelta(u[ControlLayout.FLOW],
                        limit(60 + (c.caseTemperature - 200) * .2, 40, 100), 5);
                u[ControlLayout.HEATER] = loop.passability() < 100
                        || c.caseTemperature <= loop.profile.freezingTemperature + 5 ? 1 : 0;
            }
            lastT = temp;
            lastP = p;
            lastSpeed = speed;
        }
    }

    /** Roll out competing setpoints on isolated copies, spreading work over server ticks. */
    private static final class Search {

        final int working, horizon, level, slot;
        final boolean reserve;
        final int batch;
        final double initialTemperature;
        final String[] fuels;
        final double peak, fieldCoverage;
        final Candidate[] candidates;
        final Candidate[] fresh;
        int elapsed;
        Search(StfrCoreSimulation core, String[] fuels, int[] u, int working, double target, Plan plan,
                Feedback feedback, int level, StfrCoolingPhysics cooling, StfrThermalResources resources,
                double fieldCoverage, int slot, int group, int[] amounts, StfrFuelFeed[] buffers, boolean reserve) {
            this.reserve = reserve;
            this.slot = slot;
            batch = group;
            initialTemperature = core.coreTemperature;
            this.fieldCoverage = fieldCoverage;
            this.fuels = fuels.clone();
            this.working = working;
            this.peak = target;
            this.level = level;
            horizon = level == 2 ? 40 : 300;
            int[] axes = {0, 1, 2, 0, 0, 0, 0, 0, 0};
            int n = 3;
            for (int i = 0; i < 6; i++)
                if (fuels[i] != null && !fuels[i].isEmpty())
                    axes[n++] = i + 3;
            int axis = slot >= 0 ? -1 : axes[feedback.iteration++ % n];
            boolean mixed = false;
            for (int j = 4; j < n; j++)
                if (!fuels[axes[3] - 3].equals(fuels[axes[j] - 3]))
                    mixed = true;
            boolean compareOff = axis >= 3 && plan.cap[axis - 3] > 0 && mixed;
            int reactive = 0;
            if (batch != 0)
                for (int j = 0; j < 6; j++)
                    if ((batch & (1 << j)) != 0) {
                        var material = CompositeRegistry.current().substances.get(fuels[j]);
                        if (material != null && "antimatter".equals(material.kind))
                            reactive |= 1 << j;
                    }
            candidates = new Candidate[batch != 0 ? (reactive == 0 ? 4 : 7) : slot >= 0 || compareOff ? 4 : 3];
            // A one-mB remnant can hide the new fuel for the entire forecast at 1%.
            // Test immediate delivery as well, without discarding the actual reserve.
            int tested = batch != 0 ? batch : slot >= 0 ? 1 << slot : 0;
            boolean residual = false;
            if (buffers != null)
                for (int j = 0; j < 6; j++)
                    if ((tested & (1 << j)) != 0 && buffers[j].containsOther(fuels[j]))
                        residual = true;
            fresh = residual ? new Candidate[candidates.length] : null;
            for (int i = 0; i < candidates.length; i++) {
                Plan alternative = new Plan(plan);
                if (batch != 0) {
                    // Compare complete recipes before enabling any of the changed valves.
                    int feed = switch (i) {
                        case 1, 4 -> 6;
                        case 2, 5 -> 24;
                        case 3, 6 -> 52;
                        default -> 0;
                    };
                    for (int j = 0; j < 6; j++)
                        if ((batch & (1 << j)) != 0)
                            alternative.cap[j] = (reactive & (1 << j)) == 0 ? feed : (i >= 4 ? 1 : 0);
                } else if (slot >= 0) {
                    int cap = plan.cap[slot];
                    if (i == 1)
                        alternative.cap[slot] = cap == 0 ? 1 : 0;
                    if (i == 2)
                        alternative.cap[slot] = cap == 0 ? (reserve ? 24 : 6) : Math.min(100, cap + 24);
                    if (i == 3) {
                        alternative.cap[slot] = 1;
                        alternative.pulse = slot;
                    }
                } else if (i == 3)
                    alternative.cap[axis - 3] = 0;
                else if (i != 0)
                    alternative.vary(axis, i == 1 ? 1 : -1);
                candidates[i] = new Candidate(core, u, alternative, feedback, cooling, resources, amounts, buffers);
                if (residual) {
                    fresh[i] = new Candidate(core, u, alternative, feedback, cooling, resources, amounts, buffers);
                    for (int j = 0; j < 6; j++)
                        if ((tested & (1 << j)) != 0)
                            fresh[i].feeds[j] = null;
                }
            }
        }

        boolean advance() {
            int steps = slot >= 0 ? (level == 2 ? 4 : 10) : (level == 2 ? 1 : 2);
            for (int i = 0; i < steps; i++, elapsed++) {
                for (Candidate c : candidates)
                    c.step();
                if (fresh != null)
                    for (Candidate c : fresh)
                        c.step();
            }
            return elapsed >= horizon;
        }

        Plan best() {
            if (fresh != null)
                for (int i = 0; i < candidates.length; i++) {
                    candidates[i].unsafe |= fresh[i].unsafe;
                    candidates[i].score = Math.min(candidates[i].score, fresh[i].score);
                }
            Candidate best = candidates[0];
            for (Candidate c : candidates) {
                if (c.unsafe && (batch != 0 || slot < 0 || c.plan.cap[slot] > 0))
                    continue;
                double margin = slot >= 0 ? 1e-7 : Math.abs(best.score) * .001;
                if (c.score > best.score + margin || slot >= 0 && best.unsafe && (batch != 0 || c.plan.cap[slot] == 0))
                    best = c;
            }
            return best.plan;
        }
        private final class Candidate {

            final StfrCoreSimulation c = new StfrCoreSimulation();
            final SimulationTanks tanks;
            final Feedback pid;
            final Plan plan;
            final int[] u;
            double score, initialFlow;
            boolean unsafe;
            final double[] left = new double[6];
            final StfrFuelFeed[] feeds = new StfrFuelFeed[6];
            Candidate(StfrCoreSimulation source, int[] current, Plan plan, Feedback feedback,
                    StfrCoolingPhysics cooling, StfrThermalResources resources, int[] amounts, StfrFuelFeed[] buffers) {
                for (int i = 0; i < 6; i++) {
                    if (reserve && amounts[i] > 0)
                        initialFlow += StfrFuelFeed.demand(current[i]);
                    left[i] = level == 3 && amounts != null ? amounts[i] : Double.POSITIVE_INFINITY;
                    if (buffers != null && buffers[i].storedMb() > 0)
                        feeds[i] = buffers[i].copy();
                }
                this.plan = plan;
                pid = new Feedback(feedback);
                u = current.clone();
                c.read(source.write());
                c.reactionFactor = source.reactionFactor;
                c.pressureBonus = source.pressureBonus;
                c.electrodeCaptureCoverage = source.electrodeCaptureCoverage;
                tanks = new SimulationTanks(resources.steamRecipe());
                tanks.water = resources.waterAmount();
                tanks.steam = 84000000 - resources.steamRoom();
                tanks.loop.bind(cooling.profile);
                tanks.fill(cooling.coldAmount(), cooling.hotAmount());
                tanks.loop.open = cooling.open;
                tanks.loop.circulation = cooling.circulation;
                tanks.loop.powered = cooling.powered;
            }

            void step() {
                if (score <= -1e15)
                    return;
                if (elapsed % 10 == 0)
                    pid.drive(c, fuels, u, working, peak, plan, level, tanks.loop);
                if (tanks.loop.profile != null) {
                    tanks.loop.target = u[ControlLayout.FLOW];
                    tanks.loop.advance(c.caseTemperature, true, u[ControlLayout.HEATER] != 0,
                            tanks.loop.powered ? Long.MAX_VALUE : 0);
                }
                double flow = 0;
                for (int i = 0; i < 6; i++)
                    if (fuels[i] != null && !fuels[i].isEmpty()) {
                        if (i == plan.pulse && elapsed >= 5)
                            u[i] = 0;
                        double demand = StfrFuelFeed.demand(u[i]);
                        if (feeds[i] != null) {
                            double stored = feeds[i].storedMb();
                            feeds[i].tick(c, demand, (String) null, () -> 0);
                            demand = Math.max(0, demand - stored);
                            if (feeds[i].storedMb() == 0)
                                feeds[i] = null;
                        }
                        double delivered = Math.min(left[i], demand);
                        if (delivered > 0)
                            c.injectPhysicalFraction(fuels[i], delivered);
                        left[i] -= delivered;
                        flow += delivered;
                        if (left[i] <= 0)
                            u[i] = 0;
                    }
                // Penalize a break in supply near the end of the forecast, before
                // the remaining hot inventory masks the resulting power loss.
                if (reserve && elapsed >= horizon - 60 && initialFlow > 0)
                    score -= 10 * Math.max(0, .8 - flow / initialFlow);
                double coverage = c.electrodeCaptureCoverage;
                c.tick(tanks, working, 0, u[ControlLayout.SUPPRESSION], u[ControlLayout.OFFSET],
                        u[ControlLayout.PERMEABILITY], u[ControlLayout.LASERS], u[ControlLayout.VENT], true,
                        fieldCoverage, false);
                StfrCorePhysics.passiveCaseCooling(c);
                double rpm = Math.abs(c.rotation) / 1000;
                if (!c.exists() || c.shield <= 0 || c.caseTemperature >= 1010 || !Double.isFinite(c.coreTemperature)) {
                    unsafe = true;
                    score = -1e15;
                    return;
                }
                var cfg = CompositeRegistry.current().settings;
                double gen = StfrElectrodeGeneration.power(c.electricalPower(), coverage, cfg.hePerEnergyUnit,
                        cfg.maxGenerationPerTick);
                double deviation = Math.abs(c.coreTemperature / peak - 1);
                boolean warning = c.pressure < 1100000 || c.pressure > 4950000 || c.shieldStress > 83 || c.shield < 77
                        || c.caseTemperature >= 940 || c.casePressure >= 65000 || rpm < 82000 || rpm > 149500
                        || c.steamBlocked;
                unsafe |= c.caseTemperature >= 940 || c.shieldStress >= 85 || c.shield < 77 || c.pressure >= 4950000
                        || c.casePressure >= 65000 || c.coreTemperature > Math.max(peak * 1.5,
                                initialTemperature > peak * 1.5 ? initialTemperature * 1.02 : 0);
                // Above the normal envelope require net cooling, even if recovery takes longer than one
                // horizon.
                if (elapsed == horizon - 1 && c.coreTemperature > peak * 1.5 && c.coreTemperature >= initialTemperature)
                    unsafe = true;
                score += Math.log1p(gen) - 6 * deviation * deviation - (warning ? 100 : 0);
            }
        }
    }
}
