package fun.aloyenz.stfr.reactor.composite;

import java.util.*;

import com.google.gson.annotations.JsonAdapter;
import com.google.gson.annotations.SerializedName;

/** Server-owned data model. Quantities are mu, time is seconds, temperature is TERF theta. */
public final class CompositeCatalog {

    public static final class Substance {

        public String id, fluid, name, translationKey, symbol;
        public boolean exportable;
        public String kind = "matter";
        @JsonAdapter(CompositeColor.class)
        public int color = 0x8099AA;
        public double muPerMb = 100_000D / 24D, massPerMu = 1, heatCapacityPerMu = 27.15129792;
        public double pressureWeight = 1, radiativeLossWeight, permeabilityFactor = 1, ventFactor = 1;
    }
    public static final class Temperature {

        public String curve = "lognormal";
        public double minimumTheta, peakTheta = 1, width = .5;
    }
    public static final class Kinetics {

        public double rateConstant = .03;
        public Map<String, Double> orders = new LinkedHashMap<>();
    }
    public static final class Distribution {

        public double core = 1, neutrons, escape;
        @SerializedName("case")
        public double caseHeat;
    }
    public static final class Energy {

        public double perReaction = 1;
        public Distribution distribution = new Distribution();
    }
    public static final class Controls {

        public boolean suppression = true, confinement = true;
    }
    public static final class Reaction {

        public String id, model = "mass_action", policy = "conserved";
        public boolean enabled = true;
        public int priority = 100;
        public Map<String, Double> reactants = new LinkedHashMap<>(), products = new LinkedHashMap<>();
        public Kinetics kinetics = new Kinetics();
        public Temperature temperature = new Temperature();
        public Energy energy = new Energy();
        public Controls controls = new Controls();
    }
    public static final class Output {

        public String source, substance, reaction, region = "core", format = "compact", unit = "";
        public int precision = 2;
    }
    public static final class Settings {

        public int schemaVersion = 1, substeps = 8, ignitionObservationTicks = 60;
        public double ignitionMinimumPower = .01, ignitionRelativeMinimum = .1;
        public double referenceAmount = 150_000, hePerEnergyUnit = 1000, electricalEfficiency = .35;
        public long maxGenerationPerTick = 1_000_000_000_000L, onlineEnergyCapacity = 4_000_000_000_000L;
        public double neutronAbsorptionPerSecond = .5, neutronEscapePerSecond = .25;
        public double neutronRadiationFactor = 1, radiativeCoolingFactor;
    }
    public final Settings settings;
    public final Map<String, Substance> substances;
    public final List<Reaction> reactions;
    public final Map<String, Output> outputs;

    public CompositeCatalog(Settings settings, List<Substance> substances, List<Reaction> reactions,
            Map<String, Output> outputs) {
        this.settings = settings;
        Map<String, Substance> byId = new LinkedHashMap<>();
        for (Substance substance : substances) {
            if (byId.put(substance.id, substance) != null)
                throw new IllegalArgumentException("substances.json: duplicate id " + substance.id);
        }
        this.substances = Collections.unmodifiableMap(byId);
        List<Reaction> ordered = new ArrayList<>(reactions);
        ordered.sort(Comparator.comparingInt((Reaction reaction) -> reaction.priority).reversed()
                .thenComparing(reaction -> reaction.id));
        this.reactions = Collections.unmodifiableList(ordered);
        this.outputs = Collections.unmodifiableMap(new LinkedHashMap<>(outputs));
        CompositeValidation.validate(this);
    }
}
