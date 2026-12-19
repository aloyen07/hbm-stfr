package fun.aloyenz.stfr.network.packet;

import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.simpleimpl.*;

import fun.aloyenz.stfr.StfrConfig;
import fun.aloyenz.stfr.client.render.StfrClientVisuals;
import fun.aloyenz.stfr.client.render.core.StfrCoreFlashes;
import fun.aloyenz.stfr.reactor.StfrReactor;

/** Client-bound visual event only. Damage is independently applied by the server. */
public final class StfrCoreFlashPacket implements IMessage {

    public static final int MAX_EXPLOSIONS = 12;
    private int dimension;
    private BlockPos center;
    private float intensity;
    private int milliseconds, radius, stage, explosions;
    public StfrCoreFlashPacket() {
    }

    public StfrCoreFlashPacket(int dimension, BlockPos center) {
        this(dimension, center, 1.6F, 100, 0, StfrReactor.RunState.OVERLOAD);
    }

    public StfrCoreFlashPacket(int dimension, BlockPos center, float intensity, int milliseconds, int radius,
            StfrReactor.RunState stage) {
        this.dimension = dimension;
        this.center = center;
        this.intensity = intensity;
        this.milliseconds = milliseconds;
        this.radius = radius;
        this.stage = stage.getId();
    }

    public static void selfDestruct(World world, BlockPos center, float intensity, int milliseconds, int radius) {
        if (world.isRemote)
            return;
        StfrCoreFlashPacket packet = new StfrCoreFlashPacket(world.provider.getDimension(), center, intensity,
                milliseconds, radius, StfrReactor.RunState.SELF_DESTRUCT);
        broadcast(world, packet);
    }

    public static void annihilation(World world, BlockPos center, int count) {
        if (world.isRemote || count <= 0)
            return;
        broadcast(world, annihilationPacket(world.provider.getDimension(), center, count));
    }

    static StfrCoreFlashPacket annihilationPacket(int dimension, BlockPos center, int count) {
        int particles = Math.min(MAX_EXPLOSIONS, count);
        StfrCoreFlashPacket packet = new StfrCoreFlashPacket(dimension, center, .25F + .05F * particles, 25, 0,
                StfrReactor.RunState.SELF_DESTRUCT);
        packet.explosions = particles;
        return packet;
    }

    private static void broadcast(World world, StfrCoreFlashPacket packet) {
        for (EntityPlayer player : world.playerEntities)
            if (player instanceof EntityPlayerMP && player.getDistanceSq(packet.center) <= 192D * 192D)
                StfrLogicPacket.CHANNEL.sendTo(packet, (EntityPlayerMP) player);
    }

    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(dimension);
        buffer.writeLong(center.toLong());
        buffer.writeFloat(intensity);
        buffer.writeInt(milliseconds);
        buffer.writeInt(radius);
        buffer.writeByte(stage);
        if (explosions > 0)
            buffer.writeByte(explosions);
    }

    public void fromBytes(ByteBuf buffer) {
        dimension = buffer.readInt();
        center = BlockPos.fromLong(buffer.readLong());
        intensity = buffer.readFloat();
        milliseconds = buffer.readInt();
        radius = buffer.readInt();
        stage = buffer.readUnsignedByte();
        explosions = buffer.isReadable() ? Math.min(MAX_EXPLOSIONS, buffer.readUnsignedByte()) : 0;
    }
    public static final class Client implements IMessageHandler<StfrCoreFlashPacket, IMessage> {

        public IMessage onMessage(StfrCoreFlashPacket packet, MessageContext context) {
            Minecraft mc = Minecraft.getMinecraft();
            mc.addScheduledTask(() -> {
                if (packet.explosions > 0) {
                    if (mc.world == null || mc.world.provider.getDimension() != packet.dimension)
                        return;
                    StfrClientVisuals.annihilation(mc, packet.center, packet.explosions);
                    if (StfrConfig.reducedFailureFlashes)
                        return;
                }
                StfrCoreFlashes.receive(packet.dimension, packet.center, packet.intensity, packet.milliseconds,
                        packet.radius, packet.stage);
            });
            return null;
        }
    }
}
