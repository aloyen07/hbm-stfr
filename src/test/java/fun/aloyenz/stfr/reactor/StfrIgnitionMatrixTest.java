package fun.aloyenz.stfr.reactor;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.render.misc.EnumSymbol;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.control.StfrIgnition;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;
import fun.aloyenz.stfr.reactor.simulation.StfrFuelFeed;
import fun.aloyenz.stfr.reactor.simulation.StfrPhysicsAcceptanceTest;

/** Four fuel slots, manual controls, the real laser pulse and sixty physical observation ticks. */
class StfrIgnitionMatrixTest {

    static final class Outcome {

        StfrIgnition.Phase phase;
        double first, last, maximum, temperature;
        String fault = "";
    }

    static Outcome startup(String a, String b) {
        return startup(a, b, 10, 90, 0, 0, 0, false);
    }

    static Outcome startup(String a, String b, int input, int suppression, int offset, int permeability, int vent,
            boolean trace) {
        CompositeCatalog catalog = CompositeRegistry.current();
        StfrCoreSimulation core = new StfrCoreSimulation();
        core.beginStartup();
        StfrFuelFeed[] feeds = {new StfrFuelFeed(), new StfrFuelFeed(), new StfrFuelFeed(), new StfrFuelFeed()};
        for (int tick = 615; tick <= 860; tick++) {
            if (tick <= 756)
                inject(core, feeds, a, b, input);
            if (tick >= 823)
                core.startupLaserClick();
            core.startupShieldTick();
        }
        core.ignite();
        StfrIgnition ignition = new StfrIgnition();
        ignition.start();
        Outcome out = new Outcome();
        StfrPhysicsAcceptanceTest.Storage resources = new StfrPhysicsAcceptanceTest.Storage();
        for (int tick = 0; tick < catalog.settings.ignitionObservationTicks; tick++) {
            inject(core, feeds, a, b, input);
            core.tick(resources, 6, input, suppression, offset, permeability, 0, vent, false, 1);
            double power = StfrIgnitionController.burnPower(core, catalog);
            if (tick == 0)
                out.first = power;
            if (trace && (tick % 10 == 0 || tick == catalog.settings.ignitionObservationTicks - 1))
                System.out.printf(Locale.ROOT, "D-D tick=%d T=%.6g power=%.6g shield=%.3f fuel=%.6g%n", tick,
                        core.coreTemperature(), power, core.shield(), core.amount("deuterium", false));
            out.last = power;
            out.maximum = Math.max(out.maximum, power);
            out.fault = StfrIgnitionController.failureReason(core, 6);
            if (!out.fault.isEmpty())
                break;
            ignition.tick(power, catalog.settings.ignitionObservationTicks, catalog.settings.ignitionMinimumPower,
                    catalog.settings.ignitionRelativeMinimum);
        }
        out.phase = ignition.phase();
        out.temperature = core.coreTemperature();
        return out;
    }

    private static void inject(StfrCoreSimulation core, StfrFuelFeed[] feeds, String a, String b, int input) {
        for (int slot = 0; slot < 4; slot++)
            feeds[slot].tick(core, input * .0024, slot < 2 ? a : b, () -> 1);
    }

    @Test
    void printEverySingleSubstanceAndUnorderedPair() {
        FluidType saved = Fluids.WATER;
        try {
            Fluids.WATER = new FluidType("TEST_IGNITION_MATRIX_WATER", 0, 0, 0, 0, EnumSymbol.NONE);
            Outcome reproduced = startup("deuterium", "deuterium", 28, 51, 33, 9, 100, true);
            System.out.println("Saved-controls D-D: " + reproduced.phase);
            assertEquals("", reproduced.fault);
            assertEquals(StfrIgnition.Phase.CONFIRMED, reproduced.phase);
            List<String> ids = new ArrayList<>(CompositeRegistry.current().substances.keySet());
            System.out.println("STFR IGNITION MATRIX: default catalog; 4 slots at "
                    + "10%; suppression 90; other controls 0; no autopilot.");
            System.out.println("Same substance = all four slots; different substances = two slots "
                    + "each. Values in U/t. Non-fluid substances use synthetic injection.");
            System.out.printf("%-31s %-20s %12s %12s %12s %12s%n", "Mixture", "Observation", "First", "Last", "Maximum",
                    "Final T");
            for (int i = 0; i < ids.size(); i++)
                for (int j = i; j < ids.size(); j++) {
                    String a = ids.get(i), b = ids.get(j);
                    Outcome out = startup(a, b);
                    System.out.printf(Locale.ROOT, "%-31s %-20s %12.5g %12.5g %12.5g %12.5g%n", a + " + " + b,
                            status(out), out.first, out.last, out.maximum, out.temperature);
                    assertTrue(Double.isFinite(out.last));
                    assertTrue(Double.isFinite(out.temperature));
                    if (a.equals(b) && (a.equals("helium4") || a.equals("hydrogen") || a.equals("lithium6")
                            || a.equals("boron11") || a.equals("antimatter") || a.equals("antischrabidium")
                            || a.equals("water"))) {
                        assertEquals(0, out.maximum);
                        assertEquals(StfrIgnition.Phase.FAILED, out.phase);
                    }
                    if (a.equals(b)
                            && (a.equals("deuterium") || a.equals("tritium") || a.equals("helium3")
                                    || a.equals("schrabidium") || a.equals("balefire"))
                            || a.equals("deuterium") && (b.equals("tritium") || b.equals("helium3"))
                            || a.equals("hydrogen") && b.equals("boron11")) {
                        assertEquals("", out.fault, a + " + " + b);
                        assertEquals(StfrIgnition.Phase.CONFIRMED, out.phase, a + " + " + b);
                    }
                }
        } finally {
            Fluids.WATER = saved;
        }
    }

    private static String status(Outcome out) {
        if (!out.fault.isEmpty())
            return out.fault;
        if (out.phase == StfrIgnition.Phase.CONFIRMED)
            return "IGNITED";
        return out.maximum > 0 ? "EXTINGUISHES" : "NO_FUSION";
    }
}
