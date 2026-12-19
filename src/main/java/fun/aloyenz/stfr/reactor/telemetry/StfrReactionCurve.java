package fun.aloyenz.stfr.reactor.telemetry;

import net.minecraft.nbt.*;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeInventory;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** Frozen-composition preview. Sampling never drains fuel or advances the real reactor. */
public final class StfrReactionCurve {

    public enum Range {

        LOW("BELOW RANGE", "below_peak"),
        NORMAL("STABLE", "stable"),
        HIGH("ABOVE RANGE", "above_peak"),
        NO_PEAK("NO PEAK", "no_peak");

        public final String text, panelKey;
        Range(String text, String panelKey) {
            this.text = text;
            this.panelKey = panelKey;
        }

        public boolean warning() {
            return this == LOW || this == HIGH;
        }
    }

    // Compare thermal channels only. A temperature-independent background must not mask a weak burn.
    static Range classify(NBTTagCompound curve, double temperature, Range previous) {
        return switch (ThermalCurve.classify(curve.getDouble("maximumPower"), curve.getDouble("currentPower"),
                curve.getDouble("peakTemperature"), temperature, previous.warning())) {
            case -1 -> Range.LOW;
            case 0 -> Range.NORMAL;
            case 1 -> Range.HIGH;
            default -> Range.NO_PEAK;
        };
    }

    private Range range = Range.NO_PEAK;
    private long lastTick = Long.MIN_VALUE;
    private NBTTagCompound cached;
    private double selectedPeak;
    public double peak(StfrReactor r) {
        update(r);
        return selectedPeak;
    }

    public NBTTagCompound snapshot(StfrReactor r) {
        update(r);
        return cached.copy();
    }

    public Range range(StfrReactor r) {
        if (!r.core().compositePhysics()) {
            double t = r.core().coreTemperature();
            return t < StfrCoreSimulation.CORE_TEMP_SAFE_MIN
                    ? Range.LOW
                    : t > StfrCoreSimulation.CORE_TEMP_SAFE_MAX ? Range.HIGH : Range.NORMAL;
        }
        update(r);
        return range;
    }

    private void update(StfrReactor r) {
        if (cached == null || r.uptimeTicks() - lastTick >= 10 || r.uptimeTicks() < lastTick) {
            double suppression = Math.max(0, (400 - r.suppression() * Math.min(4, r.workingStabilizers())) / 4) / 100D;
            double field = Math.max(0, Math.min(1, r.core().shield() / 100)) * Integer.bitCount(r.electrodeMask())
                    / 30D;
            cached = compute(r.core().composite(), CompositeRegistry.current(), r.core().coreTemperature(),
                    r.core().reactionFactor(), suppression, field, selectedPeak);
            selectedPeak = cached.getDouble("peakTemperature");
            lastTick = r.uptimeTicks();
            range = classify(cached, r.core().coreTemperature(), range);
            cached.setString("range", range.panelKey);
        }
    }

    public static NBTTagCompound compute(CompositeInventory inventory, CompositeCatalog catalog, double temperature,
            double factor, double suppression, double field, double previousPeak) {
        ThermalCurve curve = ThermalCurve.compute(inventory, catalog, temperature, factor, suppression, field,
                previousPeak);
        double[] values = curve.values();
        double maximum = curve.maximum(), best = curve.best(), peak = curve.peak();
        double currentPower = curve.current(), constant = curve.constant();
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (double value : values)
            list.appendTag(new NBTTagDouble(value));
        tag.setTag("samples", list);
        tag.setDouble("maximumTemperature", maximum);
        tag.setDouble("maximumPower", best);
        tag.setDouble("displayMaximumPower", best * 1.1);
        tag.setDouble("peakTemperature", peak);
        tag.setDouble("currentPower", currentPower);
        tag.setDouble("constantPower", constant);
        tag.setBoolean("hasPeak", best > 0);
        return tag;
    }
}
