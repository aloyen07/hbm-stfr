package fun.aloyenz.stfr.logic;

import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import fun.aloyenz.stfr.Tags;
import fun.aloyenz.stfr.reactor.StfrManager;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.tile.fluid.TileEntityMultiFluidPort;

/** A removed frame/cable or critical reactor block takes effect in the same tick. */
@Mod.EventBusSubscriber(modid = Tags.MODID)
public final class StfrLogicNetworkEvents {

    private StfrLogicNetworkEvents() {
    }

    @SubscribeEvent
    public static void blockChanged(BlockEvent event) {
        StfrLogicNetwork.invalidateAt(event.getWorld(), event.getPos());
    }

    @SubscribeEvent
    public static void chunkChanged(ChunkEvent event) {
        if (event instanceof ChunkEvent.Load || event instanceof ChunkEvent.Unload)
            StfrLogicNetwork.invalidateChunk(event.getWorld(), event.getChunk().x, event.getChunk().z);
    }

    // HBM runs async fluid and power transfers at ServerTick START, before the next tile updates.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void publishPorts(TickEvent.WorldTickEvent event) {
        if (event.world.isRemote || event.phase != TickEvent.Phase.END)
            return;
        for (StfrReactor reactor : StfrManager.get(event.world).reactors())
            for (BlockPos pos : StfrLogicNetwork.reactorPorts(event.world, reactor))
                if (event.world.getTileEntity(pos) instanceof TileEntityMultiFluidPort port)
                    port.publishAccess();
    }

    @SubscribeEvent
    public static void worldUnloaded(WorldEvent.Unload event) {
        StfrLogicNetwork.invalidate(event.getWorld());
    }
}
