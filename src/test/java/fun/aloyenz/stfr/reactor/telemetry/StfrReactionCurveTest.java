package fun.aloyenz.stfr.reactor.telemetry;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.composite.CompositeInventory;
import fun.aloyenz.stfr.reactor.composite.CompositeReactionEngine;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

class StfrReactionCurveTest {

    @Test
    void missingPartnerCannotProduceAPeakAndPreviewDoesNotChangeInventories() {
        CompositeInventory inv = new CompositeInventory();
        inv.add("hydrogen", false, 100_000);
        inv.add("lithium6", false, 100_000);
        NBTTagCompound saved = inv.write();
        NBTTagCompound curve = StfrReactionCurve.compute(inv, CompositeRegistry.current(), 10_000_000, 1, 1, 1, 0);
        assertFalse(curve.getBoolean("hasPeak"));
        assertEquals(0, curve.getDouble("maximumPower"));
        assertEquals(saved, inv.write());
    }

    @Test
    void addingBothHydrogenAndBoronCreatesTheHighTemperaturePeak() {
        CompositeInventory inv = new CompositeInventory();
        inv.add("deuterium", false, 1000);
        double nominal = StfrCoreSimulation.CORE_TEMP_NOMINAL;
        NBTTagCompound first = StfrReactionCurve.compute(inv, CompositeRegistry.current(), nominal, 1, 1, 1, 0);
        assertEquals(nominal, first.getDouble("peakTemperature"), nominal * .03);
        inv.add("hydrogen", false, 100_000);
        NBTTagCompound missing = StfrReactionCurve.compute(inv, CompositeRegistry.current(), nominal, 1, 1, 1, 0);
        assertEquals(first.getDouble("maximumPower"), missing.getDouble("maximumPower"), 1E-8);
        inv.add("boron11", false, 100_000);
        NBTTagCompound second = StfrReactionCurve.compute(inv, CompositeRegistry.current(), nominal, 1, 1, 1,
                first.getDouble("peakTemperature"));
        assertTrue(second.getBoolean("hasPeak"));
        assertEquals(nominal * 2.8, second.getDouble("peakTemperature"), nominal * .06);
        assertTrue(second.getDouble("maximumPower") > first.getDouble("maximumPower"));
    }

    @Test
    void annihilationHasNoTemperaturePeakButItsBurstIsReportedSeparately() {
        CompositeInventory inv = new CompositeInventory();
        inv.add("antimatter", false, 2);
        inv.add("hydrogen", false, 2);
        NBTTagCompound curve = StfrReactionCurve.compute(inv, CompositeRegistry.current(), 0, 1, 1, 1, 0);
        assertFalse(curve.getBoolean("hasPeak"));
        assertTrue(curve.getDouble("constantPower") > 0);
    }

    @Test
    void curveFitsItsTailAndDoesNotRescaleWithCurrentTemperature() {
        CompositeInventory inv = new CompositeInventory();
        inv.add("hydrogen", false, 100_000);
        inv.add("boron11", false, 100_000);
        double nominal = StfrCoreSimulation.CORE_TEMP_NOMINAL;
        NBTTagCompound a = StfrReactionCurve.compute(inv, CompositeRegistry.current(), nominal, 1, 1, 1, 0);
        NBTTagCompound b = StfrReactionCurve.compute(inv, CompositeRegistry.current(), nominal * 20, 1, 1, 1, 0);
        assertEquals(a.getDouble("maximumTemperature"), b.getDouble("maximumTemperature"));
        assertEquals(a.getTag("samples"), b.getTag("samples"));
        NBTTagList samples = a.getTagList("samples", 6);
        assertTrue(samples.getDoubleAt(samples.tagCount() - 1) < a.getDouble("maximumPower") * .01);
        for (int n = 0; n < samples.tagCount(); n++) {
            assertTrue(Double.isFinite(samples.getDoubleAt(n)));
            assertTrue(samples.getDoubleAt(n) < a.getDouble("displayMaximumPower"));
        }
    }

    @Test
    void smallDeuteriumInventoryHasAContinuousDisplayWithoutChangingRealKinetics() {
        CompositeInventory inv = new CompositeInventory();
        inv.add("deuterium", false, 1);
        NBTTagCompound curve = StfrReactionCurve.compute(inv, CompositeRegistry.current(),
                StfrCoreSimulation.CORE_TEMP_NOMINAL, 1, 1, 1, 0);
        assertTrue(curve.getBoolean("hasPeak"));
        CompositeReactionEngine.Result actual = CompositeReactionEngine.tick(inv, CompositeRegistry.current(),
                StfrCoreSimulation.CORE_TEMP_NOMINAL, 1, 1, 1);
        assertEquals(0, actual.reacted);
    }
}
