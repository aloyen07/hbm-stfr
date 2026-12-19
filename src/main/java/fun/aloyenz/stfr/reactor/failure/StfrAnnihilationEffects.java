package fun.aloyenz.stfr.reactor.failure;

import net.minecraft.world.World;

import fun.aloyenz.stfr.network.packet.StfrCoreFlashPacket;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeInventory;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.simulation.StfrFuelFeed;

/** Read only the extents actually granted during this world tick. */
public final class StfrAnnihilationEffects {

    private StfrAnnihilationEffects() {
    }

    static int particleCount(CompositeInventory inventory, CompositeCatalog catalog) {
        if (inventory.reactionExtents.isEmpty())
            return 0;
        double consumedMb = 0;
        for (var reaction : catalog.reactions) {
            if (!"annihilation".equals(reaction.policy))
                continue;
            Double extent = inventory.reactionExtents.get(reaction.id);
            if (extent == null || extent <= 0)
                continue;
            for (var entry : reaction.reactants.entrySet()) {
                var substance = catalog.substances.get(entry.getKey());
                if ("antimatter".equals(substance.kind))
                    consumedMb += extent * entry.getValue() / substance.muPerMb;
            }
        }
        if (!(consumedMb > 0))
            return 0;
        // Two visible TNT sprites even at a trickle. Budget six per full feed, twelve total.
        return Math.max(2, (int) Math
                .round(Math.min(StfrCoreFlashPacket.MAX_EXPLOSIONS, 6 * consumedMb / StfrFuelFeed.demand(100))));
    }

    public static void tick(StfrReactor reactor, World world) {
        if (world.isRemote || !reactor.core().compositePhysics())
            return;
        int count = particleCount(reactor.core().composite(), CompositeRegistry.current());
        if (count > 0)
            StfrCoreFlashPacket.annihilation(world, reactor.center, count);
    }
}
