package fun.aloyenz.stfr.reactor.telemetry;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.logic.monitor.StfrMonitorText;
import fun.aloyenz.stfr.reactor.composite.CompositeInventory;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.simulation.StfrCoolingMatrixTest;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;
import fun.aloyenz.stfr.reactor.telemetry.StfrReactionCurve.Range;

class StfrMonitorRangeTest {

    @Test
    void powerBandFollowsHotMixtureOnBothSidesOfPeak() {
        var inv = new CompositeInventory();
        inv.add("hydrogen", false, 100000);
        inv.add("boron11", false, 100000);
        double peak = 2.8 * StfrCoreSimulation.CORE_TEMP_NOMINAL;
        for (double ratio : new double[]{.5, .8, 1, 1.2, 1.6}) {
            double t = peak * ratio;
            var curve = StfrReactionCurve.compute(inv, CompositeRegistry.current(), t, 1, 1, 1, 0);
            Range range = StfrReactionCurve.classify(curve, t, Range.NORMAL);
            assertEquals(ratio == .5 ? Range.LOW : ratio == 1.6 ? Range.HIGH : Range.NORMAL, range);
            assertEquals(ratio == .5 || ratio == 1.6, range.warning());
        }
    }

    @Test
    void alarmHasHysteresisAndIgnoresConstantBackground() {
        var curve = new NBTTagCompound();
        curve.setDouble("constantPower", 5000);
        assertEquals(Range.NO_PEAK, StfrReactionCurve.classify(curve, 200, Range.HIGH));
        curve.setDouble("peakTemperature", 100);
        curve.setDouble("maximumPower", 100);
        curve.setDouble("currentPower", 79);
        assertEquals(Range.LOW, StfrReactionCurve.classify(curve, 70, Range.NORMAL));
        curve.setDouble("currentPower", 80);
        assertEquals(Range.NORMAL, StfrReactionCurve.classify(curve, 70, Range.NORMAL));
        assertEquals(Range.LOW, StfrReactionCurve.classify(curve, 70, Range.LOW));
        curve.setDouble("currentPower", 82);
        assertEquals(Range.NORMAL, StfrReactionCurve.classify(curve, 70, Range.LOW));
    }

    @Test
    void unlockingClearsTheFuelIndicatorEvenWithFluidRemaining() {
        Bootstrap.register();
        var row = new NBTTagCompound();
        var contents = new FluidStack(FluidRegistry.WATER, 500);
        StfrFuelMonitorSnapshot.writeFuelType(row, contents, true);
        assertNotEquals("--", row.getString("fuelSymbol"));
        StfrFuelMonitorSnapshot.writeFuelType(row, contents, false);
        assertEquals("--", row.getString("fuelSymbol"));
        assertEquals(0x607785, row.getInteger("fuelColor"));
    }

    @Test
    void coolantTokensLeaveUnitsToTheTemplate() {
        var loop = new StfrCoolingMatrixTest.Bench().loop;
        loop.adjust(-27);
        assertEquals("0", StfrMonitorText.coolingValue("SFLOW", loop));
        assertEquals("73", StfrMonitorText.coolingValue("SSET", loop));
        assertEquals("100", StfrMonitorText.coolingValue("SOPEN", loop));
        assertTrue(StfrMonitorText.valid("$SFLOW%/$SSET%"));
    }
}
