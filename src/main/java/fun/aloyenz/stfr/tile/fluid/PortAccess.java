package fun.aloyenz.stfr.tile.fluid;

import java.util.function.Function;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

import fun.aloyenz.stfr.logic.StfrLogicNetwork;
import fun.aloyenz.stfr.logic.StfrLogicNetwork.AccessVersion;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.simulation.StfrResourceNetwork;

/** Only the world thread resolves the bus. UniNodespace workers read the last complete decision. */
final class PortAccess {

    record Decision(AccessVersion version, StfrReactor reactor, StfrResourceNetwork network) {

        static final Decision CLOSED = new Decision(null, null, null);
    }

    private volatile Decision published = Decision.CLOSED;

    private final Function<AccessVersion, Decision> resolve;

    PortAccess(Function<AccessVersion, Decision> resolve) {
        this.resolve = resolve;
    }

    Decision get(World world) {
        MinecraftServer server = world.getMinecraftServer();
        Decision cached = published;
        if (server == null || !server.isCallingFromMinecraftThread())
            return cached.version() != null && cached.version().valid() ? cached : Decision.CLOSED;

        AccessVersion version = StfrLogicNetwork.accessVersion(world);
        if (cached.version() == version)
            return cached;
        Decision resolved = resolve.apply(version);
        published = resolved;
        return resolved;
    }

    void clear() {
        published = Decision.CLOSED;
    }
}
