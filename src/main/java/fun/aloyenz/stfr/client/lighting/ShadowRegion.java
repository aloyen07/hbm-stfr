package fun.aloyenz.stfr.client.lighting;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IWorldEventListener;
import net.minecraft.world.World;

/** Tracks block and chunk changes within a point light's collision range. */
final class ShadowRegion implements IWorldEventListener {

    private final BlockPos center;
    private final int extent;
    private boolean dirty = true;
    private boolean preview;
    private long lastPass;

    ShadowRegion(BlockPos center, int radius) {
        this.center = center.toImmutable();
        // Adjacent blocks can affect the collision shape at the edge of the light.
        extent = radius + 1;
    }

    boolean begin(long tick, boolean preview) {
        // Also refresh collision shapes changed by mods without block notifications.
        if (!dirty && this.preview == preview && tick >= lastPass && tick - lastPass < 20)
            return false;
        this.preview = preview;
        lastPass = tick;
        dirty = false;
        return true;
    }

    @Override
    public void notifyBlockUpdate(World world, BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {
        markBlockRangeForRenderUpdate(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ());
    }

    @Override
    public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
        if (x1 <= center.getX() + extent && x2 >= center.getX() - extent && y1 <= center.getY() + extent
                && y2 >= center.getY() - extent && z1 <= center.getZ() + extent && z2 >= center.getZ() - extent)
            dirty = true;
    }

    @Override
    public void notifyLightSet(BlockPos pos) {
    }

    @Override
    public void playSoundToAllNearExcept(EntityPlayer player, SoundEvent sound, SoundCategory category, double x,
            double y, double z, float volume, float pitch) {
    }

    @Override
    public void playRecord(SoundEvent sound, BlockPos pos) {
    }

    @Override
    public void spawnParticle(int id, boolean ignoreRange, double x, double y, double z, double vx, double vy,
            double vz, int... data) {
    }

    @Override
    public void spawnParticle(int id, boolean ignoreRange, boolean minimal, double x, double y, double z, double vx,
            double vy, double vz, int... data) {
    }

    @Override
    public void onEntityAdded(Entity entity) {
    }

    @Override
    public void onEntityRemoved(Entity entity) {
    }

    @Override
    public void broadcastSound(int id, BlockPos pos, int data) {
    }

    @Override
    public void playEvent(EntityPlayer player, int type, BlockPos pos, int data) {
    }

    @Override
    public void sendBlockBreakProgress(int breaker, BlockPos pos, int progress) {
    }
}
