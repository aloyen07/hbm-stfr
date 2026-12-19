package fun.aloyenz.stfr.reactor.autopilot;

import net.minecraft.util.math.BlockPos;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.StfrRunController;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

final class StfrLiveControls implements StfrAutopilot.Controls {

    private final StfrReactor reactor;

    StfrLiveControls(StfrReactor reactor) {
        this.reactor = reactor;
    }

    @Override
    public StfrCoreSimulation core() {
        return reactor.core();
    }

    @Override
    public boolean digammaActive() {
        return reactor.digammaActive();
    }

    @Override
    public double autopilotTelemetry(double value, int salt) {
        return reactor.autopilotTelemetry(value, salt);
    }

    @Override
    public int fuelInputLevel() {
        return reactor.fuelInputLevel();
    }

    @Override
    public int suppression() {
        return reactor.suppression();
    }

    @Override
    public int offset() {
        return reactor.offset();
    }

    @Override
    public int lasers() {
        return reactor.lasers();
    }

    @Override
    public int vent() {
        return reactor.vent();
    }

    @Override
    public int permeability() {
        return reactor.permeability();
    }

    @Override
    public BlockPos center() {
        return reactor.center;
    }

    @Override
    public void autopilotAdjust(int fuel, int suppression, int offset, int lasers, int vent, int permeability) {
        StfrRunController.autopilotAdjust(reactor, fuel, suppression, offset, lasers, vent, permeability);
    }
}
