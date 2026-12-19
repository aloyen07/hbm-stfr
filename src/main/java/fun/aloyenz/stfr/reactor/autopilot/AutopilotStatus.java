package fun.aloyenz.stfr.reactor.autopilot;

import net.minecraft.util.math.BlockPos;

public interface AutopilotStatus {

    boolean armed();

    BlockPos owner();

    long engagedTick();

    boolean stabilized();
}
