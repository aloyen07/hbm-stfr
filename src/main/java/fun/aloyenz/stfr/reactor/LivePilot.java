package fun.aloyenz.stfr.reactor;

import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;

import fun.aloyenz.stfr.reactor.control.ControlLayout;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;
import fun.aloyenz.stfr.reactor.simulation.StfrPilotController;

public final class LivePilot {

    private final StfrPilotController pilot;
    private final int level;
    private final int[] controls = new int[ControlLayout.COUNT];
    private double peak = StfrCoreSimulation.CORE_TEMP_NOMINAL;

    public LivePilot(StfrReactor reactor, World world, int level) {
        StfrReactorSimulation.refreshTelemetry(reactor, world);
        this.level = level;
        pilot = new StfrPilotController(level);
        pilot.initialize(reactor.pilotFuels);
    }

    public void resume() {
        pilot.resume();
    }

    public void suspend() {
        pilot.suspend();
    }

    int allow(int side, String fuel, int requested) {
        return pilot.allow(side, fuel, requested);
    }

    public void tick(StfrReactor r, long tick) {
        var loop = r.resources().cooling();
        pilot.inventory(r.pilotAmounts, r.fuelFeeds);
        if (tick % 10 == 0) {
            for (EnumFacing face : EnumFacing.VALUES)
                controls[face.ordinal()] = r.fuelInputLevel(face);
            controls[ControlLayout.SUPPRESSION] = r.suppression();
            controls[ControlLayout.OFFSET] = r.offset();
            controls[ControlLayout.PERMEABILITY] = r.permeability();
            controls[ControlLayout.LASERS] = r.lasers();
            controls[ControlLayout.VENT] = r.vent();
            controls[ControlLayout.FLOW] = loop.target();
            controls[ControlLayout.HEATER] = loop.heating() ? 1 : 0;
            double measured = r.reactionCurve.peak(r);
            if (measured > 0)
                peak = measured;
        }
        pilot.tick(tick, r.core(), r.pilotFuels, controls, r.workingStabilizers(), peak, loop, r.resources(),
                Integer.bitCount(r.electrodeMask()) / 30D);
        for (EnumFacing face : EnumFacing.VALUES)
            if (r.pilotFuels[face.ordinal()] != null && (tick % 10 == 0 || pilot.limited(face.ordinal())))
                r.fuelInputs.adjust(face, controls[face.ordinal()] - r.fuelInputLevel(face));
        if (tick % 10 == 0) {
            StfrRunController.autopilotAdjust(r, 0, controls[ControlLayout.SUPPRESSION] - r.suppression(),
                    controls[ControlLayout.OFFSET] - r.offset(), controls[ControlLayout.LASERS] - r.lasers(),
                    controls[ControlLayout.VENT] - r.vent(), controls[ControlLayout.PERMEABILITY] - r.permeability());
            if (level >= 2)
                loop.adjust(controls[ControlLayout.FLOW] - loop.target());
        }
        if (level >= 2 && controls[ControlLayout.HEATER] != 0)
            loop.holdHeating(tick);
    }
}
