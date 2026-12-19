package fun.aloyenz.stfr.reactor.composite;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.LogManager;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Output;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** Read-only selectors; no expressions or executable code are accepted. */
public final class CompositeOutputs {

    static final Set<String> SOURCES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList("substance.amount",
            "substance.fraction", "substance.consumption", "reaction.rate", "reaction.power", "neutron.amount",
            "neutron.energy", "core.amount", "core.temperature", "core.pressure", "core.shield", "core.power",
            "case.temperature", "case.pressure", "reactor.generation")));
    private static final Set<String> unknown = ConcurrentHashMap.newKeySet();
    private CompositeOutputs() {
    }

    static void resetWarnings() {
        unknown.clear();
    }

    public static String read(String name, StfrReactor reactor) {
        if (reactor == null)
            return "N/A";
        Output o = CompositeRegistry.current().outputs.get(name);
        if (o == null) {
            if (unknown.add(name))
                LogManager.getLogger("HBM-STFR").warn("Unknown STFR output variable: {}", name);
            return "N/A";
        }
        StfrCoreSimulation core = reactor.core();
        double value;
        switch (o.source) {
            case "substance.amount" :
                value = amount(reactor, o.substance, o.region.equals("case"));
                break;
            case "substance.fraction" :
                double total = o.region.equals("case")
                        ? core.totalAmount(true)
                        : reactor.compositionSnapshot().getDouble("total");
                value = total == 0 ? 0 : amount(reactor, o.substance, o.region.equals("case")) / total;
                break;
            case "substance.consumption" :
                value = core.composite().consumption.getOrDefault(o.substance, 0D);
                break;
            case "reaction.rate" :
                value = core.composite().reactionExtents.getOrDefault(o.reaction, 0D);
                break;
            case "reaction.power" :
                value = core.composite().reactionPower.getOrDefault(o.reaction, 0D);
                break;
            case "neutron.amount" :
                value = core.amount("neutron", false);
                break;
            case "neutron.energy" :
                value = core.composite().neutronEnergy;
                break;
            case "core.amount" :
                value = reactor.compositionSnapshot().getDouble("total");
                break;
            case "core.temperature" :
                value = core.coreTemperature();
                break;
            case "core.pressure" :
                value = core.pressure();
                break;
            case "core.shield" :
                value = core.shield();
                break;
            case "core.power" :
                value = core.reactionPower();
                break;
            case "case.temperature" :
                value = core.caseTemperature();
                break;
            case "case.pressure" :
                value = core.casePressure();
                break;
            case "reactor.generation" :
                value = reactor.generatedPower();
                break;
            default :
                return "N/A";
        }
        return format(value, o);
    }

    private static double amount(StfrReactor reactor, String id, boolean inCase) {
        double amount = reactor.core().amount(id, inCase);
        if (!inCase && id.equals("polonium"))
            amount += reactor.poloniumMb() * StfrCoreSimulation.PLASMA_UNITS_PER_MB;
        if (!inCase && id.equals("yaronite"))
            amount += reactor.yaroniteMb() * StfrCoreSimulation.PLASMA_UNITS_PER_MB;
        return amount;
    }

    public static String format(double value, Output o) {
        if (!Double.isFinite(value))
            return "N/A";
        String suffix = "";
        if (o.format.equals("percent")) {
            value *= 100;
            suffix = "%";
        }
        if (o.format.equals("compact")) {
            String[] suffixes = {"", "k", "M", "G", "T", "P", "E"};
            int index = 0;
            while (Math.abs(value) >= 1000 && index < suffixes.length - 1) {
                value /= 1000;
                index++;
            }
            suffix = suffixes[index];
        }
        String number = String.format(Locale.ROOT, "%." + o.precision + (o.format.equals("scientific") ? "e" : "f"),
                value);
        return number + suffix
                + (o.unit.isEmpty() || o.format.equals("percent") && o.unit.equals("%") ? "" : " " + o.unit);
    }
}
